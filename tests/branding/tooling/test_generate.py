import importlib.util
import tempfile
import unittest
from io import BytesIO
from pathlib import Path

from PIL import Image, ImageChops

ROOT = Path(__file__).resolve().parents[3]
SPEC = importlib.util.spec_from_file_location(
    "brand_generator", ROOT / "src/branding/tooling/generate.py"
)
MODULE = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(MODULE)


def silhouette(icon, name):
    if "monochrome" in name:
        strength = icon.getchannel("A")
    else:
        rgba = icon.convert("RGBA")
        white = Image.new("RGB", icon.size, "white")
        pixels = white.copy()
        pixels.paste(rgba, mask=rgba.getchannel("A"))
        r, g, b = ImageChops.difference(pixels, white).split()
        strength = ImageChops.lighter(r, ImageChops.lighter(g, b))
    return strength.point(lambda v: 255 if v > MODULE.PINWHEEL_THRESHOLD else 0)


class BrandAssetsTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.assets = MODULE.assets(ROOT)
        cls.frames = []
        for path, content in cls.assets.items():
            if path.suffix == ".json":
                continue
            with Image.open(BytesIO(content)) as icon:
                if path.suffix == ".ico":
                    for size in sorted(icon.ico.sizes()):
                        cls.frames.append((path.name, icon.ico.getimage(size)))
                else:
                    cls.frames.append((path.name, icon.copy()))

    def test_platform_assets_match_one_master(self):
        for path, content in self.assets.items():
            with self.subTest(asset=path.relative_to(ROOT)):
                self.assertEqual(path.read_bytes(), content)
        self.assertEqual(
            [im.width for name, im in self.frames if name == "favicon.ico"],
            [16, 32, 48, 64],
        )

    def test_pinwheel_extent_is_72_percent_of_visible_tile(self):
        for name, icon in self.frames:
            with self.subTest(asset=name, size=icon.width):
                visible = icon.width
                if name.startswith("ic_launcher_"):
                    visible *= 72 / 108
                elif "maskable" in name:
                    visible *= 0.8
                left, top, right, bottom = silhouette(icon, name).getbbox()
                self.assertAlmostEqual(
                    (bottom - top) / visible, 0.72, delta=max(0.01, 1.5 / visible)
                )
                for center in ((top + bottom) / 2, (left + right) / 2):
                    self.assertAlmostEqual(
                        center, icon.width / 2, delta=max(1, 0.01 * icon.width)
                    )

    def test_adaptive_pinwheel_inside_safe_zone(self):
        for name, icon in self.frames:
            if not name.startswith("ic_launcher_"):
                continue
            with self.subTest(asset=name):
                mask = silhouette(icon, name)
                pixels = mask.load()
                radius = icon.width * 33 / 108
                center = icon.width / 2
                self.assertFalse(
                    any(
                        (x + 0.5 - center) ** 2 + (y + 0.5 - center) ** 2 > radius**2
                        for y in range(mask.height)
                        for x in range(mask.width)
                        if pixels[x, y]
                    )
                )

    def test_tile_classes(self):
        for name, icon in self.frames:
            with self.subTest(asset=name, size=icon.width):
                self.assertEqual(icon.width, icon.height)
                if name == "ic_launcher_monochrome.png":
                    self.assertEqual(icon.mode, "RGBA")
                    self.assertEqual(icon.getpixel((0, 0))[3], 0)
                    self.assertEqual(icon.getchannel("A").getextrema(), (0, 255))
                elif name in {
                    "AppIcon.png",
                    "momento-180.png",
                    "momento-maskable-512.png",
                    "ic_launcher_foreground.png",
                }:
                    self.assertEqual(icon.mode, "RGB")
                    self.assertGreaterEqual(min(icon.getpixel((0, 0))), 248)
                else:
                    self.assertEqual(icon.mode, "RGBA")
                    self.assertEqual(icon.getpixel((0, 0))[3], 0)
                    self.assertEqual(
                        icon.getpixel((icon.width // 2, icon.height // 2))[3], 255
                    )
                    self.assertEqual(
                        icon.getpixel((round(0.2237 * icon.width), icon.height // 2))[
                            3
                        ],
                        255,
                    )
                    # Sample white at the side. The pinwheel crosses the corner-radius x coordinate.
                    edge = icon.getpixel((1, icon.height // 2))
                    self.assertEqual(edge[3], 255)
                    self.assertGreaterEqual(min(edge[:3]), 248)

    def assert_invalid_master(self, image, error):
        with tempfile.TemporaryDirectory(dir=ROOT / "build/tmp") as directory:
            root = Path(directory)
            master = root / "src/branding/resources/momento.png"
            master.parent.mkdir(parents=True)
            image.save(master)
            with self.assertRaisesRegex(ValueError, error):
                MODULE.assets(root)

    def test_rejects_non_square_master(self):
        self.assert_invalid_master(Image.new("RGB", (32, 16), "white"), "square")

    def test_rejects_master_without_pinwheel(self):
        self.assert_invalid_master(
            Image.new("RGB", (32, 32), "white"), "contain a pinwheel"
        )

    def test_rejects_pinwheel_on_edge(self):
        master = Image.new("RGB", (32, 32), "white")
        master.putpixel((0, 16), (0, 0, 0))
        self.assert_invalid_master(master, "edge")
