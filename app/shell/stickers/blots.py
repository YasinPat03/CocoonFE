"""Turns the animated Blots of Winkfold into numbers for the buddy: python blots.py WINKFOLD

WINKFOLD is a checkout of github.com/AdityaKodez/winkfold, under the MIT licence (assets/stickers-MIT.txt). Writes
core/blots.blood: the shapes of every face cut into triangles, and the keyframes that move its parts. The app draws the body.
"""
import glob
import math
import os
import re
import sys
import xml.etree.ElementTree as ET

SVG = "{http://www.w3.org/2000/svg}"
EASE = (.37, 0, .22, 1)
FINE = 0.17


def bezier(p, t):
    p = list(p)
    while len(p) > 1:
        p = [(a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t) for a, b in zip(p, p[1:])]
    return p[0]


def flat(p):
    """Points along a curve, close enough that nobody sees the corners. Without its start."""
    n = 1
    while n < 24:
        if all(off(bezier(p, i / n), bezier(p, (i + 1) / n), bezier(p, (i + k) / n)) < FINE for i in range(n) for k in (.25, .5, .75)):
            break
        n += 1
    return [bezier(p, (i + 1) / n) for i in range(n)]


def off(a, b, p):
    dx, dy = b[0] - a[0], b[1] - a[1]
    long = math.hypot(dx, dy)
    return math.hypot(p[0] - a[0], p[1] - a[1]) if long < 1e-9 else abs(dx * (p[1] - a[1]) - dy * (p[0] - a[0])) / long


def outlines(d):
    """The lines of a path, each a list of points."""
    todo = re.findall(r"[A-Za-z]|-?(?:\d+\.\d*|\.\d+|\d+)", d)
    out, at, cmd, ctrl, i = [], (0, 0), "", None, 0

    def take(n):
        nonlocal i
        got = [float(x) for x in todo[i:i + n * 2]]
        assert len(got) == n * 2, d
        i += n * 2
        return list(zip(got[::2], got[1::2]))

    while i < len(todo):
        if todo[i].isalpha():
            cmd = todo[i]
            i += 1
            if cmd == "Z":
                at = out[-1][0]
                out[-1].append(at)
                continue
        if cmd == "M":
            at = take(1)[0]
            out.append([at])
            cmd = "L"
            continue
        if cmd == "L":
            p = take(1)
        elif cmd == "C":
            p = take(3)
        elif cmd == "Q":
            p = take(2)
            ctrl = p[0]
        elif cmd == "T":
            ctrl = (2 * at[0] - ctrl[0], 2 * at[1] - ctrl[1])
            p = [ctrl] + take(1)
        else:
            raise ValueError(cmd)
        out[-1] += flat([at] + p) if len(p) > 1 else p
        at = p[-1]
    return out


def oval(x):
    cx, cy, rx, ry = (float(x.get(k)) for k in ("cx", "cy", "rx", "ry"))
    assert x.get("transform") is None and x.get("fill") is None
    return [(cx + rx * math.cos(i * math.pi / 12), cy + ry * math.sin(i * math.pi / 12)) for i in range(24)]


def area(p):
    return sum(a[0] * b[1] - b[0] * a[1] for a, b in zip(p, p[1:] + p[:1])) / 2


def tidy(p):
    """A closed line without points on top of each other or in a straight run."""
    p = [a for a, b in zip(p, p[1:] + p[:1]) if math.hypot(a[0] - b[0], a[1] - b[1]) > 0.02]
    return [b for a, b, c in zip(p[-1:] + p, p, p[1:] + p[:1]) if off(a, c, b) > 0.004]


def inside(p, x):
    odd = False
    for a, b in zip(p, p[1:] + p[:1]):
        if (a[1] > x[1]) != (b[1] > x[1]) and x[0] < (b[0] - a[0]) * (x[1] - a[1]) / (b[1] - a[1]) + a[0]:
            odd = not odd
    return odd


def cross(a, b, c):
    return (b[0] - a[0]) * (c[1] - a[1]) - (b[1] - a[1]) * (c[0] - a[0])


