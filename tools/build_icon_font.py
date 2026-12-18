#!/usr/bin/env python3
"""Converte uma biblioteca de ícones SVG (preenchimento) numa fonte TTF,
um glifo por ícone na área privada Unicode (U+E000 em diante)."""
import argparse, math, os, re, sys
import xml.etree.ElementTree as ET
from fontTools.fontBuilder import FontBuilder
from fontTools.pens.ttGlyphPen import TTGlyphPen
from fontTools.pens.cu2quPen import Cu2QuPen

TOKEN = re.compile(r"[MmLlHhVvCcSsQqTtAaZz]|[-+]?(?:\d*\.\d+|\d+\.?)(?:[eE][-+]?\d+)?")

def arc_to_cubics(x1,y1,rx,ry,phi,large,sweep,x2,y2):
    if rx==0 or ry==0 or (x1==x2 and y1==y2):
        return [(x2,y2,x2,y2,x2,y2)]
    phi=math.radians(phi%360); cos_p,sin_p=math.cos(phi),math.sin(phi)
    dx,dy=(x1-x2)/2,(y1-y2)/2
    x1p=cos_p*dx+sin_p*dy; y1p=-sin_p*dx+cos_p*dy
    rx,ry=abs(rx),abs(ry)
    lam=(x1p/rx)**2+(y1p/ry)**2
    if lam>1:
        s=math.sqrt(lam); rx*=s; ry*=s
    num=rx*rx*ry*ry-rx*rx*y1p*y1p-ry*ry*x1p*x1p
    den=rx*rx*y1p*y1p+ry*ry*x1p*x1p
    co=math.sqrt(max(0,num/den)) if den else 0
    if large==sweep: co=-co
    cxp=co*rx*y1p/ry; cyp=-co*ry*x1p/rx
    cx=cos_p*cxp-sin_p*cyp+(x1+x2)/2
    cy=sin_p*cxp+cos_p*cyp+(y1+y2)/2
    def angle(ux,uy,vx,vy):
        d=math.hypot(ux,uy)*math.hypot(vx,vy)
        a=math.acos(max(-1,min(1,(ux*vx+uy*vy)/d))) if d else 0
        return -a if ux*vy-uy*vx<0 else a
    theta=angle(1,0,(x1p-cxp)/rx,(y1p-cyp)/ry)
    delta=angle((x1p-cxp)/rx,(y1p-cyp)/ry,(-x1p-cxp)/rx,(-y1p-cyp)/ry)
    if not sweep and delta>0: delta-=2*math.pi
    if sweep and delta<0: delta+=2*math.pi
    segs=max(1,int(math.ceil(abs(delta)/(math.pi/2))))
    out=[]
    for i in range(segs):
        t1=theta+i*delta/segs; t2=theta+(i+1)*delta/segs
        k=4/3*math.tan((t2-t1)/4)
        def pt(t):
            return (cx+rx*math.cos(t)*cos_p-ry*math.sin(t)*sin_p,
                    cy+rx*math.cos(t)*sin_p+ry*math.sin(t)*cos_p)
        def deriv(t):
            return (-rx*math.sin(t)*cos_p-ry*math.cos(t)*sin_p,
                    -rx*math.sin(t)*sin_p+ry*math.cos(t)*cos_p)
        p1,p2=pt(t1),pt(t2); d1,d2=deriv(t1),deriv(t2)
        out.append((p1[0]+k*d1[0],p1[1]+k*d1[1],p2[0]-k*d2[0],p2[1]-k*d2[1],p2[0],p2[1]))
    return out

