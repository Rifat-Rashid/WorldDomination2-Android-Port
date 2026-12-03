import gzip
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile
import unittest
from zipfile import ZIP_DEFLATED, ZIP_STORED, ZipFile


ROOT = Path(__file__).resolve().parents[2]
STARTUP = Path("original/runtime/audio/58_interface_startup.wav.mp3.gz")


class PackagedAudioTest(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)
        source = self.root / STARTUP
        source.parent.mkdir(parents=True)
        shutil.copyfile(ROOT / "app/src/main/assets" / STARTUP, source)
        self.original = gzip.decompress(source.read_bytes())
        self.audio_dir = source.parent

    def verify(self, audio, compression):
        apk = self.root / "debug.apk"
        with ZipFile(apk, "w") as archive:
            archive.writestr("assets/" + STARTUP.with_suffix("").as_posix(), audio, compression)
            for abi in ("arm64-v8a", "armeabi-v7a", "x86", "x86_64"):
                archive.writestr(f"lib/{abi}/libgdx.so", b"")
        return subprocess.run(
            [sys.executable, str(ROOT / "scripts/verify_android_apk.py"), str(apk), str(self.audio_dir)],
            capture_output=True, text=True,
        )

    def test_uncompressed_original_is_accepted(self):
        result = self.verify(self.original, ZIP_STORED)
        self.assertEqual(0, result.returncode, result.stderr)

    def test_deflated_original_cannot_supply_an_android_asset_descriptor(self):
        result = self.verify(self.original, ZIP_DEFLATED)
        self.assertEqual(1, result.returncode)
        self.assertIn("descriptor for compressed audio", result.stderr)

    def test_a_truncated_track_with_the_original_header_is_rejected(self):
        result = self.verify(self.original[:32], ZIP_STORED)
        self.assertEqual(1, result.returncode)
        self.assertIn("differs from its original source", result.stderr)
