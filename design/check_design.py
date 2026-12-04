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
for s in ("dark","light","mono"):
    assert "M20 50L72 25" in (p/f"logo/light-path-{s}.svg").read_text()
print("Design token contrast and logo geometry checks passed")