def bridge(outer, hole):
    """The hole joined to the line around it by the shortest cut that crosses neither."""
    def clear(a, b):
        for line in (outer, hole):
            for c, d in zip(line, line[1:] + line[:1]):
                if a in (c, d) or b in (c, d):
                    continue
                if cross(a, b, c) * cross(a, b, d) < 0 and cross(c, d, a) * cross(c, d, b) < 0:
                    return False
        return True
    _, i, j = min((math.hypot(a[0] - b[0], a[1] - b[1]), i, j) for i, a in enumerate(outer) for j, b in enumerate(hole) if clear(a, b))
    return outer[:i + 1] + hole[j:] + hole[:j + 1] + outer[i:]


def ears(p):
    """Triangles that fill a closed line going round with a positive area."""
    left, out = list(range(len(p))), []
    while len(left) > 3:
        best = None
        for k in range(len(left)):
            i, j, m = left[k - 1], left[k], left[(k + 1) % len(left)]
            a, b, c = p[i], p[j], p[m]
            if cross(a, b, c) <= 1e-9:
                continue
            if any(cross(a, b, x) >= 0 and cross(b, c, x) >= 0 and cross(c, a, x) >= 0 for x in (p[n] for n in left) if x not in (a, b, c)):
                continue
            # The ear with the shortest cut leaves the fewest slivers.
            cost = math.hypot(a[0] - c[0], a[1] - c[1])
            if best is None or cost < best[0]:
                best = (cost, k, (i, j, m))
        if best is None:
            # Only points in a row are left.
            k = min(range(len(left)), key=lambda k: abs(cross(p[left[k - 1]], p[left[k]], p[left[(k + 1) % len(left)]])))
            left.pop(k)
            continue
        out.append(best[2])
        left.pop(best[1])
    return out + [tuple(left)]


def filled(lines):
    """(points, triangles) of closed lines under the even-odd rule."""
    lines = [tidy(x) for x in lines]
    rings = []
    for i, x in enumerate(lines):
        deep = sum(inside(y, x[0]) for j, y in enumerate(lines) if j != i)
        rings.append((deep, x if (area(x) > 0) == (deep % 2 == 0) else x[::-1]))
    points, tris, total = [], [], 0
    for deep, x in rings:
        total += area(x)
        if deep % 2:
            continue
        for d2, y in rings:
            if d2 == deep + 1 and inside(x, y[0]):
                x = bridge(x, y)
        n = len(points)
        points += x
        tris += [tuple(n + k for k in t) for t in ears(x)]
    got = sum(abs(cross(*(points[k] for k in t))) / 2 for t in tris)
    assert abs(got - total) < 0.02 * abs(total) + 0.05, (got, total)
    return points, tris, [r for _, r in rings]


def pose(css):
    """(x, y, degrees, across, down) of a CSS transform."""
    m, turn = [1, 0, 0, 1, 0, 0], 0
    for name, args in re.findall(r"([a-zA-Z]+)\(([^)]*)\)", css):
        a = [float(re.sub("px|deg", "", x)) for x in args.split(",")]
        if name.startswith("translate"):
            x, y = (a[0], a[1] if len(a) > 1 else 0) if name == "translate" else (a[0], 0) if name[-1] == "X" else (0, a[0])
            m[4] += m[0] * x + m[2] * y
            m[5] += m[1] * x + m[3] * y
            continue
        if name == "rotate":
            turn += a[0]
            s, c = math.sin(math.radians(a[0])), math.cos(math.radians(a[0]))
            n = (c, s, -s, c)
        else:
            x, y = (a[0], a[-1]) if name == "scale" else (a[0], 1) if name[-1] == "X" else (1, a[0])
            n = (x, 0, 0, y)
        m[:4] = [m[0] * n[0] + m[2] * n[1], m[1] * n[0] + m[3] * n[1], m[0] * n[2] + m[2] * n[3], m[1] * n[2] + m[3] * n[3]]
    across = math.hypot(m[0], m[1])
    lean = math.degrees(math.atan2(m[1], m[0])) if across > 1e-6 else 0
    # Whole turns are lost in a matrix.
    return (m[4], m[5], lean + 360 * round((turn - lean) / 360), across, (m[0] * m[3] - m[1] * m[2]) / across if across > 1e-6 else m[3])


