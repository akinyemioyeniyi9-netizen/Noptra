"""P1 foundation checks. Run from any directory."""
from pathlib import Path
import json, re, subprocess, sys
root = Path(__file__).resolve().parents[1]
subprocess.run([sys.executable, str(root/"design/generate_tokens.py"), "--check"], check=True)
tokens = json.loads((root/"design/tokens.json").read_text())
def luminance(h):
    a = [int(h[i:i+2], 16)/255 for i in (1,3,5)]
    a = [v/12.92 if v <= .04045 else ((v+.055)/1.055)**2.4 for v in a]
    return sum(v*w for v,w in zip(a, (.2126,.7152,.0722)))
for index in range(2):
    for fg in ("text.primary","text.secondary"):
        for bg in ("bg.base","bg.raised","bg.overlay"):
            a,b = sorted([luminance(tokens["colors"][fg][index]),luminance(tokens["colors"][bg][index])])
            assert (b+.05)/(a+.05) >= 4.5, (fg,bg,index)
banned = re.compile(r"project from your camera|torch projector|beam it|project this|coming soon|all smart TVs|video over Bluetooth", re.I)
for p in [*root.glob("ios/SkimePro/*.swift"), *root.glob("android/app/src/main/**/*.kt"), *root.glob("android/app/src/main/**/*.xml")]:
    s = p.read_text()
    assert not banned.search(s), p
    if p.name not in ("Tokens.swift","Tokens.kt"):
        assert not re.search(r"0x[0-9a-fA-F]{6,8}|#[0-9a-fA-F]{6,8}",s), p
for doc in ["STACK","ARCHITECTURE","FUNCTIONS","LOG","LICENCES"]:
    assert (root/f"docs/{doc}.md").stat().st_size > 0
for f in ["ios/project.yml","android/app/build.gradle.kts"]:
    assert "com.skime.pro" in (root/f).read_text()
print("Token drift, text contrast, foundation copy/raw colour checks, identifiers and required documents passed.")
