"""Packaged lossless WebP artwork must decode to the exact pixels of the PNG it replaced."""
import hashlib
import json
import unittest
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parents[2]
MAIN = ROOT / 'app/src/main'
FIXTURE = ROOT / 'app/src/test/resources/lossless-webp-pixels.json'


class LosslessWebpAssetsTest(unittest.TestCase):
    def test_every_webp_decodes_to_its_recorded_png_pixels(self):
        images = json.loads(FIXTURE.read_text(encoding='utf-8'))['images']
        self.assertEqual(158, len(images))
        for name, expected in images.items():
            with self.subTest(name=name):
                with Image.open(MAIN / name) as image:
                    self.assertEqual('WEBP', image.format)
                    image.load()
                    pixels = image.convert('RGBA')
                self.assertEqual((expected['width'], expected['height']), pixels.size)
                self.assertEqual(expected['rgbaSha256'], hashlib.sha256(pixels.tobytes()).hexdigest())

    def test_pixel_hash_detects_a_single_changed_channel(self):
        name, expected = next(iter(json.loads(FIXTURE.read_text(encoding='utf-8'))['images'].items()))
        with Image.open(MAIN / name) as image:
            pixels = bytearray(image.convert('RGBA').tobytes())
        pixels[len(pixels) // 2] ^= 1
        self.assertNotEqual(expected['rgbaSha256'], hashlib.sha256(bytes(pixels)).hexdigest())


if __name__ == '__main__':
    unittest.main()
