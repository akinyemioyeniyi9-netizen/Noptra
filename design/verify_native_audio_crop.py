"""Reject missing native-only audio pixels in the actual ADB screenshot."""
import re, struct, subprocess, sys
from pathlib import Path

def verify(png, bounds, scene):
    raw=Path(png).read_bytes()
    if raw[:8]!=b'\x89PNG\r\n\x1a\n' or raw[12:16]!=b'IHDR':
        raise ValueError("Not a PNG screenshot")
    width,height=struct.unpack_from(">II",raw,16)
    pattern=rf"SKIME_GPU_BOUNDS scene={scene} x=(\d+) y=(\d+) w=(\d+) h=(\d+)$"
    matches=re.findall(pattern,Path(bounds).read_text(),re.M)
    if not matches:raise ValueError("Missing viewport bounds")
    x,y,w,h=map(int,matches[-1])
    if min(w,h)<48 or x+w>width or y+h>height:
        raise ValueError("Viewport not fully visible")
    # Trim anti-aliased borders. Only the native 3D stage is included.
    inset=max(2,min(w,h)//20)
    x+=inset;y+=inset;w-=2*inset;h-=2*inset
    rgb=subprocess.check_output(["ffmpeg","-hide_banner","-loglevel","error","-i",str(png),"-vf",f"crop={w}:{h}:{x}:{y}:exact=1,scale=96:96","-frames:v","1","-pix_fmt","rgb24","-f","rawvideo","-"],timeout=20)
    if len(rgb)!=96*96*3:raise ValueError("Invalid decoded screenshot crop")
    points=[]
    dark=0
    for i in range(0,len(rgb),3):
        r,g,b=rgb[i:i+3]
        if max(r,g,b)<25:dark+=1
        if max(r,g,b)>45 and max(r,g,b)-min(r,g,b)>12:points.append(i//3)
    # Require spatially distributed chromatic geometry against a dark stage.
    # A blank buffer, single pixel, flat tint or fallback-free black stage fails.
    if len(points)<24 or dark<96*96//8 or len({p%96 for p in points})<8 or len({p//96 for p in points})<8:
        raise ValueError(f"Native geometry not visible: coloured={len(points)} dark={dark}")
    print(f"SKIME_GPU_COMPOSITED scene={scene} coloured={len(points)} dark={dark}")

if __name__=="__main__":
    try:verify(sys.argv[1],sys.argv[2],int(sys.argv[3]))
    except (ValueError,OSError,subprocess.SubprocessError) as exc:
        raise SystemExit(str(exc))
