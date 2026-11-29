"""Offline glTF 2.0 interchange for original or properly licensed static body shells.

Export game .mesh to a GLB for editing in an external 3D editor. Import geometry
from a GLB containing one mesh with static TRIANGLES and POSITION/NORMAL/TEXCOORD_0.
Bake transforms and normalize the lower bodyshell before import; the game's material
system remains responsible for paint, cabin, lights and wheels. No texture maps are
silently discarded: textured imports are refused until a material pipeline is supplied.
"""
import argparse
import json
import math
import struct
from pathlib import Path

MAGIC = 0x46546C67
JSON = 0x4E4F534A
BIN = 0x004E4942


def aligned(data, pad=b'\x00'):
    return data + pad * ((-len(data)) % 4)


def mesh_to_glb(mesh):
    if not mesh or len(mesh) % 96:
        raise ValueError('Expected complete triangles in the engine mesh format')
    rows = list(struct.iter_unpack('<8f', mesh))
    if not all(math.isfinite(x) for row in rows for x in row):
        raise ValueError('Non-finite geometry')
    document = {
        'asset': {'version': '2.0', 'generator': 'Sayyarati Living Yemen'},
        'scene': 0, 'scenes': [{'nodes': [0]}], 'nodes': [{'mesh': 0}],
        'meshes': [{'primitives': [{'attributes': {'POSITION': 0, 'NORMAL': 1, 'TEXCOORD_0': 2}, 'material': 0, 'mode': 4}]}],
        'materials': [{'name': 'Editable paint', 'pbrMetallicRoughness': {'baseColorFactor': [.7,.7,.7,1], 'metallicFactor': .6, 'roughnessFactor': .31}}],
        'buffers': [{'byteLength': len(mesh)}],
        'bufferViews': [{'buffer': 0, 'byteOffset': 0, 'byteLength': len(mesh), 'byteStride': 32, 'target': 34962}],
        'accessors': [
            {'bufferView': 0, 'byteOffset': 0, 'componentType': 5126, 'count': len(rows), 'type': 'VEC3',
             'min': [min(r[i] for r in rows) for i in range(3)], 'max': [max(r[i] for r in rows) for i in range(3)]},
            {'bufferView': 0, 'byteOffset': 12, 'componentType': 5126, 'count': len(rows), 'type': 'VEC3'},
            {'bufferView': 0, 'byteOffset': 24, 'componentType': 5126, 'count': len(rows), 'type': 'VEC2'}]
    }
    meta = aligned(json.dumps(document, ensure_ascii=False, separators=(',', ':')).encode(), b' ')
    data = aligned(mesh)
    payload = struct.pack('<II', len(meta), JSON) + meta + struct.pack('<II', len(data), BIN) + data
    return struct.pack('<III', MAGIC, 2, 12+len(payload)) + payload


def glb_to_mesh(glb):
    if len(glb) < 20 or struct.unpack_from('<III',glb) != (MAGIC,2,len(glb)):
        raise ValueError('Invalid GLB 2.0 header')
    chunks = {}
    pos = 12
    while pos < len(glb):
        size, kind = struct.unpack_from('<II',glb,pos)
        pos += 8
        if size % 4 or pos+size > len(glb) or kind in chunks: raise ValueError('Invalid GLB chunk')
        chunks[kind] = glb[pos:pos+size]
        pos += size
    doc = json.loads(chunks[JSON]); data = chunks[BIN]
    if doc.get('images') or doc.get('textures') or doc.get('skins') or doc.get('animations'):
        raise ValueError('Textured or animated assets need the full material/animation pipeline')
    if len(doc['meshes']) != 1 or len(doc['nodes']) != 1 or doc['nodes'][0].get('mesh') != 0:
        raise ValueError('Export one baked static body-shell node and mesh')
    if any(k in doc['nodes'][0] for k in ('matrix','translation','rotation','scale','children')):
        raise ValueError('Bake all transforms in the editor before export')
    if len(doc['buffers'])!=1 or 'uri' in doc['buffers'][0] or doc['buffers'][0]['byteLength']>len(data):
        raise ValueError('Expected one embedded binary buffer')

    def read(index, kind, allowed):
        a=doc['accessors'][index]
        if a['type'] != kind or a['componentType'] not in allowed or a.get('sparse') or a.get('normalized'):
            raise ValueError('Unsupported accessor')
        v=doc['bufferViews'][a['bufferView']]
        if v['buffer'] != 0: raise ValueError('External buffer')
        count=a['count']; n={'SCALAR':1,'VEC2':2,'VEC3':3}[kind]
        fmt='<'+{5126:'f',5121:'B',5123:'H',5125:'I'}[a['componentType']]*n
        unit=struct.calcsize(fmt); start=v.get('byteOffset',0)+a.get('byteOffset',0); stride=v.get('byteStride',unit)
        end=start+(count-1)*stride+unit
        if count<1 or count>1_000_000 or stride<unit or start<0 or end>min(len(data),v.get('byteOffset',0)+v['byteLength']):
            raise ValueError('Accessor outside buffer bounds')
        return [struct.unpack_from(fmt,data,start+i*stride) for i in range(count)]

    out=bytearray()
    for primitive in doc['meshes'][0]['primitives']:
        if primitive.get('mode',4)!=4 or primitive.get('targets'): raise ValueError('Static triangles only')
        a=primitive['attributes']
        points=read(a['POSITION'],'VEC3',{5126}); normals=read(a['NORMAL'],'VEC3',{5126}); uv=read(a['TEXCOORD_0'],'VEC2',{5126})
        if len(points)!=len(normals) or len(points)!=len(uv): raise ValueError('Attribute counts differ')
        indices=[x[0] for x in read(primitive['indices'],'SCALAR',{5121,5123,5125})] if 'indices' in primitive else list(range(len(points)))
        if len(indices)%3 or len(indices)>1_200_000: raise ValueError('Invalid triangle count')
        for i in indices:
            if i>=len(points): raise ValueError('Out-of-range index')
            row=points[i]+normals[i]+uv[i]
            if not all(math.isfinite(x) for x in row) or any(abs(x)>.65 for x in points[i]):
                raise ValueError('Normalize the shell to the centered unit vehicle coordinates')
            length=math.sqrt(sum(x*x for x in normals[i]))
            if not .98 <= length <= 1.02: raise ValueError('Use unit normals')
            out.extend(struct.pack('<8f',*row))
    if not out: raise ValueError('Empty geometry')
    return bytes(out)


def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('operation',choices=('export','import'))
    parser.add_argument('source',type=Path);parser.add_argument('destination',type=Path)
    args=parser.parse_args()
    if args.destination.exists(): raise FileExistsError(args.destination)
    convert=mesh_to_glb if args.operation=='export' else glb_to_mesh
    args.destination.write_bytes(convert(args.source.read_bytes()))


if __name__=='__main__': main()
