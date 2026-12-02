#!/usr/bin/env python3
"""Generate 100 named TTF display faces for Teclado Barra Pro."""
from copy import deepcopy
from pathlib import Path
import re, sys, unicodedata
from fontTools.ttLib import TTFont
from fontTools.pens.ttGlyphPen import TTGlyphPen
from fontTools.pens.transformPen import TransformPen
from fontTools import subset

FAMILIES = [
  [
    "Royal Serif",
    "Elegantes e luxuosas"
  ],
  [
    "Luxury Contrast",
    "Elegantes e luxuosas"
  ],
  [
    "Imperial",
    "Elegantes e luxuosas"
  ],
  [
    "Golden Script",
    "Elegantes e luxuosas"
  ],
  [
    "Velvet",
    "Elegantes e luxuosas"
  ],
  [
    "Noir Editorial",
    "Elegantes e luxuosas"
  ],
  [
    "Regal Display",
    "Elegantes e luxuosas"
  ],
  [
    "Pearl",
    "Elegantes e luxuosas"
  ],
  [
    "Monarch",
    "Elegantes e luxuosas"
  ],
  [
    "Elysium",
    "Elegantes e luxuosas"
  ],
  [
    "Cyber Grid",
    "Futuristas e tecnológicas"
  ],
  [
    "Neon Pulse",
    "Futuristas e tecnológicas"
  ],
  [
    "Quantum",
    "Futuristas e tecnológicas"
  ],
  [
    "Mecha",
    "Futuristas e tecnológicas"
  ],
  [
    "Orbit",
    "Futuristas e tecnológicas"
  ],
  [
    "Digital Core",
    "Futuristas e tecnológicas"
  ],
  [
    "Hyperion",
    "Futuristas e tecnológicas"
  ],
  [
    "Synthwave",
    "Futuristas e tecnológicas"
  ],
  [
    "Vector",
    "Futuristas e tecnológicas"
  ],
  [
    "Nexus Tech",
    "Futuristas e tecnológicas"
  ],
  [
    "Signature",
    "Manuscritas e artísticas"
  ],
  [
    "Brush Flow",
    "Manuscritas e artísticas"
  ],
  [
    "Ink Master",
    "Manuscritas e artísticas"
  ],
  [
    "Wild Brush",
    "Manuscritas e artísticas"
  ],
  [
    "Calligraphy",
    "Manuscritas e artísticas"
  ],
  [
    "Romantic",
    "Manuscritas e artísticas"
  ],
  [
    "Vintage Pen",
    "Manuscritas e artísticas"
  ],
  [
    "Freehand",
    "Manuscritas e artísticas"
  ],
  [
    "Poetry",
    "Manuscritas e artísticas"
  ],
  [
    "Flourish",
    "Manuscritas e artísticas"
  ],
  [
    "Black Crown",
    "Góticas e medievais"
  ],
  [
    "Dark Lord",
    "Góticas e medievais"
  ],
  [
    "Old Empire",
    "Góticas e medievais"
  ],
  [
    "Medieval",
    "Góticas e medievais"
  ],
  [
    "Iron Gothic",
    "Góticas e medievais"
  ],
  [
    "Raven",
    "Góticas e medievais"
  ],
  [
    "Castle",
    "Góticas e medievais"
  ],
  [
    "Viking",
    "Góticas e medievais"
  ],
  [
    "Occult",
    "Góticas e medievais"
  ],
  [
    "Dracula",
    "Góticas e medievais"
  ],
  [
    "Retro 70",
    "Retrô e vintage"
  ],
  [
    "Disco",
    "Retrô e vintage"
  ],
  [
    "Western",
    "Retrô e vintage"
  ],
  [
    "Rockabilly",
    "Retrô e vintage"
  ],
  [
    "Arcade",
    "Retrô e vintage"
  ],
  [
    "Classic Sign",
    "Retrô e vintage"
  ],
  [
    "Groovy",
    "Retrô e vintage"
  ],
  [
    "Circus",
    "Retrô e vintage"
  ],
  [
    "Vintage Press",
    "Retrô e vintage"
  ],
  [
    "Art Deco",
    "Retrô e vintage"
  ],
  [
    "Outline",
    "Decorativas e experimentais"
  ],
  [
    "Double Line",
    "Decorativas e experimentais"
  ],
  [
    "Bubble",
    "Decorativas e experimentais"
  ],
  [
    "Circus Pop",
    "Decorativas e experimentais"
  ],
  [
    "Shadow",
    "Decorativas e experimentais"
  ],
  [
    "Glitch",
    "Decorativas e experimentais"
  ],
  [
    "Ornament",
    "Decorativas e experimentais"
  ],
  [
    "Floral",
    "Decorativas e experimentais"
  ],
  [
    "Diamond",
    "Decorativas e experimentais"
  ],
  [
    "Liquid",
    "Decorativas e experimentais"
  ],
  [
    "Titan",
    "Fortes e impactantes"
  ],
  [
    "Heavy Metal",
    "Fortes e impactantes"
  ],
  [
    "Block",
    "Fortes e impactantes"
  ],
  [
    "Brutalist",
    "Fortes e impactantes"
  ],
  [
    "Slab",
    "Fortes e impactantes"
  ],
  [
    "Condensed",
    "Fortes e impactantes"
  ],
  [
    "Stencil",
    "Fortes e impactantes"
  ],
  [
    "Impact Pro",
    "Fortes e impactantes"
  ],
  [
    "Industrial",
    "Fortes e impactantes"
  ],
  [
    "Champion",
    "Fortes e impactantes"
  ],
  [
    "Monolith",
    "Geométricas e minimalistas"
  ],
  [
    "Circle",
    "Geométricas e minimalistas"
  ],
  [
    "Modular",
    "Geométricas e minimalistas"
  ],
  [
    "Swiss",
    "Geométricas e minimalistas"
  ],
  [
    "Architecture",
    "Geométricas e minimalistas"
  ],
  [
    "Thin Line",
    "Geométricas e minimalistas"
  ],
  [
    "Modernist",
    "Geométricas e minimalistas"
  ],
  [
    "Grid System",
    "Geométricas e minimalistas"
  ],
  [
    "Minimal Mono",
    "Geométricas e minimalistas"
  ],
  [
    "Sculpt",
    "Geométricas e minimalistas"
  ],
  [
    "Fairytale",
    "Fantasia e personalidade"
  ],
  [
    "Magic",
    "Fantasia e personalidade"
  ],
  [
    "Fantasy",
    "Fantasia e personalidade"
  ],
  [
    "Alien",
    "Fantasia e personalidade"
  ],
  [
    "Monster",
    "Fantasia e personalidade"
  ],
  [
    "Toy",
    "Fantasia e personalidade"
  ],
  [
    "Dream",
    "Fantasia e personalidade"
  ],
  [
    "Mystic",
    "Fantasia e personalidade"
  ],
  [
    "Cartoon",
    "Fantasia e personalidade"
  ],
  [
    "Wonder",
    "Fantasia e personalidade"
  ],
  [
    "Aether",
    "Experimentais e exclusivas"
  ],
  [
    "Obsidian",
    "Experimentais e exclusivas"
  ],
  [
    "Kinetic",
    "Experimentais e exclusivas"
  ],
  [
    "Fractal",
    "Experimentais e exclusivas"
  ],
  [
    "Chromatic",
    "Experimentais e exclusivas"
  ],
  [
    "Nocturne",
    "Experimentais e exclusivas"
  ],
  [
    "Eclipse",
    "Experimentais e exclusivas"
  ],
  [
    "Paradox",
    "Experimentais e exclusivas"
  ],
  [
    "Nebula",
    "Experimentais e exclusivas"
  ],
  [
    "Signature X",
    "Experimentais e exclusivas"
  ]
]

