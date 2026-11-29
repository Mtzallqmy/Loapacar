"""Build the seated driver's head from the CC0 MakeHuman base mesh, and an original shirt mesh/skin.
Usage: python3 art/driver/build_driver_assets.py /path/to/base.obj
The body source is not bundled: only head and neck triangles are emitted.
"""
import argparse,math,struct
from pathlib import Path
import numpy as np
from PIL import Image

def load_source(path):
    vs=[];fs=[];group="body"
    for line in Path(path).read_text().splitlines():
        if line.startswith("v "):vs.append([float(v) for v in line.split()[1:4]])
        elif line.startswith("g "):group=line.split()[1]
        elif line.startswith("f ") and group=="body":
            fs.append([int(v.split("/")[0])-1 for v in line.split()[1:]])
    return np.array(vs,dtype=np.float32),fs

def write_mesh(out,positions,faces,uv_mapper):
    triangles=[]
    for f in faces:
        for i in range(1,len(f)-1):triangles.append((f[0],f[i],f[i+1]))
    normals=np.zeros_like(positions)
    for a,b,c in triangles:
        cross=np.cross(positions[b]-positions[a],positions[c]-positions[a])
        for i in (a,b,c):normals[i]+=cross
    length=np.linalg.norm(normals,axis=1)
    normals/=np.maximum(length[:,None],1e-8)
    buf=[]
    for inds in triangles:
        uv=[uv_mapper(positions[i]) for i in inds]
        if max(u for u,v in uv)-min(u for u,v in uv)>.5:
            uv=[(u+1 if u<.5 else u,v) for u,v in uv]
        for i,(u,v) in zip(inds,uv):buf.extend((*positions[i],*normals[i],u,v))
    np.array(buf,dtype="<f4").tofile(out)

def head(source,out):
    vs,fs=source
    fs=[f for f in fs if all(vs[i,1]>=5.82 and abs(vs[i,0])<=.97 for i in f)]
    used=sorted({i for f in fs for i in f})
    mapping={idx:i for i,idx in enumerate(used)}
    p=(vs[used]-np.array([0,7.30,.64],dtype=np.float32))*.105
    faces=[[mapping[i] for i in f] for f in fs]
    def uv(v):
        x,y,z=v
        u=.5+math.atan2(float(x),float(z))/(2*math.pi)
        raw_y=float(y)/.105+7.30
        return u,.01+.98*max(0,min(1,(8.4913-raw_y)/2.6713))
    write_mesh(out,p,faces,uv)

def shirt(out):
    # A continuous tapered garment surface with anatomical shoulder and waist contours.
    rings=[(-.5,.38,.40),(-.44,.43,.46),(-.22,.435,.48),
           (.0,.44,.50),(.23,.49,.48),(.37,.50,.43),(.45,.42,.34),(.5,.23,.27)]
    n=32;p=[];faces=[]
    for y,rx,rz in rings:
        for i in range(n):
            a=2*math.pi*i/n
            ripple=.012*math.sin(3*a+y*15)*math.sin((y+.5)*math.pi)
            p.append([(rx+ripple)*math.cos(a),y,(rz+ripple)*math.sin(a)])
    for j in range(len(rings)-1):
        for i in range(n):
            a=j*n+i;b=j*n+(i+1)%n;c=(j+1)*n+(i+1)%n;d=(j+1)*n+i
            faces.append([a,d,c,b])
    p.extend([[0,-.5,0],[0,.5,0]])
    for i in range(n):
        faces.append([len(p)-2,i,(i+1)%n])
        faces.append([len(p)-1,(len(rings)-1)*n+(i+1)%n,(len(rings)-1)*n+i])
    write_mesh(out,np.array(p,dtype=np.float32),faces,
        lambda v:(.5+math.atan2(float(v[0]),float(v[2]))/(2*math.pi),float(.5-v[1])))

def skin(out):
    # Original, neutral synthetic complexion; the texture does not depict a real person.
    n=512;v,u=np.mgrid[0:1:complex(0,n),0:1:complex(0,n)]
    rng=np.random.default_rng(861)
    noise=rng.normal(0,2,(n,n))
    theta=(u-.5)*2*math.pi
    front=np.exp(-((u-.5)/.18)**2)
    base=np.stack([178+noise,136+noise,105+noise],axis=-1)
    def tint(mask,color):
        nonlocal base
        mask=np.clip(mask,0,1)[...,None]
        base=base*(1-mask)+np.array(color)*mask
    cheeks=(np.exp(-((u-.416)/.042)**2-((v-.55)/.085)**2)+
            np.exp(-((u-.584)/.042)**2-((v-.55)/.085)**2))*.22
    tint(cheeks,[187,126,103])
    tint(np.exp(-((u-.50)/.046)**4-((v-.665)/.022)**2)*front*.64,[123,67,56])
    for x in (.437,.563):
        tint(np.exp(-((u-x)/.033)**4-((v-.415)/.009)**2)*.8,[57,40,30])
        tint(np.exp(-((u-x)/.036)**2-((v-.47)/.023)**2)*.13,[113,82,75])
    beard=np.exp(-((u-.50)/.15)**4-((v-.74)/.075)**2)*front*.10
    tint(beard,[71,63,54])
    hairline=.205+.32*(1-np.cos(theta))/2
    hairline+=.013*np.cos(theta*2)+.005*np.sin(theta*12)
    hair=np.clip((hairline-v)/.018+.5,0,1)
    groove=5*np.sin(theta*76+v*22)+rng.normal(0,2,(n,n))
    haircolor=np.stack([35+groove,26+groove,20+groove],axis=-1)
    base=base*(1-hair[...,None])+haircolor*hair[...,None]
    Image.fromarray(np.uint8(np.clip(base,0,255)),"RGB").save(out,quality=93,subsampling=0)

if __name__=="__main__":
    p=argparse.ArgumentParser();p.add_argument("source");p.add_argument("--out",default="app/src/main/assets")
    a=p.parse_args();out=Path(a.out);(out/"driver").mkdir(parents=True,exist_ok=True);(out/"materials").mkdir(parents=True,exist_ok=True)
    head(load_source(a.source),out/"driver/head.mesh")
    shirt(out/"driver/shirt.mesh")
    skin(out/"materials/driver_skin.jpg")