def draw_path(pen,d,scale,flip_y):
    toks=TOKEN.findall(d); i=0; cmd=None
    x=y=sx=sy=0.0; prev_c=None; prev_q=None; open_contour=False
    def T(px,py): return (px*scale, flip_y-py*scale)
    def num():
        nonlocal i; v=float(toks[i]); i+=1; return v
    def flag():
        # Flags de arco são 1 dígito e podem vir grudadas: "0 0124" = 0,1,24.
        nonlocal i
        t=toks[i]; i+=1
        if len(t)>1 and t[0] in "01" and (t[1].isdigit() or t[1]=="."):
            toks.insert(i,t[1:]); return int(t[0])
        return int(float(t))
    while i<len(toks):
        if re.match(r"[A-Za-z]",toks[i]):
            cmd=toks[i]; i+=1
            if cmd in "Zz":
                if open_contour: pen.closePath(); open_contour=False
                x,y=sx,sy; prev_c=prev_q=None; continue
        if cmd is None: break
        rel=cmd.islower(); c=cmd.upper()
        if c=="M":
            nx,ny=num(),num()
            if rel: nx+=x; ny+=y
            if open_contour: pen.closePath()
            x,y=sx,sy=nx,ny; pen.moveTo(T(x,y)); open_contour=True; cmd="l" if rel else "L"; prev_c=prev_q=None
        elif c=="L":
            nx,ny=num(),num()
            if rel: nx+=x; ny+=y
            x,y=nx,ny; pen.lineTo(T(x,y)); prev_c=prev_q=None
        elif c=="H":
            nx=num()+(x if rel else 0); x=nx; pen.lineTo(T(x,y)); prev_c=prev_q=None
        elif c=="V":
            ny=num()+(y if rel else 0); y=ny; pen.lineTo(T(x,y)); prev_c=prev_q=None
        elif c=="C":
            pts=[num() for _ in range(6)]
            if rel: pts=[pts[j]+(x if j%2==0 else y) for j in range(6)]
            pen.curveTo(T(pts[0],pts[1]),T(pts[2],pts[3]),T(pts[4],pts[5]))
            prev_c=(pts[2],pts[3]); prev_q=None; x,y=pts[4],pts[5]
        elif c=="S":
            pts=[num() for _ in range(4)]
            if rel: pts=[pts[j]+(x if j%2==0 else y) for j in range(4)]
            c1=(2*x-prev_c[0],2*y-prev_c[1]) if prev_c else (x,y)
            pen.curveTo(T(*c1),T(pts[0],pts[1]),T(pts[2],pts[3]))
            prev_c=(pts[0],pts[1]); prev_q=None; x,y=pts[2],pts[3]
        elif c=="Q":
            pts=[num() for _ in range(4)]
            if rel: pts=[pts[j]+(x if j%2==0 else y) for j in range(4)]
            pen.qCurveTo(T(pts[0],pts[1]),T(pts[2],pts[3]))
            prev_q=(pts[0],pts[1]); prev_c=None; x,y=pts[2],pts[3]
        elif c=="T":
            pts=[num() for _ in range(2)]
            if rel: pts=[pts[0]+x,pts[1]+y]
            q=(2*x-prev_q[0],2*y-prev_q[1]) if prev_q else (x,y)
            pen.qCurveTo(T(*q),T(pts[0],pts[1]))
            prev_q=q; prev_c=None; x,y=pts
        elif c=="A":
            rx,ry,phi=num(),num(),num(); large,sweep=flag(),flag(); nx,ny=num(),num()
            if rel: nx+=x; ny+=y
            for c1x,c1y,c2x,c2y,ex,ey in arc_to_cubics(x,y,rx,ry,phi,int(large),int(sweep),nx,ny):
                pen.curveTo(T(c1x,c1y),T(c2x,c2y),T(ex,ey))
            x,y=nx,ny; prev_c=prev_q=None
        else:
            break
    if open_contour:
        pen.closePath()