def eased():
    out = []
    for i in range(33):
        lo, hi = 0, 1
        for _ in range(40):
            t = (lo + hi) / 2
            if bezier([(0, 0), EASE[:2], EASE[2:], (1, 1)], t)[0] < i / 32:
                lo = t
            else:
                hi = t
        out.append(bezier([(0, 0), EASE[:2], EASE[2:], (1, 1)], lo)[1])
    return out


class Out:
    moods, parts, keys, shapes, lines, points, tris = [], [], [], [], [], [], []


def read(path):
    root = ET.parse(path).getroot()
    css = root.find(SVG + "style").text
    name = os.path.basename(path)[:-4]
    long = {float(x) for x in re.findall(r"([\d.]+)s cubic-bezier\(\.37,0,\.22,1\)", css)}
    assert len(long) == 1 and css.count("animation:") == css.count("cubic-bezier(.37,0,.22,1)"), name
    frames = {}
    for part, body in re.findall(r"@keyframes blots-%s-([\w-]+) \{(.*?)\n      \}" % name, css, re.S):
        keys = [(float(at) / 100, pose(how)) for ats, how in re.findall(r"([\d.%,]+) \{ transform:([^}]*) \}", body) for at in ats.replace("%", "").split(",")]
        keys.sort(key=lambda k: k[0])
        assert keys[0][0] == 0 and keys[-1][0] == 1, (name, part)
        frames[part] = keys
    first_part, first_shape = len(Out.parts), len(Out.shapes)
    used = set()

    def walk(node, parent):
        """Adds a part and all in it. Returns the points in it, for its middle."""
        keys = frames.get(node.get("data-part"), [])
        used.add(node.get("data-part"))
        me = len(Out.parts)
        Out.parts.append(None)
        reach = []
        for x in node:
            if x.tag == SVG + "g":
                more = walk(x, me - first_part)
                if x.get("transform") != "scale(0)":
                    reach += more
            else:
                lines = [oval(x)] if x.tag == SVG + "ellipse" else outlines(x.get("d"))
                n = len(Out.points)
                if x.get("fill") == "none":
                    tris, wide = [], float(x.get("stroke-width"))
                    points, rings, closed = [p for l in lines for p in l], lines, False
                else:
                    (points, tris, rings), wide, closed = filled(lines), 0, True
                Out.shapes.append((me - first_part, wide, len(Out.lines), len(rings), len(Out.tris), len(tris)))
                Out.tris += [tuple(n + k for k in t) for t in tris]
                Out.points += points
                for r in rings:
                    Out.lines.append((len(Out.points), len(r), closed))
                    Out.points += r
                reach += points
        xs, ys = [p[0] for p in reach], [p[1] for p in reach]
        Out.parts[me] = (parent, (min(xs) + max(xs)) / 2, (min(ys) + max(ys)) / 2, len(Out.keys), len(keys))
        Out.keys.extend(keys)
        return reach

    face = [x for x in root if x.tag == SVG + "g"]
    assert len(face) == 1
    walk(face[0], 0)
    assert set(frames) <= used, (name, set(frames) - used)
    # More than a canvas draws.
    assert sum(s[5] for s in Out.shapes[first_shape:]) <= 128, name
    # The part that carries the whole face, if there is one.
    kids = list(face[0])
    whole = 1 if len(kids) == 1 and kids[0].tag == SVG + "g" and kids[0].get("data-part") in frames else 0
    Out.moods.append((name, round(long.pop() * 1000), first_part, len(Out.parts) - first_part, whole, first_shape, len(Out.shapes) - first_shape))


def num(x):
    s = ("%.3f" % x).rstrip("0")
    return "0.0" if s in ("-0.", "0.") else s + "0" if s.endswith(".") else s


def table(f, says, name, kind, rows):
    f.write("%s\npriv const %s: [%s; %d] = [\n" % (says, name, kind, len(rows)))
    for i in range(0, len(rows), 12):
        f.write("    %s\n" % " ".join(r + "," for r in rows[i:i + 12]))
    f.write("]\n")


