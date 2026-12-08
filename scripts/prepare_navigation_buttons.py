"""Compose the four Flash scrn/switch states in interfaceMC registration."""
import gzip
import io
from pathlib import Path

from PIL import Image
import resvg_py

ART = Path(__file__).resolve().parents[1] / "app/src/main/assets/original"


def shape(shape_id):
    svg = gzip.decompress((ART / f"runtime/shapes/{shape_id}.svgz").read_bytes())
    return Image.open(io.BytesIO(resvg_py.svg_to_bytes(svg_string=svg.decode()))).convert("RGBA")


def render():
    sheet = Image.new("RGBA", (187, 4 * 38))
    for index, (plate, switch) in enumerate(((4580, 3097), (4582, 3099),
                                             (4584, 3101), (4580, 3097))):
        # In root coordinates switch1 starts at (141,136), scrn1 at (9,137).
        frame = Image.new("RGBA", (187, 38))
        frame.alpha_composite(shape(switch), (132, 0))
        frame.alpha_composite(shape(plate), (0, 1))
        if index == 3:
            # scrn frame 4 places clip 4585 over the neutral plate at alpha 102/256.
            glow = shape(4582)
            glow.putalpha(glow.getchannel("A").point(lambda a: round(a * 102 / 256)))
            frame.alpha_composite(glow, (0, 1))
        sheet.paste(frame, (0, index * 38))
    return sheet


if __name__ == "__main__":
    render().save(ART / "ui/navigation-buttons.png")
