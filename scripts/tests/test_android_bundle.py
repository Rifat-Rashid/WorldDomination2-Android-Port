import importlib.util
import hashlib
import io
from pathlib import Path
import struct
import tempfile
import unittest
from zipfile import ZipFile

spec = importlib.util.spec_from_file_location("bundle_check", Path(__file__).parents[1] / "verify_android_bundle.py")
check = importlib.util.module_from_spec(spec)
spec.loader.exec_module(check)


def elf(alignment=16384, file_offset=0, address=0):
    data = bytearray(120)
    data[:6] = b"\x7fELF\x02\x01"
    struct.pack_into("<Q", data, 32, 64)
    struct.pack_into("<HH", data, 54, 56, 1)
    struct.pack_into("<I", data, 64, 1)
    struct.pack_into("<QQ", data, 72, file_offset, address)
    struct.pack_into("<Q", data, 112, alignment)
    return data


class NativeReleaseTests(unittest.TestCase):
    def test_accepts_16k_aligned_native_library(self):
        check.verify_elf64(elf())

    def test_rejects_legacy_4k_alignment(self):
        with self.assertRaisesRegex(ValueError, "16 KB"):
            check.verify_elf64(elf(4096))

    def test_rejects_mismatched_segment_offsets(self):
        with self.assertRaisesRegex(ValueError, "offsets"):
            check.verify_elf64(elf(file_offset=4096))

    def test_rejects_truncated_or_non_elf_data(self):
        for data in (b"", b"not a shared object", elf()[:65]):
            with self.subTest(length=len(data)), self.assertRaises(ValueError):
                check.verify_elf64(data)

    def test_rejects_non_power_of_two_alignment(self):
        with self.assertRaises(ValueError):
            check.verify_elf64(elf(24576))

    def test_rejects_missing_load_segments(self):
        data = elf()
        struct.pack_into("<I", data, 64, 0)
        with self.assertRaisesRegex(ValueError, "LOAD"):
            check.verify_elf64(data)


class ReleaseManifestTests(unittest.TestCase):
    source = ('<manifest xmlns:android="http://schemas.android.com/apk/res/android" '
              'package="com.rashid.worlddomination2" android:versionCode="2" android:versionName="0.1.0-beta.1">'
              '<application android:appCategory="game" android:debuggable="false" /></manifest>')

    def test_accepts_non_debuggable_release(self):
        check.verify_manifest(self.source)
        check.verify_manifest(self.source.replace('appCategory="game"', 'appCategory="0"'))

    def test_requires_game_category_for_large_screen_landscape(self):
        with self.assertRaisesRegex(ValueError, "game category"):
            check.verify_manifest(self.source.replace('android:appCategory="game"', ''))

    def test_rejects_debuggable_release(self):
        with self.assertRaisesRegex(ValueError, "debuggable"):
            check.verify_manifest(self.source.replace('debuggable="false"', 'debuggable="true"'))

    def test_rejects_an_unregistered_release_package(self):
        for wrong in ("com.example.worlddomination", "com.rashid.worlddomination2.qa"):
            text = self.source.replace("com.rashid.worlddomination2", wrong)
            with self.subTest(package=wrong), self.assertRaisesRegex(ValueError, "Release package must be"):
                check.verify_manifest(text)

    def test_rejects_a_missing_release_package(self):
        text = self.source.replace('package="com.rashid.worlddomination2" ', '')
        with self.assertRaisesRegex(ValueError, "found none"):
            check.verify_manifest(text)

    def test_release_internet_requires_cleartext_traffic_disabled(self):
        text = self.source.replace("<application", '<uses-permission android:name="android.permission.INTERNET" /><application')
        with self.assertRaisesRegex(ValueError, "INTERNET"):
            check.verify_manifest(text)
        check.verify_manifest(text.replace("<application", '<application android:usesCleartextTraffic="false"'))

    def test_version_code_must_be_positive(self):
        with self.assertRaisesRegex(ValueError, "version code"):
            check.verify_manifest(self.source.replace('versionCode="2"', 'versionCode="0"'))

    def test_stock_download_requires_internet(self):
        with self.assertRaisesRegex(ValueError, "downloader requires INTERNET"):
            check.verify_manifest(self.source, require_downloader=True)


