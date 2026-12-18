#!/usr/bin/env python3
"""Converte biblioteca SVG de traço (Lucide/Iconoir/Tabler) em fonte TTF.

Cada traço vira contorno preenchido: o caminho é amostrado em polilinha,
expandido pela metade da largura do traço (pontas e junções redondas) e
unido com shapely. Um glifo por ícone na área privada Unicode.
"""
import argparse, math, os, sys
import xml.etree.ElementTree as ET
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from build_icon_font import draw_path, shape_path, TOKEN
from fontTools.fontBuilder import FontBuilder
from fontTools.pens.ttGlyphPen import TTGlyphPen
from shapely.geometry import LineString, Polygon, MultiPolygon
from shapely.ops import unary_union


class RecordingPen:
    """Registra subcaminhos como listas de pontos (curvas amostradas)."""
    def __init__(self):
        self.subpaths = []
        self.current = None
        self.start = None

    def moveTo(self, pt):
        self.current = [pt]
        self.start = pt
        self.subpaths.append(self.current)

    def lineTo(self, pt):
        if self.current is None:
            self.moveTo(pt)
        else:
            self.current.append(pt)

    def curveTo(self, c1, c2, pt):
        if self.current is None:
            self.moveTo(c1)
        p0 = self.current[-1]
        steps = 16
        for i in range(1, steps + 1):
            t = i / steps
            mt = 1 - t
            x = mt**3*p0[0] + 3*mt*mt*t*c1[0] + 3*mt*t*t*c2[0] + t**3*pt[0]
            y = mt**3*p0[1] + 3*mt*mt*t*c1[1] + 3*mt*t*t*c2[1] + t**3*pt[1]
            self.current.append((x, y))

    def qCurveTo(self, c, pt):
        if self.current is None:
            self.moveTo(c)
        p0 = self.current[-1]
        steps = 12
        for i in range(1, steps + 1):
            t = i / steps
            mt = 1 - t
            x = mt*mt*p0[0] + 2*mt*t*c[0] + t*t*pt[0]
            y = mt*mt*p0[1] + 2*mt*t*c[1] + t*t*pt[1]
            self.current.append((x, y))

    def closePath(self):
        if self.current is not None and self.start is not None:
            if self.current[-1] != self.start:
                self.current.append(self.start)
        self.current = None

    def endPath(self):
        self.current = None


def element_path(el):
    tag = el.tag.split('}')[-1]
    a = el.attrib
    if tag == 'path':
        return a.get('d')
    if tag == 'line':
        return f"M{a.get('x1',0)} {a.get('y1',0)}L{a.get('x2',0)} {a.get('y2',0)}"
    if tag in ('circle', 'ellipse', 'rect', 'polygon', 'polyline'):
        return shape_path(el)
    return None


def glyph_for_stroke_svg(path, upm=1024):
    tree = ET.parse(path)
    root = tree.getroot()
    vb = [float(v) for v in root.attrib.get('viewBox', '0 0 24 24').replace(',', ' ').split()]
    minx, miny, w, h = vb
    scale = upm / max(w, h)
    default_width = float(root.attrib.get('stroke-width', 2))
    shapes = []
    for el in root.iter():
        d = element_path(el)
        if not d or el.attrib.get('stroke') == 'none':
            continue
        width = float(el.attrib.get('stroke-width', default_width))
        pen = RecordingPen()
        # draw_path trabalha em coordenadas da fonte (y invertido), escala aplicada.
        draw_path(pen, d, scale, upm)
        radius = width * scale / 2
        for pts in pen.subpaths:
            clean = []
            for pt in pts:
                if not clean or math.dist(clean[-1], pt) > 0.5:
                    clean.append(pt)
            if len(clean) == 1:
                shapes.append(LineString([clean[0], clean[0]]).buffer(radius, cap_style=1, join_style=1))
            elif len(clean) >= 2:
                shapes.append(LineString(clean).buffer(radius, cap_style=1, join_style=1))
    if not shapes:
        raise ValueError('sem traços')
    merged = unary_union(shapes).simplify(1.5, preserve_topology=True)
    if isinstance(merged, Polygon):
        merged = MultiPolygon([merged])
    tt_pen = TTGlyphPen(None)
    for poly in merged.geoms:
        if poly.is_empty or poly.area < 1:
            continue
        for ring in [poly.exterior] + list(poly.interiors):
            coords = list(ring.coords)
            if len(coords) < 3:
                continue
            tt_pen.moveTo(coords[0])
            for pt in coords[1:-1]:
                tt_pen.lineTo(pt)
            tt_pen.closePath()
    return tt_pen.glyph()


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--icons-dir', required=True)
    ap.add_argument('--family', required=True)
    ap.add_argument('--out', required=True)
    ap.add_argument('--map-out', required=True)
    ap.add_argument('--start', type=lambda s: int(s, 0), default=0xE000)
    args = ap.parse_args()
    files = sorted(f for f in os.listdir(args.icons_dir) if f.endswith('.svg'))
    if not files:
        sys.exit('nenhum svg')
    glyphs = {'.notdef': TTGlyphPen(None).glyph()}
    order = ['.notdef']; cmap = {}; rows = []
    for idx, name in enumerate(files):
        gname = f"icon{idx}"
        try:
            glyphs[gname] = glyph_for_stroke_svg(os.path.join(args.icons_dir, name))
        except Exception as e:
            print(f"falhou {name}: {e}", file=sys.stderr); continue
        code = args.start + len(rows)
        order.append(gname); cmap[code] = gname
        rows.append((code, name[:-4]))
    fb = FontBuilder(1024, isTTF=True)
    fb.setupGlyphOrder(order)
    fb.setupCharacterMap(cmap)
    fb.setupGlyf(glyphs)
    fb.setupHorizontalMetrics({g: (1024, 0) for g in order})
    fb.setupHorizontalHeader(ascent=1024, descent=0)
    fb.setupNameTable({'familyName': args.family, 'styleName': 'Regular',
                       'uniqueFontIdentifier': args.family, 'fullName': args.family,
                       'psName': args.family.replace(' ', '')})
    fb.setupOS2(sTypoAscender=1024, sTypoDescender=0, usWinAscent=1024, usWinDescent=0)
    fb.setupPost()
    fb.save(args.out)
    with open(args.map_out, 'w', encoding='utf-8') as fh:
        fh.write("codigo\tnome\n")
        for code, name in rows:
            fh.write(f"U+{code:04X}\t{name}\n")
    print(f"{len(rows)} glifos -> {args.out} ({os.path.getsize(args.out)} bytes)")


if __name__ == '__main__':
    main()
