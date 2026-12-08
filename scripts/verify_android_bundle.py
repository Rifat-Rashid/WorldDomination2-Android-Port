#!/usr/bin/env python3
"""Validate release bundle contents and 64-bit ELF alignment without Android tools."""
from pathlib import Path
import argparse
import hashlib
import struct
import sys
import xml.etree.ElementTree as ET
from zipfile import ZipFile, BadZipFile

ANDROID = "{http://schemas.android.com/apk/res/android}"
DIST = "{http://schemas.android.com/apk/distribution}"
PLAY_APPLICATION_ID = "com.rashid.worlddomination2"
QWEN_PACK = "qwen_model_pack"
QWEN_MODEL_ENTRY = f"{QWEN_PACK}/assets/wd2-local-ai/opponent.gguf"
QWEN_MODEL_PIN = Path(__file__).resolve().parents[1] / QWEN_PACK / "model.properties"
ABIS = ("arm64-v8a", "armeabi-v7a", "x86", "x86_64")
QWEN_ABIS = ("arm64-v8a", "x86_64")
TITLE_MENU_ASSETS = ("logo.png", "steel-backlight.png", "continue-halo.png",
                     "orange-plate.png", "new-game-plate.png", "steel-plate.png",
                     "button-caps.fnt", "button-caps.png")
GENERATED_AUDIO_FILES = (
    "anti-air-gun-eight.wav", "anti-air-rotate.wav",
    "anti-rocket-fire.wav", "manifest.json",
)
REQUIRED_UI = ("terrain/manifest.json", "terrain/ocean.png", "battle-terrain.png", "neutral-button.png", "resource-menu-hd.png", "message-well.png",
               "action-tubes.png", "technology-hd/technology-0.png",
               "confirm-turn.png", "turn-announcements.png", "turn-announcements.json",
               "action-menus/menus.json", "action-menus/diplomacy.png",
               "action-menus/propaganda2.png", "action-menus/defense-antiAir.png",
               "action-menus/attack2-soldier1.png", "action-menus/preAttack-rocket1.png",
               "action-menus/preAttack3-warhead.png", "action-menus/diplomacyOffer.png",
               "action-menus/religion-chr.png", "action-menus/media-opinion.png",
               "action-menus/skip_action.png", "action-menus/production_error.png",
               "action-menus/research_error-chr.png", "action-menus/research_error-mus.png",
               "action-menus/research_error-bhu.png", "action-menus/research_error-com.png",
               "action-menus/research_error-jew.png",
               "stock-controls/counter.png", "stock-controls/unavailable.png",
               "stock-controls/eligible.png", "stock-controls/selected.png")


def verify_elf64(data):
    if len(data) < 64 or data[:6] != b"\x7fELF\x02\x01":
        raise ValueError("Expected a little-endian ELF64 native library")
    offset = struct.unpack_from("<Q", data, 32)[0]
    size, count = struct.unpack_from("<HH", data, 54)
    if size < 56 or count == 0 or offset + size * count > len(data):
        raise ValueError("Invalid ELF program header table")
    loads = 0
    for index in range(count):
        start = offset + index * size
        if struct.unpack_from("<I", data, start)[0] != 1:
            continue
        loads += 1
        file_offset, address = struct.unpack_from("<QQ", data, start + 8)
        alignment = struct.unpack_from("<Q", data, start + 48)[0]
        if alignment < 16384 or alignment & (alignment - 1):
            raise ValueError("Native LOAD segment does not support 16 KB pages")
        if file_offset % 16384 != address % 16384:
            raise ValueError("Native LOAD offsets are incompatible with 16 KB pages")
    if loads == 0:
        raise ValueError("Native library has no LOAD segments")


def verify_manifest(text, require_downloader=False):
    manifest = ET.fromstring(text)
    application = manifest.find("application")
    if application is None or application.get(ANDROID + "debuggable", "false") != "false":
        raise ValueError("Release application must not be debuggable")
    if application.get(ANDROID + "appCategory") not in ("game", "0"):
        raise ValueError("The landscape release must declare the Android game category")
    if int(manifest.get(ANDROID + "versionCode", "0")) <= 0:
        raise ValueError("Missing positive release version code")
    if not manifest.get(ANDROID + "versionName"):
        raise ValueError("Missing release version name")
    application_id = manifest.get("package")
    if application_id != PLAY_APPLICATION_ID:
        raise ValueError(f"Release package must be {PLAY_APPLICATION_ID}, found {application_id or 'none'}")
    internet = any(p.get(ANDROID + "name") == "android.permission.INTERNET"
                   for p in manifest.findall("uses-permission"))
    if require_downloader and not internet:
        raise ValueError("The stock Qwen downloader requires INTERNET permission")
    if internet and application.get(ANDROID + "usesCleartextTraffic") != "false":
        raise ValueError("Optional model provisioning with INTERNET requires TLS-only traffic")


def verify_model_delivery_manifest(text):
    manifest = ET.fromstring(text)
    module = manifest.find(DIST + "module")
    if (manifest.get("split") != QWEN_PACK or module is None
            or module.get(DIST + "type") != "asset-pack"
            or module.find(f"{DIST}delivery/{DIST}install-time") is None):
        raise ValueError("The tuned opponent model must use its install-time Play asset pack")


