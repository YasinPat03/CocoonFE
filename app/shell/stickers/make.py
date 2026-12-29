"""Cuts the stickers out of the Trazo and Winkfold sets: python make.py TRAZO WINKFOLD CHROME

TRAZO and WINKFOLD are checkouts of github.com/AdityaKodez/trazo and github.com/AdityaKodez/winkfold, both under the MIT
licence (assets/stickers-MIT.txt). CHROME draws the SVGs. Needs Pillow. Writes assets/st_*.webp, assets/face_*.webp and
core/stickers.blood. Drawings of other people's characters are left out.
"""
import json
import os
import re
import subprocess
import sys
import tempfile

from PIL import Image, ImageChops, ImageFilter

TRAZO = """double-hearts heart-burst solid-star star-outline sparkle-four lightning-bolt sun-burst puffy-cloud flower-red flower-yellow
crown trophy party-popper rocket checkmark question-mark exclamation-mark crescent-moon speech-bubble paper-plane map-pin
game-coin game-coin-stack game-mint-gem game-xp-badge game-reward-chest game-coral-key chess-knight ludo-die
crt-monitor floppy-disk cassette vinyl-record headphones music-notes electric-guitar instant-camera
flame-cat popcorn-cat dumpling-cat juice-box-cat sleepy-fox snail butterfly winter-robin
baby-squid flapjack-octopus red-octopus red-crab sea-turtle seahorse dolphin pink-jellyfish striped-fish starfish
pizza burger french-fries ramen-bowl onigiri fried-egg strawberry glazed-donut soft-serve-cone iced-coffee hot-cocoa
mushroom potted-cactus monstera-leaf football table-tennis crayon-box school-backpack
snowman snowflake bobble-hat knitted-mitten ice-skate wooden-sled""".split()
WINKFOLD = {
    "pixels": "beret headphones ball-cap beanie shades cat-ears sprout crown goggles bucket-hat grump tilted-nap".split(),
    "bauhaus": "dizzy clover cuppa fizz frill pip torch prong slink plop flare glint nova streak".split(),
}
FACES = "hmph mlem meh gasp hehe swoon snooze doubt sob smooch dizzy yippee oops starstruck sly yikes sulk bonk nom wink".split()
TAIL = r"""
pub fn known(name: str) -> bool {
    for s in ALL { if s == name { return true } }
    false
}

/// "bauhaus_slink" is "Slink". The two packs with a name in front are the ones with eyes.
pub fn name(sticker: str) -> str {
    let s = sticker.clone()
    for pack in ["pixels_", "bauhaus_", "game_"] { if s.starts_with(pack) { s = std.text.show(s[pack.len()..]) } }
    if s.is_empty() { return "" }
    "${std.text.upper(std.text.show(s[..1]))}${std.text.show(s[1..]).replace("_", " ")}"
}

test "stickers have names people can read" {
    assert name("game_mint_gem") == "Mint gem" && name("bauhaus_slink") == "Slink" && name("") == ""
    assert known("crown") && !known("Crown")
}
"""
CELL, SIZE = 480, 192
ACROSS = 8


