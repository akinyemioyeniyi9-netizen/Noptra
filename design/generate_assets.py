"""Render opaque iPhone assets from canonical Prism Aperture polygons."""
import json, math, struct, zlib, sys
from pathlib import Path
tokens=json.loads((Path(__file__).parent/"tokens.json").read_text())
geo=tokens["geometry"]
def rgb(s): return tuple(int(s[i:i+2],16) for i in (1,3,5))
def png(path,n,icon):
    bg=rgb(tokens["dark"]["background"]); polygons=geo["blades"]+[geo["core"]]
    cols=[rgb(x) for x in geo["bladeColors"]]+[(243,247,255)]
    scale=.78 if icon else .90
    def pt(p): return ((p[0]-50)*scale/100*n+n/2,(p[1]-50)*scale/100*n+n/2)
    polys=[[pt(q) for q in poly] for poly in polygons]
    rows=[]
    for y in range(n):
        row=bytearray(bg*n)
        for poly,col in zip(polys,cols):
            hits=[]
            for (x1,y1),(x2,y2) in zip(poly,poly[1:]+poly[:1]):
                if min(y1,y2)<=y+.5<max(y1,y2): hits.append(x1+(y+.5-y1)*(x2-x1)/(y2-y1))
            hits.sort()
            for left,right in zip(hits[::2],hits[1::2]):
                start=max(0,math.ceil(left-.5));end=min(n,math.ceil(right-.5))
                if end>start:row[3*start:3*end]=bytes(col)*(end-start)
        rows.append(b"\0"+row)
    def chunk(t,d):return struct.pack(">I",len(d))+t+d+struct.pack(">I",zlib.crc32(t+d)&0xffffffff)
    path.write_bytes(b"\x89PNG\r\n\x1a\n"+chunk(b"IHDR",struct.pack(">IIBBBBB",n,n,8,2,0,0,0))+chunk(b"IDAT",zlib.compress(b"".join(rows),9))+chunk(b"IEND",b""))
def build(root):
    def asset(name,contents):
        p=root/name;p.mkdir(parents=True,exist_ok=True)
        (p/"Contents.json").write_text(json.dumps({"info":{"author":"xcode","version":1},**contents},indent=2))
        return p
    root.mkdir(parents=True,exist_ok=True)
    (root/"Contents.json").write_text(json.dumps({"info":{"author":"xcode","version":1}}))
    p=asset("AppIcon.appiconset",{"images":[{"filename":"Icon.png","idiom":"universal","platform":"ios","size":"1024x1024"}]})
    png(p/"Icon.png",1024,True)
    p=asset("LaunchMark.imageset",{"images":[{"filename":"Mark.png","idiom":"universal","scale":"1x"}]})
    png(p/"Mark.png",180,False)
    asset("LaunchBackground.colorset",{"colors":[{"idiom":"universal","color":{"color-space":"srgb","components":{"red":"0.02745","green":"0.05098","blue":"0.09804","alpha":"1.000"}}}]})
if __name__=="__main__":build(Path(sys.argv[1]))