HEAD = '''/// The faces of the buddy: Winkfold's Blots, with the way their parts move. stickers/blots.py writes this file.
namespace bloody.blots

/// A face, its time in milliseconds, and where its parts and shapes are. Part `whole` carries all of it, unless that is 0.
pub struct Blot { pub name: str, pub long: u64, pub parts: u64, pub many: u64, pub whole: u64, pub shapes: u64, pub drawn: u64 }
/// Moves around its middle, inside the part `parent`, by `many` keyframes.
pub struct Part { pub parent: u64, pub x: f32, pub y: f32, pub keys: u64, pub many: u64 }
/// Lines `wide`, or filled by triangles if that is 0.
pub struct Shape { pub part: u64, pub wide: f32, pub lines: u64, pub drawn: u64, pub tris: u64, pub filled: u64 }

'''


def main(winkfold):
    for path in sorted(glob.glob(os.path.join(winkfold, "packages", "avatars", "assets", "blots", "animated", "*.svg"))):
        read(path)
    here = os.path.dirname(os.path.abspath(__file__))
    with open(os.path.join(here, "..", "..", "core", "blots.blood"), "w", encoding="utf8", newline="\n") as f:
        f.write(HEAD)
        f.write("pub const ALL: [Blot; %d] = [\n" % len(Out.moods))
        for m in Out.moods:
            f.write('    Blot { name: "%s", long: %d, parts: %d, many: %d, whole: %d, shapes: %d, drawn: %d },\n' % m)
        f.write("]\npub const PARTS: [Part; %d] = [\n" % len(Out.parts))
        for p in Out.parts:
            f.write("    Part { parent: %d, x: %s, y: %s, keys: %d, many: %d },\n" % (p[0], num(p[1]), num(p[2]), p[3], p[4]))
        f.write("]\npub const SHAPES: [Shape; %d] = [\n" % len(Out.shapes))
        for s in Out.shapes:
            f.write("    Shape { part: %d, wide: %s, lines: %d, drawn: %d, tris: %d, filled: %d },\n" % (s[0], num(s[1]), *s[2:]))
        f.write("]\n/// When, then along, down, degrees, and how much wider and taller.\npub const KEYS: [(f32, f32, f32, f32, f32, f32); %d] = [\n" % len(Out.keys))
        for at, k in Out.keys:
            f.write("    (%s),\n" % ", ".join(num(x) for x in (at,) + k))
        f.write("]\n/// Where a line starts, its length in points, and 1 if it is closed.\npub const LINES: [(u64, u64, u64); %d] = [\n" % len(Out.lines))
        for l in Out.lines:
            f.write("    (%d, %d, %d),\n" % l)
        f.write("]\n")
        for says, name, rows in (("/// Points on a square of 100.", "POINTS", ["(%s, %s)" % (num(x), num(y)) for x, y in Out.points]),):
            f.write("%s\npub const %s: [(f32, f32); %d] = [\n" % (says, name, len(rows)))
            for i in range(0, len(rows), 8):
                f.write("    %s,\n" % ", ".join(rows[i:i + 8]))
            f.write("]\n")
        f.write("pub const TRIS: [(u64, u64, u64); %d] = [\n" % len(Out.tris))
        for i in range(0, len(Out.tris), 8):
            f.write("    %s,\n" % ", ".join("(%d, %d, %d)" % t for t in Out.tris[i:i + 8]))
        f.write("]\n/// cubic-bezier(.37, 0, .22, 1), which every keyframe leaves by.\npub const EASE: [f32; 33] = [%s]\n" % ", ".join(num(x) for x in eased()))
    for m in Out.moods:
        shapes = Out.shapes[m[5]:m[5] + m[6]]
        print("%-11s %d ms, %d parts, whole %d, %d shapes, %d triangles, %d strokes" % (m[0], m[1], m[3], m[4], m[6], sum(s[5] for s in shapes), sum(Out.lines[k][1] for s in shapes for k in range(s[2], s[2] + s[3]))))


main(sys.argv[1])
