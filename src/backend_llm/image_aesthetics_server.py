#!/usr/bin/env python3
"""On-demand CLIP and LAION image aesthetics scoring runtime."""

import argparse
import math
from dataclasses import dataclass
from pathlib import Path
from typing import Any

from dynamic_batching import DynamicBatcher
from image_runtime import (
    ModelHTTPServer,
    create_inference_slots,
    decode_image,
    register_image_decoders,
    resize_for_analysis,
    select_cuda_device,
    serve_until_stopped,
)
from runtime_http import (
    ImageRuntimeRequestHandler,
    add_batched_image_runtime_arguments,
    validate_batched_image_runtime_arguments,
)

CLIP_EMBEDDING_DIMENSIONS = 512
CLIP_IMAGE_MEAN = (0.48145466, 0.4578275, 0.40821073)
CLIP_IMAGE_STANDARD_DEVIATION = (0.26862954, 0.26130258, 0.27577711)
SCENIC_PROMPTS = (
    "a scenic landscape photograph",
    "a photograph of a wide natural vista",
    "a photograph of an outdoor panorama",
    "a photograph with distant scenery filling the frame",
)
NON_SCENIC_PROMPTS = (
    "an ordinary indoor snapshot",
    "a close-up photograph of an object",
    "a document or screenshot",
    "a snapshot of an everyday object in the foreground",
)
AESTHETIC_MINIMUM_RATING = 1.0
AESTHETIC_MAXIMUM_RATING = 10.0
SCENIC_LOGIT_SCALE = 10.0


def require_model_file(model_path, model_name):
    path = Path(model_path)
    if not path.is_file():
        raise RuntimeError(f"{model_name} is missing: {path}")
    return path


def bounded_score(score, score_name):
    score = float(score)
    if not math.isfinite(score):
        raise RuntimeError(f"{score_name} is not finite")
    return round(max(0.0, min(1.0, score)), 6)


def aesthetic_score(raw_rating):
    if not math.isfinite(float(raw_rating)):
        raise RuntimeError("aesthetic model returned a non-finite rating")
    rating_range = AESTHETIC_MAXIMUM_RATING - AESTHETIC_MINIMUM_RATING
    return bounded_score((float(raw_rating) - AESTHETIC_MINIMUM_RATING) / rating_range, "aesthetic score")


def landscape_score(image):
    if image.width <= 0 or image.height <= 0:
        raise RuntimeError("decoded image has invalid dimensions")
    aspect_ratio = image.width / image.height
    # Square and portrait inputs score zero; 3:2 and wider inputs score one.
    return bounded_score((aspect_ratio - 1.0) / 0.5, "landscape score")


def image_quality_scores(image):
    from PIL import ImageFilter, ImageStat

    grayscale = resize_for_analysis(image, 512).convert("L")
    entropy = float(grayscale.entropy()) / 8.0
    statistics = ImageStat.Stat(grayscale)
    edge_statistics = ImageStat.Stat(grayscale.filter(ImageFilter.FIND_EDGES))
    edge_mean = float(edge_statistics.mean[0]) / 255.0
    brightness = float(statistics.mean[0])
    edge_variance = float(edge_statistics.var[0])
    histogram = grayscale.histogram()
    pixel_count = sum(histogram)
    if pixel_count <= 0:
        raise RuntimeError("image quality analysis is empty")
    clipped_pixels = sum(histogram[:6]) + sum(histogram[250:])
    complexity = (0.45 * min(entropy, 1.0)) + (0.55 * min(edge_mean, 1.0))
    exposure = 1.0 - abs(brightness - 127.5) / 127.5
    sharpness = min(edge_variance / 1000.0, 1.0)
    unclipped = 1.0 - clipped_pixels / pixel_count
    metrics = (entropy, edge_mean, brightness, edge_variance, exposure, sharpness, unclipped)
    if not all(math.isfinite(metric) for metric in metrics):
        raise RuntimeError("image quality metrics are not finite")
    return {
        "simplicityScore": bounded_score(1.0 - complexity, "simplicity score"),
        "landscapeScore": landscape_score(image),
        "technicalQualityScore": bounded_score(
            (0.45 * sharpness) + (0.35 * exposure) + (0.20 * unclipped), "technical quality score"
        ),
    }


