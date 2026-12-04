import hashlib, json, struct, tempfile
from pathlib import Path
from generate_audio_glb import generate,NAMES
with tempfile.TemporaryDirectory() as d:
    p=Path(d);generate(p);files=sorted(p.glob("audio_scene_*.glb"))
    assert len(files)==12
    hashes=set()
    for i in range(12):
        b=(p/f"audio_scene_{i}.glb").read_bytes();hashes.add(hashlib.sha256(b).hexdigest())
        magic,version,total=struct.unpack_from("<4sII",b);assert magic==b"glTF" and version==2 and total==len(b)<1024*1024
        length,tag=struct.unpack_from("<I4s",b,12);assert tag==b"JSON"
        j=json.loads(b[20:20+length]);assert j["nodes"][0]["name"]==NAMES[i]
        assert j["accessors"][0]["count"]==j["accessors"][1]["count"] and j["accessors"][0]["count"]>0
        assert j["accessors"][0]["min"][2]<j["accessors"][0]["max"][2]
        assert j["materials"][0]["pbrMetallicRoughness"]
        assert len(j["materials"])==2 and len(j["meshes"][0]["primitives"])==2
        assert j["accessors"][2]["count"]==j["accessors"][3]["count"] and j["accessors"][2]["count"]>0
        assert j["accessors"][2]["min"][2]<j["accessors"][2]["max"][2]
        assert max(j["materials"][1]["emissiveFactor"])>max(j["materials"][0]["emissiveFactor"])
    assert len(hashes)==12
print("12 distinct bounded original PBR audio meshes passed structural checks")