def slug(s):
    s=unicodedata.normalize('NFD',s).encode('ascii','ignore').decode().lower()
    return re.sub(r'[^a-z0-9]+','_',s).strip('_')

def matrix(i):
    group, v = divmod(i,10); t=v/9.0
    profiles=[
      (0.94+0.12*t,0.00+0.10*t,1.00,0),(0.82+0.28*t,0.08+0.12*t,1.00,0),
      (0.90+0.18*t,-0.10+0.20*t,1.00,8),(0.88+0.20*t,0.16+0.10*t,1.00,0),
      (0.92+0.16*t,0.00+0.06*t,1.00+0.08*t,0),(0.86+0.24*t,-0.08+0.16*t,1.00,12),
      (0.90+0.22*t,0.02+0.06*t,1.04+0.10*t,0),(0.78+0.32*t,0,1.00,0),
      (0.90+0.20*t,0.12-0.24*t,1.02,6),(0.84+0.28*t,-0.12+0.24*t,1.00+0.06*t,10)]
    sx,sh,sy,y=profiles[group]
    sx*=1+((i%5)-2)*0.012; sy*=1+((i%7)-3)*0.008
    sh+=((i%3)-1)*0.012; dx=((i%4)-1.5)*3; dy=y+((i%5)-2)*2
    return (sx,0.0,sh,sy,dx,dy)

def subset_base(path):
    f=TTFont(path); opts=subset.Options(); opts.layout_features=['*']
    opts.name_IDs=[0,1,2,3,4,5,6,13,14,16,17,18,19,20,21,22]
    chars=set(range(0x20,0x250))|set(range(0x300,0x370))|set(range(0x2000,0x2070))|set(range(0x20A0,0x20D0))|set(range(0x2100,0x2150))
    sub=subset.Subsetter(options=opts); sub.populate(unicodes=chars); sub.subset(f); return f

def make_face(base,out,name,i):
    f=deepcopy(base); gs=f.getGlyphSet(); m=matrix(i); glyfs={}; metrics={}
    for gn in f.getGlyphOrder():
        p=TTGlyphPen(gs); gs[gn].draw(TransformPen(p,m)); glyfs[gn]=p.glyph()
        adv,lsb=f['hmtx'].metrics[gn]; metrics[gn]=(max(200,int(adv*m[0])),int(lsb*m[0]+m[4]))
    f['glyf'].glyphs=glyfs; f['hmtx'].metrics=metrics
    for tag in ('fpgm','prep','cvt '):
        if tag in f: del f[tag]
    f['hhea'].advanceWidthMax=max(x[0] for x in metrics.values())
    f['OS/2'].usWeightClass=400+(i%5)*100
    f['OS/2'].sTypoAscender=800; f['OS/2'].sTypoDescender=-200
    f['OS/2'].usWinAscent=1000; f['OS/2'].usWinDescent=300
    records={1:name,2:'Regular',3:'BarraPro-%03d'%(i+1),4:name,6:re.sub(r'[^A-Za-z0-9-]','',name.replace(' ','')),16:name,17:'Regular'}
    for nid,val in records.items():
        f['name'].setName(val,nid,3,1,0x409); f['name'].setName(val,nid,1,0,0)
    f.save(out,reorderTables=True)

def main():
    out=Path(sys.argv[1]); out.mkdir(parents=True,exist_ok=True)
    src=Path('/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf')
    if not src.exists(): raise SystemExit('DejaVu Sans base font missing')
    base=subset_base(src)
    for i,(name,cat) in enumerate(FAMILIES):
        make_face(base,out/('%02d_%s.ttf'%(i+1,slug(name))),name,i)
    print('Generated %d font files'%len(FAMILIES))

if __name__=='__main__': main()