def aspect_preserving_square(image, resolution):
    from PIL import Image

    if resolution <= 0 or image.width <= 0 or image.height <= 0:
        raise RuntimeError("CLIP input dimensions must be positive")
    scale = min(resolution / image.width, resolution / image.height)
    resized_width = max(1, round(image.width * scale))
    resized_height = max(1, round(image.height * scale))
    resized = image.resize((resized_width, resized_height), Image.Resampling.BICUBIC)
    background = tuple(round(channel * 255.0) for channel in CLIP_IMAGE_MEAN)
    canvas = Image.new("RGB", (resolution, resolution), background)
    canvas.paste(resized, ((resolution - resized_width) // 2, (resolution - resized_height) // 2))
    return canvas


def prepare_clip_tensor(image, resolution, torch_module):
    from torchvision.transforms.functional import normalize, pil_to_tensor

    canvas = aspect_preserving_square(image, resolution)
    tensor = pil_to_tensor(canvas).to(dtype=torch_module.float32).div(255.0)
    tensor = normalize(tensor, CLIP_IMAGE_MEAN, CLIP_IMAGE_STANDARD_DEVIATION)
    return tensor.unsqueeze(0)


@dataclass(frozen=True)
class PreparedAestheticsInput:
    model_input: Any
    quality_scores: dict[str, float]


def create_aesthetics_responses(
    prepared_inputs: list[PreparedAestheticsInput], raw_model_scores: list[list[float]]
) -> list[dict[str, float]]:
    if len(raw_model_scores) != len(prepared_inputs):
        raise RuntimeError("CLIP returned a different number of scores than prepared inputs")

    responses = []
    for prepared_input, model_scores in zip(prepared_inputs, raw_model_scores):
        if len(model_scores) != 2:
            raise RuntimeError("CLIP returned an invalid aesthetics score shape")
        raw_aesthetic_rating, raw_scenic_score = model_scores
        response = {
            "aestheticScore": aesthetic_score(raw_aesthetic_rating),
            "scenicScore": bounded_score(raw_scenic_score, "scenic score"),
            **prepared_input.quality_scores,
        }
        if not all(math.isfinite(score) for score in response.values()):
            raise RuntimeError("image aesthetics response contains a non-finite score")
        responses.append(response)
    return responses


class ImageAestheticsRuntime:
    def __init__(
        self,
        clip_model_path: str,
        aesthetic_head_path: str,
        requested_device: str,
        processing_concurrency: int,
        model_concurrency: int,
        model_batch_wait_milliseconds: int,
    ) -> None:
        import clip
        import torch

        self.torch = torch
        self.device = select_cuda_device(requested_device, torch, "image aesthetics")
        clip_model_path = require_model_file(clip_model_path, "CLIP model")
        aesthetic_head_path = require_model_file(aesthetic_head_path, "LAION aesthetic head")
        self.model, _ = clip.load(str(clip_model_path), device=self.device, jit=False)
        self.model.eval()
        self.input_resolution = int(self.model.visual.input_resolution)
        self.aesthetic_head = torch.nn.Linear(CLIP_EMBEDDING_DIMENSIONS, 1)
        state = torch.load(aesthetic_head_path, map_location="cpu", weights_only=True)
        self.aesthetic_head.load_state_dict(state, strict=True)
        self.aesthetic_head.eval().to(self.device)
        self.scenic_text_features = self._create_scenic_text_features(clip)
        self.processing_slots = create_inference_slots(processing_concurrency)
        self.model_batcher = DynamicBatcher(
            self._infer_model_batch, model_concurrency, model_batch_wait_milliseconds, "image-aesthetics-model-batcher"
        )

    def infer(self, image_source: Any) -> dict[str, float]:
        with self.processing_slots:
            prepared_input = self._prepare_input(image_source)
        return self.model_batcher.infer([prepared_input])[0]

    def close(self) -> None:
        self.model_batcher.close()

    def _create_scenic_text_features(self, clip_module: Any) -> Any:
        prompts = SCENIC_PROMPTS + NON_SCENIC_PROMPTS
        tokens = clip_module.tokenize(prompts).to(self.device)
        with self.torch.inference_mode():
            features = self.model.encode_text(tokens).to(dtype=self.torch.float32)
            features = self.torch.nn.functional.normalize(features, p=2, dim=1)
            scenic = features[: len(SCENIC_PROMPTS)].mean(dim=0)
            non_scenic = features[len(SCENIC_PROMPTS) :].mean(dim=0)
            prototypes = self.torch.stack((scenic, non_scenic))
            prototypes = self.torch.nn.functional.normalize(prototypes, p=2, dim=1)
        if not self.torch.isfinite(prototypes).all().item():
            raise RuntimeError("CLIP returned non-finite scenic prompt embeddings")
        return prototypes

    def _prepare_input(self, image_source: Any) -> PreparedAestheticsInput:
        image = decode_image(image_source)
        return PreparedAestheticsInput(
            model_input=prepare_clip_tensor(image, self.input_resolution, self.torch),
            quality_scores=image_quality_scores(image),
        )

    def _infer_model_batch(self, prepared_inputs: list[PreparedAestheticsInput]) -> list[dict[str, float]]:
        model_input = self.torch.cat([prepared_input.model_input for prepared_input in prepared_inputs], dim=0).to(
            self.device
        )
        with self.torch.inference_mode():
            embedding = self.model.encode_image(model_input).to(dtype=self.torch.float32)
            embedding = self.torch.nn.functional.normalize(embedding, p=2, dim=1)
            expected_shape = (len(prepared_inputs), CLIP_EMBEDDING_DIMENSIONS)
            if embedding.shape != expected_shape:
                raise RuntimeError(f"CLIP returned embedding shape {tuple(embedding.shape)}")
            raw_aesthetic_ratings = self.aesthetic_head(embedding).squeeze(1)
            scenic_probabilities = self.torch.softmax(
                SCENIC_LOGIT_SCALE * embedding @ self.scenic_text_features.T, dim=1
            )
            raw_model_scores = (
                self.torch.stack((raw_aesthetic_ratings, scenic_probabilities[:, 0]), dim=1).to("cpu").tolist()
            )

        return create_aesthetics_responses(prepared_inputs, raw_model_scores)


class Handler(ImageRuntimeRequestHandler):
    pass


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--clip-model", required=True)
    parser.add_argument("--aesthetic-head", required=True)
    add_batched_image_runtime_arguments(parser)
    arguments = parser.parse_args()
    validate_batched_image_runtime_arguments(parser, arguments)

    register_image_decoders()
    Handler.runtime = ImageAestheticsRuntime(
        arguments.clip_model,
        arguments.aesthetic_head,
        arguments.device,
        arguments.processing_concurrency,
        arguments.model_concurrency,
        arguments.model_batch_wait_milliseconds,
    )
    Handler.input_root = Path(arguments.input_root)
    try:
        serve_until_stopped(ModelHTTPServer((arguments.host, arguments.port), Handler))
    finally:
        Handler.runtime.close()


if __name__ == "__main__":
    main()
