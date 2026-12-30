"""Draws BloodyCocoon's own icons and writes them as a font: python make.py. Needs fonttools.

Shapes are on a 24 by 24 grid with y pointing down. A shape in a list is filled; one inside cut() is a hole.
"""
import math
import os

from fontTools.fontBuilder import FontBuilder
from fontTools.pens.ttGlyphPen import TTGlyphPen

UNIT = 40  # font units per grid step
K = 0.5522847498


def area(points):
    return sum(a[0] * b[1] - b[0] * a[1] for a, b in zip(points, points[1:] + points[:1])) / 2


def poly(*p):
    return [list(p)]


def arc(cx, cy, r, a0, a1, n=None):
    n = n or max(3, int(abs(a1 - a0) / 10))
    return [(cx + r * math.cos(math.radians(a0 + (a1 - a0) * i / n)), cy + r * math.sin(math.radians(a0 + (a1 - a0) * i / n))) for i in range(n + 1)]


def circle(cx, cy, r):
    return [arc(cx, cy, r, 0, 360, 40)[:-1]]


def box(x, y, w, h, r=0.0, corners=None):
    """A rounded box. corners gives top left, top right, bottom right, bottom left."""
    tl, tr, br, bl = corners or (r, r, r, r)
    p = arc(x + tl, y + tl, tl, 180, 270) + arc(x + w - tr, y + tr, tr, 270, 360)
    return [p + arc(x + w - br, y + h - br, br, 0, 90) + arc(x + bl, y + h - bl, bl, 90, 180)]


def line(x0, y0, x1, y1, w=2.0):
    a = math.degrees(math.atan2(y1 - y0, x1 - x0))
    return [arc(x0, y0, w / 2, a + 90, a + 270) + arc(x1, y1, w / 2, a - 90, a + 90)]


def path(points, w=2.0):
    return [s for a, b in zip(points, points[1:]) for s in line(*a, *b, w)]


def bow(cx, cy, r, a0, a1, w=2.0):
    """A thick arc with round ends."""
    out, inn = arc(cx, cy, r + w / 2, a0, a1), arc(cx, cy, r - w / 2, a1, a0)
    ends = [circle(cx + r * math.cos(math.radians(a)), cy + r * math.sin(math.radians(a)), w / 2)[0] for a in (a0, a1)]
    return [out + inn] + ends


def cut(*shapes):
    return [("cut", s) for shape in shapes for s in shape]


def ring(cx, cy, r, w=2.0):
    return circle(cx, cy, r + w / 2) + cut(circle(cx, cy, r - w / 2))


def turned(shape, deg, cx=12.0, cy=12.0):
    c, s = math.cos(math.radians(deg)), math.sin(math.radians(deg))
    turn = lambda q: [(cx + (x - cx) * c - (y - cy) * s, cy + (x - cx) * s + (y - cy) * c) for x, y in q]
    return [("cut", turn(q[1])) if q[0] == "cut" else turn(q) for q in shape]


def cross(cx, cy, r, w):
    a = w / 2
    return poly((cx - a, cy - r), (cx + a, cy - r), (cx + a, cy - a), (cx + r, cy - a), (cx + r, cy + a), (cx + a, cy + a),
                (cx + a, cy + r), (cx - a, cy + r), (cx - a, cy + a), (cx - r, cy + a), (cx - r, cy - a), (cx - a, cy - a))


def buttons(cx, cy, r, d):
    return [s for x, y in ((0, -d), (d, 0), (0, d), (-d, 0)) for s in circle(cx + x, cy + y, r)]


def gear():
    p = []
    for i in range(8):
        a = i * 45
        for da, r in ((-15, 7.2), (-10, 10), (10, 10), (15, 7.2)):
            p.append((12 + r * math.cos(math.radians(a + da)), 12 + r * math.sin(math.radians(a + da))))
    return [p] + cut(circle(12, 12, 3.2))