def shoot(chrome, bodies):
    """Draws SVGs in cells, twice as big as they end up, and cuts them apart."""
    html = "<style>body{margin:0;width:%dpx}div{float:left;width:%dpx;height:%dpx;padding:48px;box-sizing:border-box}svg{width:100%%;height:100%%;display:block}</style>" % (CELL * ACROSS, CELL, CELL)
    tall = -(-len(bodies) // ACROSS) * CELL
    with tempfile.TemporaryDirectory(ignore_cleanup_errors=True) if sys.version_info >= (3, 10) else tempfile.TemporaryDirectory() as dir_:
        page, out = os.path.join(dir_, "p.html"), os.path.join(dir_, "p.png")
        with open(page, "w", encoding="utf8") as f:
            f.write("<!doctype html><meta charset=utf8>" + html + "".join("<div>%s</div>" % b for b in bodies))
        subprocess.run([chrome, "--headless=new", "--user-data-dir=" + os.path.join(dir_, "u"), "--default-background-color=00000000", "--hide-scrollbars",
                        "--window-size=%d,%d" % (CELL * ACROSS, tall), "--screenshot=" + out, "file:///" + page.replace("\\", "/")], check=True, stderr=subprocess.DEVNULL)
        sheet = Image.open(out).convert("RGBA")
        sheet.load()
    return [sheet.crop((i % ACROSS * CELL, i // ACROSS * CELL, i % ACROSS * CELL + CELL, i // ACROSS * CELL + CELL)) for i in range(len(bodies))]


def grown(alpha, by):
    """The shape made wider by about `by` on every side, with round corners."""
    for _ in range(4):
        alpha = alpha.filter(ImageFilter.GaussianBlur(by / 4)).point(lambda a: min(255, a * 9))
    return alpha


def die_cut(art):
    """White paper around the drawing, and a soft shadow under it."""
    alpha = art.getchannel("A").point(lambda a: 255 if a > 90 else 0)
    paper = grown(alpha, 17)
    under = paper.filter(ImageFilter.GaussianBlur(9)).point(lambda a: a * 9 // 25)
    out = Image.new("RGBA", art.size, (20, 20, 40, 0))
    out.putalpha(ImageChops.offset(under, 0, 9))
    white = Image.new("RGBA", art.size, (255, 255, 255, 0))
    white.putalpha(paper)
    return Image.alpha_composite(Image.alpha_composite(out, white), art)


def main(trazo, winkfold, chrome):
    here = os.path.dirname(os.path.abspath(__file__))
    assets = os.path.join(here, "..", "assets")
    drawings = json.load(open(os.path.join(trazo, "packages", "trazo", "catalog.json"), encoding="utf8"))
    drawings = {d["id"]: d for d in (drawings if isinstance(drawings, list) else drawings["stickers"])}
    names, bodies = [], []
    for name in TRAZO:
        d = drawings[name]
        names.append(name)
        bodies.append('<svg viewBox="%s">%s</svg>' % (d["viewBox"], "".join('<path d="%s" fill="%s"/>' % (x["d"], x["fill"]) for x in d["layers"])))

    def still(pack, name):
        with open(os.path.join(winkfold, "packages", "avatars", "assets", pack, "still", name + ".svg"), encoding="utf8") as f:
            return f.read()

    for pack, some in WINKFOLD.items():
        for name in some:
            names.append(pack + "-" + name)
            # IDs repeat from file to file.
            bodies.append(re.sub(r'(id="|url\(#|href="#)', r"\g<1>%s-%s-" % (pack, name), still(pack, name)))
    for name, art in zip(names, shoot(chrome, bodies)):
        die_cut(art).resize((SIZE, SIZE), Image.LANCZOS).save(os.path.join(assets, "st_%s.webp" % name.replace("-", "_")), quality=86, method=6)
    # Only the faces: the app draws the body in the accent colour.
    faces = [re.sub(r"<circle[^>]*/>", "", still("blots", name), count=1) for name in FACES]
    for name, art in zip(FACES, shoot(chrome, faces)):
        art.crop((48, 48, CELL - 48, CELL - 48)).resize((SIZE, SIZE), Image.LANCZOS).save(os.path.join(assets, "face_%s.webp" % name), quality=90, method=6)
    with open(os.path.join(here, "..", "..", "core", "stickers.blood"), "w", encoding="utf8", newline="\n") as f:
        f.write("/// The stickers in assets, in the order of the sticker book. stickers/make.py writes this file.\nnamespace bloody.stickers\n\n")
        f.write("pub const ALL: [str; %d] = [\n" % len(names))
        for i in range(0, len(names), 8):
            f.write("    %s,\n" % ", ".join('"%s"' % n.replace("-", "_") for n in names[i:i + 8]))
        f.write("]\n" + TAIL)


main(*sys.argv[1:4])