def verify_play_model(bundle, pin_path=QWEN_MODEL_PIN):
    pins = dict(line.split("=", 1) for line in pin_path.read_text(encoding="utf-8").splitlines()
                if line and not line.startswith("#"))
    names = bundle.namelist()
    if names.count(QWEN_MODEL_ENTRY) != 1:
        raise ValueError("The pinned 200,000-decision Qwen model must appear once in the asset pack")
    if bundle.getinfo(QWEN_MODEL_ENTRY).file_size != int(pins["bytes"]):
        raise ValueError("The packaged Qwen model has the wrong size")
    digest = hashlib.sha256()
    with bundle.open(QWEN_MODEL_ENTRY) as model:
        for block in iter(lambda: model.read(1024 * 1024), b""):
            digest.update(block)
    if digest.hexdigest() != pins["sha256"]:
        raise ValueError("The packaged Qwen model does not match the selected export")
    for name in (f"{QWEN_PACK}/manifest/AndroidManifest.xml", f"{QWEN_PACK}/assets/qwen-license.txt"):
        if name not in names:
            raise ValueError(f"Missing opponent asset pack entry: {name}")


def verify_bundle(path, audio_directory, require_upload=False):
    with ZipFile(path) as bundle:
        entries = set(bundle.namelist())
        for name in ("BundleConfig.pb", "base/manifest/AndroidManifest.xml", "base/dex/classes.dex"):
            if name not in entries:
                raise ValueError(f"Missing app bundle entry: {name}")
        for abi in ABIS:
            name = f"base/lib/{abi}/libgdx.so"
            if name not in entries:
                raise ValueError(f"Missing native library: {name}")
            if abi in ("arm64-v8a", "x86_64"):
                verify_elf64(bundle.read(name))
            runtime = f"base/lib/{abi}/libwd2_qwen.so"
            if abi in QWEN_ABIS:
                if runtime not in entries:
                    raise ValueError(f"Missing Qwen native library: {runtime}")
                verify_elf64(bundle.read(runtime))
            elif runtime in entries:
                raise ValueError(f"Qwen native library shipped for unsupported ABI: {runtime}")
        sources = sorted(audio_directory.glob("*.mp3.gz"))
        if not sources:
            raise ValueError("No original audio sources found")
        for source in sources:
            name = f"base/assets/original/runtime/audio/{source.name[:-3]}"
            if name not in entries:
                raise ValueError(f"Missing original audio: {name}")
        generated_directory = audio_directory.parents[2] / "generated/audio"
        for filename in GENERATED_AUDIO_FILES:
            source = generated_directory / filename
            if not source.is_file():
                raise ValueError(f"Missing generated audio source: {source}")
            name = f"base/assets/generated/audio/{filename}"
            if name not in entries:
                raise ValueError(f"Missing generated audio from bundle: {name}")
            if bundle.read(name) != source.read_bytes():
                raise ValueError(f"Generated audio differs from source: {name}")
        for image in REQUIRED_UI:
            name = "base/assets/original/ui/" + image
            if name not in entries:
                raise ValueError(f"Latest UI artwork missing from beta: {image}")
        for title_asset in TITLE_MENU_ASSETS:
            if f"base/assets/title-menu/{title_asset}" not in entries:
                raise ValueError(f"Title menu asset missing from beta: {title_asset}")
        for island in range(5):
            for faith in ("chr", "bhu", "com", "jew", "mus"):
                name = f"base/assets/original/ui/terrain/island-{island}-{faith}.png"
                if name not in entries:
                    raise ValueError(f"Original terrain variant missing from beta: {name}")
        forbidden = (".swf", ".py", ".pyc", ".jks", ".keystore", ".aab", ".apk", ".gguf")
        for name in entries:
            if name == QWEN_MODEL_ENTRY:
                continue
            if name.lower().endswith(forbidden) or "/analysis/" in name.lower():
                raise ValueError(f"Development/reference file packaged: {name}")
        if require_upload and not any(n.startswith("META-INF/") and
                                      n.endswith((".RSA", ".EC", ".DSA")) for n in entries):
            raise ValueError("App bundle is unsigned; an upload key is required")
        has_model_pack = any(name.startswith(QWEN_PACK + "/") for name in entries)
        if has_model_pack:
            verify_play_model(bundle)
        return has_model_pack


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("bundle", type=Path)
    parser.add_argument("--audio-directory", type=Path,
                        default=Path("app/src/main/assets/original/runtime/audio"))
    parser.add_argument("--manifest", type=Path, required=True,
                        help="XML produced by bundletool dump manifest")
    parser.add_argument("--require-upload", action="store_true")
    parser.add_argument("--model-pack-manifest", type=Path,
                        help="XML produced by bundletool dump manifest --module=qwen_model_pack")
    args = parser.parse_args()
    try:
        has_model_pack = verify_bundle(args.bundle, args.audio_directory, args.require_upload)
        verify_manifest(args.manifest.read_text(encoding="utf-8-sig"), require_downloader=not has_model_pack)
        if args.model_pack_manifest is not None:
            if not has_model_pack:
                raise ValueError("The supplied model pack manifest has no corresponding bundle module")
            verify_model_delivery_manifest(args.model_pack_manifest.read_text(encoding="utf-8-sig"))
        elif args.require_upload and has_model_pack:
            raise ValueError("Pass the model asset pack manifest with --model-pack-manifest")
    except (ValueError, OSError, BadZipFile, ET.ParseError, struct.error) as error:
        print(f"Release validation failed: {error}", file=sys.stderr)
        return 1
    print("Verified release manifest, latest UI, original and generated audio, four ABIs, and 16 KB ELF alignment")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