def heart(cx=12.0, cy=12.6, k=0.56):
    return [[(cx + k * 16 * math.sin(math.radians(t)) ** 3,
              cy - k * (13 * math.cos(math.radians(t)) - 5 * math.cos(math.radians(2 * t)) - 2 * math.cos(math.radians(3 * t)) - math.cos(math.radians(4 * t))))
             for t in range(0, 360, 6)]]


ICONS = {
    # Around the app
    "home": poly((12, 2.6), (22, 11.4), (20.4, 13), (12, 5.8), (3.6, 13), (2, 11.4)) + poly((5, 13.6), (12, 7.6), (19, 13.6), (19, 21), (5, 21)) + cut(box(9.8, 14.6, 4.4, 6.4, 0.6)),
    "all": [s for x in (3, 13) for y in (3, 13) for s in box(x, y, 8, 8, 2.6)],
    "heart": heart(),
    "clock": circle(12, 12, 10) + cut(circle(12, 12, 7.6)) + path([(12, 7.6), (12, 12.2), (15.2, 14)], 2),
    "search": ring(10.2, 10.2, 6.4, 2.6) + line(15.6, 15.6, 20.4, 20.4, 3.2),
    "menu": [s for y in (4, 10.4, 16.8) for s in box(3, y, 18, 3.6, 1.8)],
    "folder": box(2.4, 4, 9, 8, 2) + box(2.4, 7, 19.2, 13, 2.4),
    "play": poly((7, 3.6), (20.4, 12), (7, 20.4)),
    "info": circle(12, 12, 10) + cut(circle(12, 7.4, 1.5), box(10.7, 10.4, 2.6, 7.4, 1.2)),
    "pad": box(2, 6.4, 20, 11.6, 5.6) + cut(cross(7.6, 12.2, 2.8, 1.9), circle(15, 13.6, 1.3), circle(17.8, 10.8, 1.3)),
    "eye": [arc(12, 20, 13.2, 218, 322) + arc(12, 4, 13.2, 38, 142)] + cut(circle(12, 12, 3.6)) + circle(12, 12, 1.7),
    "plus": box(10.2, 3.4, 3.6, 17.2, 1.8) + box(3.4, 10.2, 17.2, 3.6, 1.8),
    "bin": box(4, 5, 16, 2.6, 1.3) + box(9, 2.8, 6, 3, 1.2) + box(5.6, 9, 12.8, 12.4, 2.4) + cut(box(9, 11.6, 1.8, 7, 0.9), box(13.2, 11.6, 1.8, 7, 0.9)),
    "sort": box(3, 4, 18, 3.6, 1.8) + box(6, 10.2, 12, 3.6, 1.8) + box(9, 16.4, 6, 3.6, 1.8),
    "layout": box(3, 3.6, 7.6, 16.8, 2.2) + box(12.8, 3.6, 8.2, 7.2, 2.2) + box(12.8, 13.2, 8.2, 7.2, 2.2),
    "paint": circle(12, 12, 10) + cut(circle(7.6, 10, 1.7), circle(12, 6.9, 1.7), circle(16.4, 10, 1.7), circle(15.2, 16.4, 2.9)),
    "down": box(10.4, 2.8, 3.2, 10, 1.6) + poly((5.8, 10.4), (18.2, 10.4), (12, 17)) + box(4, 18.4, 16, 3, 1.5),
    "again": bow(12, 12, 7.6, -40, 230, 2.8) + poly((13.6, 7.6), (21, 9.6), (20.6, 2.6)),
    "picture": box(2.4, 4, 19.2, 16, 3) + cut(circle(7.8, 9.2, 1.9), poly((4.6, 17.6), (9.4, 12.4), (12, 15), (15.6, 10.6), (19.6, 17.6))),
    "dice": box(3.4, 3.4, 17.2, 17.2, 4) + cut(*[circle(x, y, 1.6) for x, y in ((8, 8), (16, 8), (12, 12), (8, 16), (16, 16))]),
    "move": cross(12, 12, 7, 2.6) + poly((12, 1.4), (16, 6), (8, 6)) + poly((12, 22.6), (8, 18), (16, 18)) + poly((1.4, 12), (6, 8), (6, 16)) + poly((22.6, 12), (18, 16), (18, 8)),
    "resize": line(8, 16, 16, 8, 2.6) + poly((11.6, 3.4), (20.6, 3.4), (20.6, 12.4)) + poly((3.4, 11.6), (12.4, 20.6), (3.4, 20.6)),
    "check": path([(4.8, 12.8), (9.8, 17.6), (19.4, 7)], 3.4),
    "wifi": bow(12, 19, 13, 230, 310, 2.4) + bow(12, 19, 8.2, 230, 310, 2.4) + circle(12, 18.4, 2.2),
    "gear": gear(),
    "left": path([(15, 5), (8, 12), (15, 19)], 3),
    "right": path([(9, 5), (16, 12), (9, 19)], 3),
    "bolt": poly((13.6, 2), (4.8, 13.4), (11, 13.4), (9.8, 22), (19.2, 10), (12.8, 10)),
    "star": [[(12 + r * math.sin(math.radians(i * 36)), 12.6 - r * math.cos(math.radians(i * 36))) for i, r in enumerate([10.4, 4.7] * 5)]],
    "widget": box(3, 3, 18, 8, 2.4) + box(3, 13, 8, 8, 2.4) + circle(17, 17, 4),
    "sound": poly((2.6, 8.8), (6.8, 8.8), (12.6, 3.8), (12.6, 20.2), (6.8, 15.2), (2.6, 15.2)) + bow(12.4, 12, 4.4, -42, 42, 2.2) + bow(12.4, 12, 8.4, -44, 44, 2.2),
    # Kinds of console
    "twin": box(3.6, 2, 16.8, 9.4, 2) + cut(box(7.4, 4, 9.2, 5.4, 0.6)) + box(3.6, 12.6, 16.8, 9.4, 2) + cut(box(8.8, 14.6, 6.4, 5, 0.6), cross(6.2, 17.2, 1.5, 1), circle(17.8, 16.2, 0.8), circle(17.8, 18.6, 0.8)),
    "pocket": box(5, 1.8, 14, 20.4, 2.6) + cut(box(7.4, 4.2, 9.2, 7.6, 1), cross(9, 16.2, 2, 1.4), circle(15.6, 15, 1.1), circle(13.4, 17.4, 1.1)),
    "wide": box(1.4, 6, 21.2, 12, 4.4) + cut(box(7, 8, 10, 8, 0.8), cross(4.3, 12, 1.5, 1), circle(19.6, 10.8, 0.8), circle(19.6, 13.4, 0.8)),
    "grips": poly((6, 5.6), (18, 5.6), (20.6, 8), (22.8, 17), (21.4, 19.8), (18.6, 19.4), (15.4, 15.4), (8.6, 15.4), (5.4, 19.4), (2.6, 19.8), (1.2, 17), (3.4, 8)) + cut(cross(7.4, 10.2, 2.1, 1.4)) + cut(*[[b] for b in buttons(16.6, 10.2, 0.85, 1.75)]),
    "disc": circle(12, 12, 10) + cut(circle(12, 12, 3.6)) + circle(12, 12, 1.9) + cut([arc(12, 12, 8.4, 200, 250) + arc(12, 12, 5.6, 250, 200)]),
    "cartridge": box(3.6, 3, 16.8, 18, 2.2) + cut(box(6.8, 6, 10.4, 7.6, 1), box(7.4, 16.4, 1.6, 4.6), box(11.2, 16.4, 1.6, 4.6), box(15, 16.4, 1.6, 4.6)),
    "computer": box(2.4, 3.4, 19.2, 13, 2.2) + cut(box(4.8, 5.8, 14.4, 8.2, 0.6)) + box(10.4, 16, 3.2, 3) + box(6.4, 18.4, 11.2, 2.6, 1.3),
    "arcade": circle(12, 5.6, 3.6) + box(11, 8, 2, 7) + box(3, 14.4, 18, 6.6, 2.4) + cut(circle(17, 17.7, 1.3)),
    "engine": box(3, 4, 18, 16, 3) + cut(poly((6.4, 8.6), (7.8, 7.2), (12.2, 12), (7.8, 16.8), (6.4, 15.4), (9.4, 12)), box(12.8, 14.6, 5, 1.9, 0.9)),
    # Around the app again. New ones go last, since the characters are counted from the top.
    "arrange": poly((8, 2), (13, 8), (3, 8)) + box(6.4, 6.6, 3.2, 10.4, 1.4) + poly((16, 22), (11, 16), (21, 16)) + box(14.4, 7, 3.2, 10.4, 1.4),
    "sticker": [arc(7, 7, 4, 180, 270) + arc(17, 7, 4, 270, 360) + [(21, 13), (13, 21)] + arc(7, 17, 4, 90, 180)] + cut(circle(8.6, 9.4, 1.4), circle(14.6, 9.4, 1.4), bow(11.6, 11.4, 3.6, 25, 155, 1.7)[:1]),
    "smile": circle(12, 12, 10) + cut(circle(8.4, 9.6, 1.7), circle(15.6, 9.6, 1.7), bow(12, 11.6, 5, 20, 160, 2.2)[:1]),
    "music": circle(7, 18, 3.6) + circle(17.4, 16, 3.6) + box(8.2, 5, 2.4, 13) + box(18.6, 3, 2.4, 13) + poly((8.2, 5), (21, 2.4), (21, 7), (8.2, 9.6)),
    "more": path([(5, 9), (12, 16), (19, 9)], 3),
    "options": circle(12, 12, 10.4) + cut(circle(6.9, 12, 1.75), circle(12, 12, 1.75), circle(17.1, 12, 1.75)),
    "camera": box(2, 6.4, 20, 13.8, 3.2) + poly((8, 3.4), (16, 3.4), (17.6, 7), (6.4, 7)) + cut(circle(12, 13.2, 4.5), circle(18.8, 9.4, 0.95)) + circle(12, 13.2, 2.5),
    "shirt": poly((8.4, 3), (15.6, 3), (22.6, 7), (20.2, 12.2), (17.6, 11), (17.6, 21), (6.4, 21), (6.4, 11), (3.8, 12.2), (1.4, 7)) + cut([arc(12, 3, 2.7, 0, 180)]),
    "bluetooth": path([(6.4, 7.4), (17, 16.2), (12, 21), (12, 3), (17, 7.8), (6.4, 16.6)], 2.5),
    "moon": [arc(12, 12, 9.6, 20, 290) + arc(15.8, 8.4, 7.6, 262, 48)],
    "sun": circle(12, 12, 4.9) + [s for i in range(8) for s in line(12 + 7.9 * math.cos(i * math.pi / 4), 12 + 7.9 * math.sin(i * math.pi / 4), 12 + 9.7 * math.cos(i * math.pi / 4), 12 + 9.7 * math.sin(i * math.pi / 4), 2.4)],
    "before": poly((13, 5), (13, 19), (4, 12)) + poly((21.4, 5), (21.4, 19), (12.4, 12)),
    "after": poly((11, 5), (11, 19), (20, 12)) + poly((2.6, 5), (2.6, 19), (11.6, 12)),
    "pause": box(5, 4, 5, 16, 1.8) + box(14, 4, 5, 16, 1.8),
    "share": poly((12, 1.8), (18, 8), (6, 8)) + box(10.4, 6.6, 3.2, 9, 1.4) + box(3.4, 11, 3, 10.4, 1.4) + box(17.6, 11, 3, 10.4, 1.4) + box(3.4, 18.4, 17.2, 3, 1.4),
    "pen": poly((4, 15.6), (15.2, 4.4), (19.6, 8.8), (8.4, 20), (3, 21)) + poly((16.4, 3.2), (18, 2), (22, 6), (20.8, 7.6)),
    "telly": box(2, 7, 20, 13.6, 3.2) + cut(box(4.6, 9.4, 11, 8.8, 1.8), circle(18.7, 11.4, 1.1), circle(18.7, 15, 1.1)) + line(8, 2.8, 11.6, 7, 1.9) + line(16, 2.8, 12.4, 7, 1.9),
    "dials": [s for y, x in ((5.4, 15.6), (12, 8.2), (18.6, 13.4)) for s in box(3, y - 1.1, 18, 2.2, 1.1) + circle(x, y, 3)],
    # Looking things up, trophies, friends and cards
    "look": box(2.6, 2.8, 14.4, 17.6, 2.6) + cut(box(5.4, 6, 8.8, 1.9, 0.9), box(5.4, 9.6, 4.6, 1.9, 0.9), [[(min(x, 17), min(y, 20.4)) for x, y in arc(14.6, 14.6, 6.6, 0, 360, 40)[:-1]]]) + ring(14.6, 14.6, 3.8, 2.4) + line(17.8, 17.8, 21, 21, 3),
    "trophy": box(6.4, 2.8, 11.2, 11, 0, (1, 1, 5.6, 5.6)) + bow(6.4, 7.4, 3.2, 90, 270, 2) + bow(17.6, 7.4, 3.2, -90, 90, 2) + box(10.7, 13, 2.6, 5, 0) + box(6.6, 17.6, 10.8, 3.8, 1.6),
    "people": circle(8.4, 8, 3.9) + [arc(8.4, 20.6, 7, 180, 360)] + circle(17.2, 9.8, 3) + [[(17, 20.6), (16.3, 16.8), (14.8, 14.4)] + arc(16.4, 20.6, 6.2, -80, 0)],
    "card": box(2, 4.6, 20, 14.8, 3) + cut(circle(7.6, 10, 2.1), [arc(7.6, 16.2, 3.5, 180, 360)], box(13.2, 8.4, 6, 1.9, 0.9), box(13.2, 12, 6, 1.9, 0.9)),
    "globe": circle(12, 12, 10) + cut(box(2, 11.1, 20, 1.8, 0), [arc(20.2, 12, 11.4, 126, 234) + arc(17.5, 12, 9.7, 240, 120)], [arc(3.8, 12, 11.4, -54, 54) + arc(6.5, 12, 9.7, 60, -60)]),
    "book": box(2.2, 4.4, 9, 14.6, 0, (3.4, 1, 0.6, 2)) + box(12.8, 4.4, 9, 14.6, 0, (1, 3.4, 2, 0.6)) + cut(box(4.8, 8.2, 4, 1.6, 0.8), box(4.8, 11.6, 4, 1.6, 0.8), box(15.2, 8.2, 4, 1.6, 0.8), box(15.2, 11.6, 4, 1.6, 0.8)),
    "hand": box(5.6, 11, 12.4, 10.4, 0, (2, 2, 5.4, 5.4)) + box(5.6, 5.6, 2.8, 9, 1.4) + box(8.8, 3, 2.8, 11, 1.4) + box(12, 2.6, 2.8, 11, 1.4) + box(15.2, 4.4, 2.8, 10, 1.4) + line(4, 12.8, 7.4, 17, 2.8),
    "letters": poly((1.6, 19), (6.6, 5), (9.8, 5), (14.8, 19), (11.6, 19), (10.6, 16), (5.8, 16), (4.8, 19)) + cut(poly((6.7, 13.4), (8.2, 8.8), (9.7, 13.4))) + ring(18.2, 14.8, 2.9, 2.5) + box(20, 10.6, 2.6, 8.4, 1),
    "wide_view": box(1.4, 5.6, 21.2, 12.8, 2.6) + cut(circle(17.4, 9.4, 1.6), poly((3.6, 16.4), (8.8, 9.4), (12.4, 13.8), (14.4, 12), (18.6, 16.4))),
    "cover": box(4.2, 2.4, 15.6, 19.2, 2.4) + cut(box(6.6, 4.8, 10.8, 10.2, 1.2), box(6.6, 17, 7, 1.9, 0.9)) + turned(heart(12, 10.2, 0.24), 0),
    "flag": box(4.6, 2.6, 2.6, 19, 1.3) + [[(7.2, 4)] + [(7.2 + 12.8 * i / 12, 4 + 1.2 * math.sin(i / 12 * 6.28)) for i in range(13)] + [(20 - 12.8 * i / 12, 13.4 + 1.2 * math.sin((12 - i) / 12 * 6.28)) for i in range(13)]],
    "cloud": circle(8, 13.6, 5) + circle(13, 10, 6) + circle(17.6, 14.2, 4.4) + box(8, 13, 9.6, 5.6, 0),
    "door": box(5, 2.4, 14, 19.2, 0, (6.6, 6.6, 0.8, 0.8)) + cut(circle(15, 13, 1.4)),
    "key": ring(7.6, 12, 3.9, 2.8) + box(11.6, 10.7, 10.4, 2.7, 1) + box(16, 12, 2.4, 4.6, 0.8) + box(19.6, 12, 2.4, 3.8, 0.8),
}