class OpponentModelAssetPackTests(unittest.TestCase):
    source_manifest = (f'<manifest xmlns:dist="http://schemas.android.com/apk/distribution" '
                       f'split="{check.QWEN_PACK}"><dist:module dist:type="asset-pack">'
                       '<dist:delivery><dist:install-time /></dist:delivery>'
                       '</dist:module></manifest>')

    def test_requires_install_time_delivery_for_offline_use(self):
        check.verify_model_delivery_manifest(self.source_manifest)
        with self.assertRaisesRegex(ValueError, "install-time"):
            check.verify_model_delivery_manifest(self.source_manifest.replace("install-time", "on-demand"))

    def test_hashes_model_bytes_and_rejects_missing_or_wrong_payload(self):
        weights = b"GGUF fixture"
        with tempfile.TemporaryDirectory() as temporary:
            pins = Path(temporary) / "model.properties"
            pins.write_text(f"bytes={len(weights)}\nsha256={hashlib.sha256(weights).hexdigest()}\n",
                            encoding="utf-8")
            for model, error in ((weights, None), (b"", "wrong size"),
                                 (b"GGUF altered", "selected export"), (None, "must appear once")):
                with (self.subTest(error=error), ZipFile(io.BytesIO(), "w") as bundle):
                    bundle.writestr(f"{check.QWEN_PACK}/manifest/AndroidManifest.xml", b"manifest")
                    bundle.writestr(f"{check.QWEN_PACK}/assets/qwen-license.txt", b"license")
                    if model is not None:
                        bundle.writestr(check.QWEN_MODEL_ENTRY, model)
                    if error is None:
                        check.verify_play_model(bundle, pins)
                    else:
                        with self.assertRaisesRegex(ValueError, error):
                            check.verify_play_model(bundle, pins)


