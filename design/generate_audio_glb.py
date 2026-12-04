"""Original deterministic, bounded glTF 2.0 PBR audio scene bank."""
import json, math, struct, sys, random
from pathlib import Path
TAU=math.tau
NAMES=["Liquid Prism","Aurora","Nebula","Pulse","Particle Flow","Crystal","Wavefield","Solar","Kaleidoscope","Abyss","Silk","Infinity"]
COLORS=[(.05,.70,.86),(.08,.85,.52),(.52,.18,.94),(.08,.45,.96),(.90,.48,.08),(.25,.82,.90),(.05,.72,.64),(.95,.23,.04),(.76,.12,.77),(.08,.28,.70),(.92,.64,.24),(.36,.30,.94)]
def build(index,path):
    rng=random.Random(index+812)
    pos=[];norm=[];meshes=[];nodes=[];views=[];access=[];materials=[];blob=bytearray()
    def tri(a,b,c):
        u=[b[j]-a[j] for j in range(3)];v=[c[j]-a[j] for j in range(3)]
        n=[u[1]*v[2]-u[2]*v[1],u[2]*v[0]-u[0]*v[2],u[0]*v[1]-u[1]*v[0]]
        m=math.sqrt(sum(x*x for x in n))
        if m>1e-8:pos.extend([a,b,c]);norm.extend([tuple(x/m for x in n)]*3)
    def surface(fn,nu=36,nv=9):
        for j in range(nu):
            for k in range(nv):
                a,b,c,d=(fn(u/nu,v/nv) for u,v in [(j,k),(j+1,k),(j+1,k+1),(j,k+1)])
                tri(a,b,c);tri(a,c,d)
    def jewel(x,y,z,r,elong=1):
        v=[(x+r,y,z),(x,y+r*elong,z),(x-r,y,z),(x,y-r*elong,z),(x,y,z+r),(x,y,z-r)]
        for j in range(4):
            tri(v[j],v[(j+1)%4],v[4]);tri(v[(j+1)%4],v[j],v[5])
    def ring(radius,tube,tilt,phase=0,waves=0):
        def fn(u,v):
            a=TAU*u;b=TAU*v;r=radius*(1+.12*math.sin(waves*a+phase)) if waves else radius
            x=(r+tube*math.cos(b))*math.cos(a);y=(r+tube*math.cos(b))*math.sin(a);z=tube*math.sin(b)
            return (x,y*math.cos(tilt)-z*math.sin(tilt),y*math.sin(tilt)+z*math.cos(tilt))
        surface(fn,44,8)
    def ribbon(layer,kind):
        def fn(u,v):
            t=(u-.5)*2.0;w=(v-.5)*.15;angle=t*(2 if kind==1 else 3)+layer*.58
            if kind==1:return (t,.27*math.sin(angle)+layer*.14+w,.22*math.cos(angle)+w*math.sin(angle))
            if kind==6:return (t,.27*math.sin(t*5+layer*.7)+w,layer*.16-.48)
            return (t,.23*math.sin(angle)+w*math.cos(angle),.38*math.cos(angle)+w*math.sin(angle)+layer*.10)
        surface(fn,44,4)
    if index==0:
        for j in range(4):ring(.48+j*.13,.065,j*.58,j,5)
    elif index in (1,6,10):
        for j in range(7):ribbon(j-3,index)
    elif index in (2,4,9):
        for j in range(112):
            a=rng.random()*TAU;z=rng.uniform(-.8,.8);r=rng.uniform(.1,.95)
            if index==4:a=j*.29;z=.55*math.sin(a*.5)
            if index==9:z=.6*math.cos(a);r=.4+.48*r
            jewel(r*math.cos(a),r*math.sin(a),z,rng.uniform(.022,.057),1.4 if index==9 else 1)
    elif index==3:
        for j in range(5):ring(.24+j*.15,.035,j*.12)
    elif index==5:
        jewel(0,0,0,.36,1.7)
        for j in range(8):
            a=j*TAU/8;jewel(.63*math.cos(a),.63*math.sin(a),.15*math.sin(2*a),.17,2.0)
    elif index==7:
        surface(lambda u,v:(.52*math.sin(math.pi*v)*math.cos(TAU*u),.52*math.cos(math.pi*v),.52*math.sin(math.pi*v)*math.sin(TAU*u)),44,22)
        for j in range(3):ring(.74+j*.09,.04,j*.9,j,3)
    elif index==8:
        for j in range(8):
            a=j*TAU/8;jewel(.57*math.cos(a),.57*math.sin(a),0,.23,1.3)
        ring(.87,.025,.25)
    else:
        for j in range(3):
            ring(.64,.06,j*math.pi/3,j,2)
        jewel(0,0,0,.18)
    # Distinct high-contrast secondary geometry adds parallax and depth without textures.
    # Preserve the original scene silhouette and the 1 MiB resource ceiling.
    split=len(pos)
    if index in (1,6,10):
        for j in range(18):
            t=(j/17-.5)*2.0
            jewel(t,.34*math.sin(t*4+index),.46*math.cos(t*3),.033,1.6)
    elif index in (2,4,9):
        for j in range(22):
            a=j*TAU/22;rad=.84+.10*math.sin(j*1.7+index)
            jewel(rad*math.cos(a),rad*math.sin(a),.52*math.sin(a*3),.038,1.8)
    else:
        for j in range(24):
            a=j*TAU/24;rad=.92+.06*math.sin(a*(index%4+2))
            jewel(rad*math.cos(a),rad*math.sin(a)*.73,.37*math.sin(a*2+index),.029+(j%4)*.006,1.3)
    def accessor(rows,position=False):
        off=len(blob)
        for row in rows:blob.extend(struct.pack("<3f",*row))
        views.append(dict(buffer=0,byteOffset=off,byteLength=len(blob)-off,target=34962))
        d=dict(bufferView=len(views)-1,componentType=5126,count=len(rows),type="VEC3")
        if position:d.update(min=[min(v[j] for v in rows) for j in range(3)],max=[max(v[j] for v in rows) for j in range(3)])
        access.append(d);return len(access)-1
    c=COLORS[index]
    materials=[dict(name=NAMES[index],doubleSided=True,pbrMetallicRoughness=dict(baseColorFactor=list(c)+[1],metallicFactor=.65 if index in (0,5,8,11) else .18,roughnessFactor=.25 if index in (0,5,8,11) else .42),emissiveFactor=[x*.28 for x in c])]
    accent=tuple(min(1,.36+.70*x) for x in c)
    materials.append(dict(name=NAMES[index]+" · light accents",doubleSided=True,pbrMetallicRoughness=dict(baseColorFactor=list(accent)+[1],metallicFactor=.12,roughnessFactor=.34),emissiveFactor=[x*.65 for x in accent]))
    meshes=[dict(primitives=[
        dict(attributes=dict(POSITION=accessor(pos[:split],True),NORMAL=accessor(norm[:split])),material=0,mode=4),
        dict(attributes=dict(POSITION=accessor(pos[split:],True),NORMAL=accessor(norm[split:])),material=1,mode=4)
    ])]
    nodes=[dict(mesh=0,name=NAMES[index])]
    d=dict(asset=dict(version="2.0",generator="Skime original audio geometry"),scene=0,scenes=[dict(nodes=[0])],nodes=nodes,meshes=meshes,materials=materials,accessors=access,bufferViews=views,buffers=[dict(byteLength=len(blob))])
    raw=json.dumps(d,separators=(",",":")).encode();raw+=b" "*((-len(raw))%4);blob+=b"\0"*((-len(blob))%4)
    out=struct.pack("<4sII",b"glTF",2,12+8+len(raw)+8+len(blob))+struct.pack("<I4s",len(raw),b"JSON")+raw+struct.pack("<I4s",len(blob),b"BIN\0")+blob
    assert 0<len(out)<1024*1024 and len(pos)%3==0
    path.write_bytes(out)
def generate(folder):
    folder=Path(folder);folder.mkdir(parents=True,exist_ok=True)
    for i in range(len(NAMES)):build(i,folder/f"audio_scene_{i}.glb")
if __name__=="__main__":generate(sys.argv[1])