def draw(shapes):
    pen = TTGlyphPen(None)
    for s in shapes:
        hole = s[0] == "cut"
        pts = s[1] if hole else s
        if hole and isinstance(pts[0], list):
            pts = pts[0]
        pts = [(round(x * UNIT), round((22 - y) * UNIT)) for x, y in pts]
        # Fills run clockwise and holes the other way, so a hole always cuts exactly one layer.
        if (area(pts) > 0) != hole:
            pts = pts[::-1]
        pen.moveTo(pts[0])
        for p in pts[1:]:
            pen.lineTo(p)
        pen.closePath()
    return pen.glyph()


def main():
    here = os.path.dirname(os.path.abspath(__file__))
    names = list(ICONS)
    fb = FontBuilder(24 * UNIT, isTTF=True)
    fb.setupGlyphOrder([".notdef"] + names)
    fb.setupCharacterMap({0xE000 + i: n for i, n in enumerate(names)})
    empty = TTGlyphPen(None).glyph()
    fb.setupGlyf({".notdef": empty, **{n: draw(ICONS[n]) for n in names}})
    glyf = fb.font["glyf"]
    fb.setupHorizontalMetrics({n: (24 * UNIT, getattr(glyf[n], "xMin", 0)) for n in [".notdef"] + names})
    fb.setupHorizontalHeader(ascent=22 * UNIT, descent=-2 * UNIT)
    fb.setupNameTable({"familyName": "BloodyCocoon Icons", "styleName": "Regular"})
    fb.setupOS2(sTypoAscender=22 * UNIT, sTypoDescender=-2 * UNIT, usWinAscent=22 * UNIT, usWinDescent=2 * UNIT)
    fb.setupPost()
    fb.font["head"].created = fb.font["head"].modified = 0
    fb.font.recalcTimestamp = False
    fb.save(os.path.join(here, "..", "assets", "icons.ttf"))
    with open(os.path.join(here, "..", "icons.blood"), "w", encoding="utf8", newline="\n") as out:
        out.write("/// The icon font's characters. icons/make.py writes this file.\nnamespace bloody.shell.icons\n\n")
        for i, n in enumerate(names):
            out.write('pub const %s: str = "%s"\n' % (n.upper(), chr(0xE000 + i)))


main()