class GeneratedAudioBundleTests(unittest.TestCase):
    def make_bundle(self, audio_directory, missing=None, corrupt=None, qwen_abis=check.QWEN_ABIS,
                    missing_title=None):
        entries = {
            "BundleConfig.pb": b"config",
            "base/manifest/AndroidManifest.xml": b"binary manifest",
            "base/dex/classes.dex": b"dex",
            "base/assets/original/runtime/audio/original.mp3": b"source",
        }
        for abi in check.ABIS:
            entries[f"base/lib/{abi}/libgdx.so"] = bytes(elf())
        for abi in qwen_abis:
            entries[f"base/lib/{abi}/libwd2_qwen.so"] = bytes(elf())
        for image in check.REQUIRED_UI:
            entries["base/assets/original/ui/" + image] = b"art"
        for asset in check.TITLE_MENU_ASSETS:
            if asset != missing_title:
                entries["base/assets/title-menu/" + asset] = b"title"
        for island in range(5):
            for faith in ("chr", "bhu", "com", "jew", "mus"):
                entries[f"base/assets/original/ui/terrain/island-{island}-{faith}.png"] = b"art"
        generated = audio_directory.parents[2] / "generated/audio"
        for filename in check.GENERATED_AUDIO_FILES:
            name = "base/assets/generated/audio/" + filename
            entries[name] = (generated / filename).read_bytes()
        if missing is not None:
            del entries["base/assets/generated/audio/" + missing]
        if corrupt is not None:
            name = "base/assets/generated/audio/" + corrupt
            entries[name] += b"corrupt"
        archive = io.BytesIO()
        with ZipFile(archive, "w") as bundle:
            for name, data in entries.items():
                bundle.writestr(name, data)
        archive.seek(0)
        return archive

    def source_directory(self, root):
        assets = Path(root) / "app/src/main/assets"
        audio = assets / "original/runtime/audio"
        audio.mkdir(parents=True)
        (audio / "original.mp3.gz").write_bytes(b"source")
        generated = assets / "generated/audio"
        generated.mkdir(parents=True)
        for filename in check.GENERATED_AUDIO_FILES:
            (generated / filename).write_bytes(("source:" + filename).encode())
        return audio

    def test_accepts_all_generated_audio_with_exact_source_bytes(self):
        with tempfile.TemporaryDirectory() as temporary:
            audio = self.source_directory(temporary)
            check.verify_bundle(self.make_bundle(audio), audio)

    def test_upload_accepts_stock_download_and_rejects_incomplete_optional_pack(self):
        with tempfile.TemporaryDirectory() as temporary:
            audio = self.source_directory(temporary)
            archive = self.make_bundle(audio)
            with self.assertRaisesRegex(ValueError, "unsigned"):
                check.verify_bundle(archive, audio, require_upload=True)
            with ZipFile(archive, "a") as bundle:
                bundle.writestr("META-INF/UPLOAD.RSA", b"signature entry fixture")
            self.assertFalse(check.verify_bundle(archive, audio, require_upload=True))
            with ZipFile(archive, "a") as bundle:
                bundle.writestr(f"{check.QWEN_PACK}/manifest/AndroidManifest.xml", b"incomplete")
            with self.assertRaisesRegex(ValueError, "must appear once"):
                check.verify_bundle(archive, audio, require_upload=True)

    def test_requires_qwen_native_libraries_for_both_supported_abis(self):
        with tempfile.TemporaryDirectory() as temporary:
            audio = self.source_directory(temporary)
            with self.assertRaisesRegex(ValueError, "Missing Qwen native library"):
                check.verify_bundle(self.make_bundle(audio, qwen_abis=("arm64-v8a",)), audio)
            with self.assertRaisesRegex(ValueError, "unsupported ABI"):
                check.verify_bundle(self.make_bundle(audio, qwen_abis=(*check.QWEN_ABIS, "x86")), audio)

    def test_requires_both_plates_and_live_lettering_in_the_release(self):
        with tempfile.TemporaryDirectory() as temporary:
            audio = self.source_directory(temporary)
            for asset in ("orange-plate.png", "new-game-plate.png",
                          "button-caps.fnt", "button-caps.png"):
                with self.subTest(asset=asset), self.assertRaisesRegex(ValueError, "Title menu asset missing"):
                    check.verify_bundle(self.make_bundle(audio, missing_title=asset), audio)

    def test_rejects_each_missing_generated_audio_bundle_entry(self):
        with tempfile.TemporaryDirectory() as temporary:
            audio = self.source_directory(temporary)
            for filename in check.GENERATED_AUDIO_FILES:
                with self.subTest(filename=filename), self.assertRaisesRegex(
                        ValueError, "Missing generated audio from bundle"):
                    check.verify_bundle(self.make_bundle(audio, missing=filename), audio)

    def test_rejects_each_corrupt_generated_audio_bundle_entry(self):
        with tempfile.TemporaryDirectory() as temporary:
            audio = self.source_directory(temporary)
            for filename in check.GENERATED_AUDIO_FILES:
                with self.subTest(filename=filename), self.assertRaisesRegex(
                        ValueError, "Generated audio differs from source"):
                    check.verify_bundle(self.make_bundle(audio, corrupt=filename), audio)

    def test_rejects_missing_generated_audio_source(self):
        with tempfile.TemporaryDirectory() as temporary:
            audio = self.source_directory(temporary)
            archive = self.make_bundle(audio)
            (audio.parents[2] / "generated/audio/anti-air-gun-eight.wav").unlink()
            with self.assertRaisesRegex(ValueError, "Missing generated audio source"):
                check.verify_bundle(archive, audio)


if __name__ == "__main__":
    unittest.main()
