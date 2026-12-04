import json
from pathlib import Path
p=Path(__file__).parent
tokens=json.loads((p/"tokens.json").read_text())
def luminance(s):
    v=[int(s[i:i+2],16)/255 for i in (1,3,5)]
    return sum(w*(x/12.92 if x<=.04045 else ((x+.055)/1.055)**2.4) for x,w in zip(v,[.2126,.7152,.0722]))
for appearance in ("light","dark"):
    t=tokens[appearance]
    for bg in ("background","surface"):
        for fg in ("text","secondary","accent","warning"):
            a,b=sorted([luminance(t[bg]),luminance(t[fg])])
            assert (b+.05)/(a+.05)>=4.5,(appearance,bg,fg)
import xml.etree.ElementTree as ET
g=tokens["geometry"]
assert len(g["blades"])==6 and all(len(x)==5 for x in g["blades"])
for s in ("dark","light","mono"):
    paths=ET.parse(p/f"logo/light-path-{s}.svg").getroot().findall("{http://www.w3.org/2000/svg}path")
    assert len(paths)==7
    for path,poly in zip(paths,g["blades"]+[g["core"]]):
        coords=[float(v) for v in path.attrib["d"].replace("M","").replace("L"," ").replace("Z","").replace(","," ").split()]
        assert coords==[v for xy in poly for v in xy]
assert tokens["motion"]["launchMs"]==2600
print("Design token contrast and logo geometry checks passed")

import plistlib
native=p.parent/"research/bundle1/native"
manifest=ET.parse(native/"android/src/main/AndroidManifest.xml").getroot()
assert manifest.find("application").attrib["{http://schemas.android.com/apk/res/android}label"]=="Skime"
with (native/"ios/Info.plist").open("rb") as f:
    info=plistlib.load(f)
assert info["CFBundleDisplayName"]=="Skime" and info["CFBundleExecutable"]=="SkimeProbe"
assert info["CFBundleIdentifier"]=="com.skime.research.probe"
config=(native/"android/build.gradle.kts").read_text()
assert 'namespace = "com.skime.research"' in config
assert 'applicationId = "com.skime.research.probe"' in config
for rel in ("android/src/main/kotlin/com/skime/research/BrandUI.kt","android/src/main/kotlin/com/skime/research/MainActivity.kt","ios/BrandUI.swift","ios/ProbeApp.swift"):
    source=(native/rel).read_text()
    assert source.strip(),rel
for rel in ("android/src/main/kotlin/com/skime/research/BrandUI.kt","ios/BrandUI.swift"):
    source=(native/rel).read_text()
    assert '"Ski"' in source and '"me"' in source,rel
print("Skime public brand consistency checks passed")

# Check every tracked filename and file, including workflow and test sources.
import subprocess
root=p.parent
retired=(("opto"+"vox").encode(), ("lu"+"mit").encode())
for entry in subprocess.check_output(["git","-C",str(root),"ls-files","-z"]).split(b"\0"):
    if not entry: continue
    assert not any(word in entry.lower() for word in retired),entry
    path=root/entry.decode("utf-8")
    assert path.is_file(),str(path)
    assert not any(word in path.read_bytes().lower() for word in retired),str(path)
print("Complete tracked-tree brand regression check passed")

# Public interface copy and grouped content entry regression.
for rel in ("ios/StudioMedia.swift","android/src/main/kotlin/com/skime/research/StudioMedia.kt"):
    source=(native/rel).read_text()
    for label in ("Up next","Media, documents and presentations.","Import content","Documents","Online","Up next"):
        assert label in source,(rel,label)
for rel in ("ios/ProbeApp.swift","ios/BrandUI.swift","ios/StudioMedia.swift","android/src/main/kotlin/com/skime/research/MainActivity.kt","android/src/main/kotlin/com/skime/research/BrandUI.kt","android/src/main/kotlin/com/skime/research/StudioMedia.kt"):
    source=(native/rel).read_text().lower()
    for label in ("research journal","optical research","skime / r&d",'"research"'):
        assert label not in source,(rel,label)
print("Grouped source and public copy regression passed")

# Actual primary button foreground on the palette background (not merely text on panels).
for appearance in ("light","dark"):
    background=tokens[appearance]["accent"]
    foreground=tokens["dark"]["background"] if appearance=="dark" else "#FFFFFF"
    a,b=sorted([luminance(background),luminance(foreground)])
    ratio=(b+.05)/(a+.05)
    assert ratio>=4.5,(appearance,"primary control",ratio)
    print(f"{appearance} primary control token contrast: {ratio:.2f}:1")

# Generated layout tokens must match tokens.json.
import runpy,sys as _sys
_argv=_sys.argv
_sys.argv=["generate_tokens.py","--check"]
runpy.run_path(str(p.parent/"generate_tokens.py") if False else str(root/"design"/"generate_tokens.py"),run_name="__main__")
_sys.argv=_argv
