"""Prepare the original leader-monitor overlays for the packaged Android atlas.

Usage example
    python scripts/prepare_leader_monitors.py --reference-root PATH

The reference checkout and its requirements.txt (pygame-ce, Pillow, resvg-py)
are needed only to regenerate or verify these assets. Android uses the
checked-in PNG and does not run this script. Optional --output and --metrics
paths must point outside the reference checkout.
"""

import argparse
from io import BytesIO
import json
import os
from pathlib import Path
import sys
from tempfile import NamedTemporaryFile

ROOT = Path(__file__).resolve().parents[1]
TARGET = ROOT / "app/src/main/assets/original/ui/leader-monitor/startup.png"
REGION_WIDTH = 61
REGION_HEIGHT = 65
REGION_SIZE = (REGION_WIDTH, REGION_HEIGHT)
TILE_WIDTH = REGION_WIDTH + 2
TILE_HEIGHT = REGION_HEIGHT + 2
TILE_FRAMES = (1, 3, 4, 15, 16, 18)
SLOT_COUNT = 4
HUD_EXCLUSIONS = ("centerScreen", "tubeMC1", "tubeMC2", "actionHatch3")
ORIGINAL_LEADERS = (1, 2, 3, 4)
ALTERNATE_LEADERS = (3, 4, 5, 6)


def capture(selected_leaders, *, verify=False):
    import pygame
    from PIL import Image
    from wd2.runtime import get
    from wd2.setup_menu import SetupMenu
    from wd2.surface_renderer import SurfaceRenderer

    menu = SetupMenu(0)
    try:
        menu.play_battles = True
        menu.press("splashScreenMC")
        for leader in selected_leaders:
            menu.press(f"BTN_allLeaders_screen{leader}")
        menu.press("btn_start")
        if menu.gameplay is None:
            raise ValueError("The reference setup could not start a match")
        rasterizer = SurfaceRenderer(menu.renderer, pygame) if verify else None
        partial = SurfaceRenderer.partial
        interface = menu.gameplay.interface.node
        captures = {}
        for _ in range(30):
            for slot in range(SLOT_COUNT):
                monitor = get(menu.gameplay.interface, f"leaderMC{slot + 1}").node
                key = (slot, monitor.frame)
                if monitor.frame not in TILE_FRAMES or key in captures:
                    continue
                shape = next(layer for layer in monitor.ordered() if layer.name == "")
                x = 211 + 93 * slot
                y = 18
                if rasterizer is None:
                    # Preserve the original fill, transparency, and stage registration.
                    shell = partial(monitor, [shape])
                    hud = partial(interface, [shell])
                    stage = partial(menu.tree, [hud])
                    with Image.open(BytesIO(menu.renderer.png(stage, (800, 600), None))) as image:
                        captures[key] = image.convert("RGBA").crop(
                            (x, y, x + REGION_WIDTH, y + REGION_HEIGHT))
                    continue

                # The phone renderer supplies an independent oracle. A second pass
                # omitting the moving layer leaves the live face and HUD beneath it.
                hud = partial(interface, [
                    layer for layer in interface.ordered() if layer.name not in HUD_EXCLUSIONS
                ])
                stage = partial(menu.tree, [
                    hud if layer is interface else layer
                    for layer in menu.tree.ordered() if layer.name != "battleMC"
                ])
                full = rasterizer.frame(stage)
                hud.children[monitor.depth] = partial(monitor, [
                    layer for layer in monitor.ordered() if layer is not shape
                ])
                background = rasterizer.frame(stage)
                rect = pygame.Rect(x, y, REGION_WIDTH, REGION_HEIGHT)
                captures[key] = (
                    Image.frombytes("RGB", REGION_SIZE,
                                    pygame.image.tobytes(background.subsurface(rect), "RGB")),
                    Image.frombytes("RGB", REGION_SIZE,
                                    pygame.image.tobytes(full.subsurface(rect), "RGB")),
                )
            menu.step(1)
    finally:
        menu.audio.close()
    expected = {(slot, frame) for slot in range(SLOT_COUNT) for frame in TILE_FRAMES}
    if captures.keys() != expected:
        raise ValueError(f"Missing reference monitor frames {sorted(expected - captures.keys())}")
    return captures


