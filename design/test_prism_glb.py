import json, struct, math, tempfile
from pathlib import Path
from generate_prism_glb import build
with tempfile.TemporaryDirectory() as d:
    p=Path(d)/"prism.glb";build(p);raw=p.read_bytes();build(p);assert raw==p.read_bytes()
    magic,version,length=struct.unpack_from("<4sII",raw);assert (magic,version,length)==(b"glTF",2,len(raw))
    n,kind=struct.unpack_from("<I4s",raw,12);assert kind==b"JSON"
    g=json.loads(raw[20:20+n]);assert len(g["meshes"])==7 and len(g["materials"])==7
    animation=g["animations"][0];assert len(animation["channels"])==14
    assert {c["target"]["node"] for c in animation["channels"]}==set(range(7))
    for s in animation["samplers"]:
        a=g["accessors"][s["input"]];b=g["accessors"][s["output"]]
        assert a["min"]==[0.] and a["max"]==[2.7] and a["count"]==b["count"]==5
    size,kind=struct.unpack_from("<I4s",raw,20+n);assert kind==b"BIN\0"
    data=raw[28+n:];assert len(data)==size and size>=g["buffers"][0]["byteLength"]
    for mesh in g["meshes"]:
        p=mesh["primitives"][0];a=g["accessors"][p["attributes"]["POSITION"]];b=g["accessors"][p["attributes"]["NORMAL"]]
        assert a["count"]==b["count"] and a["count"]%3==0
        assert a["min"][2]<0<a["max"][2]
        for q in (a,b):
            v=g["bufferViews"][q["bufferView"]];assert v["byteOffset"]+v["byteLength"]<=len(data)
            rows=list(struct.iter_unpack("<3f",data[v["byteOffset"]:v["byteOffset"]+v["byteLength"]]))
            assert len(rows)==q["count"] and all(math.isfinite(x) for r in rows for x in r)
            if q is b:assert all(abs(sum(x*x for x in r)-1)<1e-5 for r in rows)
print("Prism GLB structural, normal, depth and reproducibility checks passed")
