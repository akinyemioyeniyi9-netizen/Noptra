"""Generate opaque PNG assets from the canonical Light Path geometry (stdlib only)."""
import json, math, struct, zlib, sys
from pathlib import Path

def png(path, n, icon):
    bg=(16,24,38); blue=(120,217,255); white=(241,245,251)
    # Center within the icon safe zone; system masks can crop the outer background.
    def segment(x,y,ax,ay,bx,by):
        dx=bx-ax; dy=by-ay
        t=max(0,min(1,((x-ax)*dx+(y-ay)*dy)/(dx*dx+dy*dy)))
        return math.hypot(x-ax-t*dx,y-ay-t*dy)
    edges=[(20,50,72,y) for y in (25,50,75)]+[(72,18,91,18),(91,18,91,82),(91,82,72,82),(72,82,72,18)]
    data=bytearray()
    for y in range(n):
        data.append(0)
        for x in range(n):
            u=(x+.5)/n*100; v=(y+.5)/n*100
            if icon: u=(u-50)/.75+50; v=(v-50)/.75+50
            d=min(segment(u,v,*edge) for edge in edges)
            a=max(0,min(1,(1.5-d)*n/100+.5)); b=max(0,min(1,(7-math.hypot(u-20,v-50))*n/100+.5))
            data.extend(round((bg[j]*(1-a)+blue[j]*a)*(1-b)+white[j]*b) for j in range(3))
    def chunk(t,d): return struct.pack(">I",len(d))+t+d+struct.pack(">I",zlib.crc32(t+d)&0xffffffff)
    path.write_bytes(b"\x89PNG\r\n\x1a\n"+chunk(b"IHDR",struct.pack(">IIBBBBB",n,n,8,2,0,0,0))+chunk(b"IDAT",zlib.compress(data,9))+chunk(b"IEND",b""))

def build(root):
    def asset(name, contents):
        p=root/name; p.mkdir(parents=True,exist_ok=True)
        (p/"Contents.json").write_text(json.dumps({"info":{"author":"xcode","version":1},**contents},indent=2))
        return p
    root.mkdir(parents=True,exist_ok=True)
    (root/"Contents.json").write_text(json.dumps({"info":{"author":"xcode","version":1}}))
    p=asset("AppIcon.appiconset",{"images":[{"filename":"Icon.png","idiom":"universal","platform":"ios","size":"1024x1024"}]})
    png(p/"Icon.png",1024,True)
    p=asset("LaunchMark.imageset",{"images":[{"filename":"Mark.png","idiom":"universal","scale":"1x"}]})
    png(p/"Mark.png",180,False)
    asset("LaunchBackground.colorset",{"colors":[{"idiom":"universal","color":{"color-space":"srgb","components":{"red":"0.063","green":"0.094","blue":"0.149","alpha":"1.000"}}}]})
if __name__=="__main__": build(Path(sys.argv[1]))