def extrude(tile, atlas, slot, row):
    x = slot * TILE_WIDTH + 1
    y = row * TILE_HEIGHT + 1
    width, height = tile.size
    atlas.paste(tile, (x, y))
    atlas.paste(tile.crop((0, 0, 1, height)), (x - 1, y))
    atlas.paste(tile.crop((width - 1, 0, width, height)), (x + width, y))
    atlas.paste(atlas.crop((x - 1, y, x + width + 1, y + 1)), (x - 1, y - 1))
    last_row = y + height - 1
    atlas.paste(atlas.crop((x - 1, last_row, x + width + 1, last_row + 1)),
                (x - 1, y + height))


def compare(tile, base, reference):
    from PIL import Image, ImageChops, ImageStat

    overlaid = Image.alpha_composite(base.convert("RGBA"), tile).convert("RGB")
    difference = ImageChops.difference(overlaid, reference)
    red, green, blue = difference.split()
    maximum_difference = ImageChops.lighter(ImageChops.lighter(red, green), blue)
    counts = maximum_difference.histogram()
    missing_layer = ImageChops.difference(base, reference)
    return {
        "maxChannelError": maximum_difference.getextrema()[1],
        "meanChannelError": sum(ImageStat.Stat(difference).mean) / 3,
        "pixelsWithAnyDifference": sum(counts[1:]),
        "pixelsAboveOne": sum(counts[2:]),
        "pixelsAboveTwo": sum(counts[3:]),
        "missingLayerMeanChannelError": sum(ImageStat.Stat(missing_layer).mean) / 3,
    }


def write_output(path, content):
    # Replace the directory entry so an existing hard link never changes its source.
    path.parent.mkdir(parents=True, exist_ok=True)
    with NamedTemporaryFile(dir=path.parent, delete=False) as temporary:
        temporary_path = Path(temporary.name)
        try:
            temporary.write(content)
            temporary.close()
            temporary_path.replace(path)
        finally:
            temporary_path.unlink(missing_ok=True)


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__,
                                     formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--reference-root", required=True, type=Path,
                        help="read-only Python reference checkout")
    parser.add_argument("--output", type=Path, default=TARGET,
                        help="destination PNG (defaults to the packaged atlas)")
    parser.add_argument("--metrics", type=Path,
                        help="optional JSON report of the source recomposition checks")
    args = parser.parse_args(argv)

    reference = args.reference_root.resolve()
    if not (reference / "wd2" / "setup_menu.py").is_file():
        parser.error("--reference-root must contain the Python reference package")
    output = args.output.resolve()
    metrics = args.metrics.resolve() if args.metrics is not None else None
    if output.is_relative_to(reference) or (metrics is not None and metrics.is_relative_to(reference)):
        parser.error("--output and --metrics must point outside the read-only reference checkout")
    if output == metrics:
        parser.error("--output and --metrics must be distinct files")

    sys.dont_write_bytecode = True
    sys.path.insert(0, str(reference))
    os.environ["SDL_VIDEODRIVER"] = "dummy"
    os.environ["SDL_AUDIODRIVER"] = "dummy"
    os.environ["PYGAME_HIDE_SUPPORT_PROMPT"] = "1"
    import pygame
    from PIL import Image

    pygame.init()
    try:
        pygame.display.set_mode((1, 1), pygame.HIDDEN)
        tiles = capture(ORIGINAL_LEADERS)
        measurements = {}
        for name, leaders in (("original", ORIGINAL_LEADERS), ("alternate", ALTERNATE_LEADERS)):
            measurements[name] = {
                f"slot{slot + 1}-frame{frame:02}": compare(tiles[slot, frame], *originals)
                for (slot, frame), originals in sorted(capture(leaders, verify=True).items())
            }
    finally:
        pygame.quit()

    errors = [tile for results in measurements.values() for tile in results.values()]
    max_error = max(tile["maxChannelError"] for tile in errors)
    if max_error > 2:
        raise ValueError(f"Recomposition differs from the source by {max_error} channel levels")
    if any(tile["missingLayerMeanChannelError"] < 10 for tile in errors):
        raise ValueError("A missing startup layer did not materially change the source portrait")

    atlas_size = (SLOT_COUNT * TILE_WIDTH, len(TILE_FRAMES) * TILE_HEIGHT)
    with Image.new("RGBA", atlas_size) as atlas, BytesIO() as encoded:
        for slot in range(SLOT_COUNT):
            for row, frame in enumerate(TILE_FRAMES):
                extrude(tiles[slot, frame], atlas, slot, row)
        atlas.save(encoded, format="PNG", optimize=True)
        write_output(output, encoded.getvalue())
    if metrics is not None:
        write_output(metrics, (json.dumps(measurements, indent=2) + "\n").encode("utf-8"))
    print(f"Wrote {output} with maximum recomposition error {max_error}")


if __name__ == "__main__":
    main()
