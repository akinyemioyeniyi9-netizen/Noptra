"""Deterministic, original beveled 3D aperture mesh; glTF 2.0 PBR, no textures or network."""
import json, math, struct, sys
from pathlib import Path
ROOT=Path(__file__).parent
G=json.loads((ROOT/"tokens.json").read_text())["geometry"]
def linear(x):
    return x/12.92 if x<=.04045 else ((x+.055)/1.055)**2.4
def color(h):
    return [linear(int(h[i:i+2],16)/255) for i in (1,3,5)]
def polygon_mesh(poly,depth=.12):
    p=[((x-50)/50,(50-y)/50) for x,y in poly]
    if sum(a[0]*b[1]-a[1]*b[0] for a,b in zip(p,p[1:]+p[:1]))<0:p.reverse()
    cx=sum(x for x,y in p)/len(p);cy=sum(y for x,y in p)/len(p)
    rings=[[(cx+(x-cx)*s,cy+(y-cy)*s,z) for x,y in p] for s,z in [(.87,-depth), (1,-depth*.62),(1,depth*.62),(.87,depth)]]
    pos=[];norm=[]
    def tri(a,b,c):
        u=[b[i]-a[i] for i in range(3)];v=[c[i]-a[i] for i in range(3)]
        n=[u[1]*v[2]-u[2]*v[1],u[2]*v[0]-u[0]*v[2],u[0]*v[1]-u[1]*v[0]]
        m=math.sqrt(sum(x*x for x in n))
        if m<1e-9:return
        pos.extend([a,b,c]);norm.extend([tuple(x/m for x in n)]*3)
    for j in range(len(p)):
        l=(j+1)%len(p)
        tri((cx,cy,depth),rings[-1][j],rings[-1][l])
        tri((cx,cy,-depth),rings[0][l],rings[0][j])
        for r in range(3):
            lo,hi=rings[r:r+2]
            tri(lo[j],lo[l],hi[l]);tri(lo[j],hi[l],hi[j])
    return pos,norm
def build(path):
    blob=bytearray();views=[];access=[];meshes=[];nodes=[];materials=[]
    def vecs(data,position=False):
        off=len(blob);blob.extend(b"".join(struct.pack("<3f",*v) for v in data))
        views.append(dict(buffer=0,byteOffset=off,byteLength=len(blob)-off,target=34962))
        a=dict(bufferView=len(views)-1,componentType=5126,count=len(data),type="VEC3")
        if position:a.update(min=[min(v[i] for v in data) for i in range(3)],max=[max(v[i] for v in data) for i in range(3)])
        access.append(a);return len(access)-1
    for i,(poly,h) in enumerate(zip(G["blades"]+[G["core"]],G["bladeColors"]+["#F3F7FF"])):
        rgb=color(h)
        materials.append(dict(name=f"Prism facet {i+1}",pbrMetallicRoughness=dict(baseColorFactor=rgb+[1],metallicFactor=.35 if i<6 else .05,roughnessFactor=.29 if i<6 else .38),emissiveFactor=[x*(.12 if i<6 else .50) for x in rgb]))
        p,n=polygon_mesh(poly,.12 if i<6 else .075)
        meshes.append(dict(primitives=[dict(attributes=dict(POSITION=vecs(p,True),NORMAL=vecs(n)),material=i,mode=4)]))
        nodes.append(dict(mesh=i,name=f"Facet_{i+1:02}"))
    d=dict(asset=dict(version="2.0",generator="Optovox deterministic prism mesh"),scene=0,scenes=[dict(nodes=list(range(len(nodes))))],nodes=nodes,meshes=meshes,materials=materials,accessors=access,bufferViews=views,buffers=[dict(byteLength=len(blob))])
    raw=json.dumps(d,separators=(",",":")).encode();raw+=b" "*((-len(raw))%4);blob+=b"\0"*((-len(blob))%4)
    out=struct.pack("<4sII",b"glTF",2,12+8+len(raw)+8+len(blob))+struct.pack("<I4s",len(raw),b"JSON")+raw+struct.pack("<I4s",len(blob),b"BIN\0")+blob
    path=Path(path);path.parent.mkdir(parents=True,exist_ok=True);path.write_bytes(out)
    print(f"Generated {path}: {len(out)} bytes, {len(meshes)} bevelled 3D meshes")
if __name__=="__main__":build(sys.argv[1])
