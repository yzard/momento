# /// script
# requires-python = ">=3.11"
# dependencies = ["Pillow==12.0.0"]
# ///
"""Export every Momento brand asset from the same opaque artwork.

Run with `uv run src/branding/tooling/generate.py` from any directory.
"""

from io import BytesIO
import json
from pathlib import Path

from PIL import Image, ImageChops, ImageDraw, ImageOps

ROOT = Path(__file__).resolve().parents[3]


PINWHEEL_TILE_RATIO = 0.72
TILE_CORNER_RATIO = 0.2237
ADAPTIVE_VISIBLE_RATIO = 72 / 108
MASKABLE_SAFE_RATIO = 0.80
PINWHEEL_THRESHOLD = 40


def distance_from_white(image: Image.Image) -> Image.Image:
    red, green, blue = ImageOps.invert(image).split()
    return ImageChops.lighter(ImageChops.lighter(red, green), blue)


def tile_master(image: Image.Image) -> Image.Image:
    bbox = (
        distance_from_white(image)
        .point(lambda v: 255 if v > PINWHEEL_THRESHOLD else 0)
        .getbbox()
    )
    if bbox is None:
        raise ValueError("The brand master must contain a pinwheel")
    left, top, right, bottom = bbox
    if left == 0 or top == 0 or right == image.width or bottom == image.height:
        raise ValueError("The pinwheel touches the edge of the brand master")
    side = round((bottom - top) / PINWHEEL_TILE_RATIO)
    tile = Image.new("RGB", (side, side), "white")
    tile.paste(
        image, (round((side - left - right) / 2), round((side - top - bottom) / 2))
    )
    return tile


def resize(image: Image.Image, size: int) -> Image.Image:
    return image.resize((size, size), Image.Resampling.LANCZOS)


def rounded(tile: Image.Image, size: int) -> Image.Image:
    high = 4 * size
    mask = Image.new("L", (high, high))
    ImageDraw.Draw(mask).rounded_rectangle(
        (0, 0, high - 1, high - 1), round(high * TILE_CORNER_RATIO), fill=255
    )
    icon = resize(tile, size)
    icon.putalpha(resize(mask, size))
    return icon


def padded(tile: Image.Image, visible_ratio: float) -> Image.Image:
    side = round(tile.width / visible_ratio)
    canvas = Image.new("RGB", (side, side), "white")
    offset = (side - tile.width) // 2
    canvas.paste(tile, (offset, offset))
    return canvas


def png(image: Image.Image) -> bytes:
    output = BytesIO()
    image.save(output, format="PNG", optimize=True)
    return output.getvalue()


def assets(root: Path) -> dict[Path, bytes]:
    with Image.open(root / "src/branding/resources/momento.png") as source:
        if source.width != source.height:
            raise ValueError("The brand master must be square")
        tile = tile_master(source.convert("RGB"))
    result = {}

    def add(path: str, content: bytes) -> None:
        result[root / path] = content

    for size in (32, 192, 512):
        add(f"src/frontend/public/brand/momento-{size}.png", png(rounded(tile, size)))
    add("src/frontend/public/brand/momento-180.png", png(resize(tile, 180)))
    add(
        "src/frontend/public/brand/momento-maskable-512.png",
        png(resize(padded(tile, MASKABLE_SAFE_RATIO), 512)),
    )
    ico = BytesIO()
    rounded(tile, 64).save(
        ico, format="ICO", sizes=[(16, 16), (32, 32), (48, 48), (64, 64)]
    )
    add("src/frontend/public/favicon.ico", ico.getvalue())
    add(
        "src/ios/Resources/Assets.xcassets/AppIcon.appiconset/AppIcon.png",
        png(resize(tile, 1024)),
    )
    add(
        "src/ios/Resources/Assets.xcassets/BrandMark.imageset/BrandMark.png",
        png(rounded(tile, 256)),
    )
    add(
        "src/ios/Resources/Assets.xcassets/BrandMark.imageset/Contents.json",
        json.dumps(
            {
                "images": [{"filename": "BrandMark.png", "idiom": "universal"}],
                "info": {"author": "xcode", "version": 1},
            },
            indent=2,
        ).encode()
        + b"\n",
    )
    android = "src/android/app/src/main/res/drawable-nodpi"
    add(f"{android}/momento_brand.png", png(rounded(tile, 512)))
    foreground = resize(padded(tile, ADAPTIVE_VISIBLE_RATIO), 432)
    add(f"{android}/ic_launcher_foreground.png", png(foreground))
    alpha = distance_from_white(foreground).point(
        lambda value: min(255, max(0, (value - 10) * 255 // 25))
    )
    monochrome = Image.new("RGBA", foreground.size)
    monochrome.putalpha(alpha)
    add(f"{android}/ic_launcher_monochrome.png", png(monochrome))
    return result


def main() -> None:
    for path, content in assets(ROOT).items():
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(content)


if __name__ == "__main__":
    main()