def shape_path(el):
    tag=el.tag.split('}')[-1]; a=el.attrib
    f=lambda k,d=0.0: float(a.get(k,d))
    if tag=="circle":
        cx,cy,r=f('cx'),f('cy'),f('r')
        return f"M{cx-r} {cy}a{r} {r} 0 1 0 {2*r} 0a{r} {r} 0 1 0 {-2*r} 0Z"
    if tag=="ellipse":
        cx,cy,rx,ry=f('cx'),f('cy'),f('rx'),f('ry')
        return f"M{cx-rx} {cy}a{rx} {ry} 0 1 0 {2*rx} 0a{rx} {ry} 0 1 0 {-2*rx} 0Z"
    if tag=="rect":
        x,y,w,h=f('x'),f('y'),f('width'),f('height')
        return f"M{x} {y}h{w}v{h}h{-w}Z"
    if tag=="polygon" or tag=="polyline":
        pts=re.findall(r"[-+]?(?:\d*\.\d+|\d+\.?)",a.get('points',''))
        pairs=[f"{pts[i]} {pts[i+1]}" for i in range(0,len(pts)-1,2)]
        return "M"+"L".join(pairs)+("Z" if tag=="polygon" else "")
    return None

def glyph_for_svg(path,upm=1024):
    tree=ET.parse(path); root=tree.getroot()
    vb=[float(v) for v in root.attrib.get('viewBox','0 0 24 24').replace(',',' ').split()]
    minx,miny,w,h=vb
    scale=upm/max(w,h)
    tt_pen=TTGlyphPen(None)
    pen=Cu2QuPen(tt_pen,1.0,reverse_direction=True)
    # desloca viewBox para origem via transform manual nos pontos: usamos flip_y e
    # subtraímos minx/miny reescrevendo com pen transformado não é trivial;
    # bibliotecas alvo usam viewBox começando em 0 0.
    for el in root.iter():
        tag=el.tag.split('}')[-1]
        d=el.attrib.get('d') if tag=='path' else shape_path(el)
        if d:
            # viewBox pode não começar em 0 0 (Material: 0 -960 960 960).
            draw_path(pen,d,scale,upm+miny*scale)
    return tt_pen.glyph()

def main():
    ap=argparse.ArgumentParser()
    ap.add_argument('--icons-dir',required=True)
    ap.add_argument('--family',required=True)
    ap.add_argument('--out',required=True)
    ap.add_argument('--map-out',required=True)
    ap.add_argument('--start',type=lambda s:int(s,0),default=0xE000)
    args=ap.parse_args()
    files=sorted(f for f in os.listdir(args.icons_dir) if f.endswith('.svg'))
    if not files: sys.exit('nenhum svg')
    glyphs={'.notdef':TTGlyphPen(None).glyph()}
    order=['.notdef']; cmap={}; rows=[]
    for idx,name in enumerate(files):
        gname=f"icon{idx}"
        try:
            glyphs[gname]=glyph_for_svg(os.path.join(args.icons_dir,name))
        except Exception as e:
            print(f"falhou {name}: {e}",file=sys.stderr); continue
        code=args.start+len(rows)
        order.append(gname); cmap[code]=gname
        rows.append((code,name[:-4]))
    fb=FontBuilder(1024,isTTF=True)
    fb.setupGlyphOrder(order)
    fb.setupCharacterMap(cmap)
    fb.setupGlyf(glyphs)
    fb.setupHorizontalMetrics({g:(1024,0) for g in order})
    fb.setupHorizontalHeader(ascent=1024,descent=0)
    fb.setupNameTable({'familyName':args.family,'styleName':'Regular',
                       'uniqueFontIdentifier':args.family,'fullName':args.family,
                       'psName':args.family.replace(' ','')})
    fb.setupOS2(sTypoAscender=1024,sTypoDescender=0,usWinAscent=1024,usWinDescent=0)
    fb.setupPost()
    fb.save(args.out)
    with open(args.map_out,'w',encoding='utf-8') as fh:
        fh.write("codigo\tnome\n")
        for code,name in rows:
            fh.write(f"U+{code:04X}\t{name}\n")
    print(f"{len(rows)} glifos -> {args.out} ({os.path.getsize(args.out)} bytes)")

if __name__=='__main__':
    main()
