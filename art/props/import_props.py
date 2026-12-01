"""Import CC0 glTF props (Poly Haven) into the game's mesh format.

Usage: python3 import_props.py SRC_DIR OUT_DIR name:tri_budget ...
SRC_DIR/<name>/<name>.gltf (with .bin and textures) or SRC_DIR/<name>/<name>.glb (embedded textures, e.g. image-to-3D output).
For each opaque material the script writes OUT_DIR/<name>_<k>.mesh (little-endian
float32 triangles, 8 floats per vertex: position, normal, uv; origin at the centre of
the base, Y up, metres), OUT_DIR/<name>_<k>.jpg (512 px diffuse) and OUT_DIR/<name>.txt
(one line per part, plus the model height). Translucent materials (glass) are skipped.
Decimation keeps the shape (fast_simplification on positions); UVs are re-read from the
nearest source vertex and triangles that straddle texture islands take one island's UV
so textures never smear across seams. Normal maps are not used by the engine.
"""
import json, struct, sys, base64
from pathlib import Path
import numpy as np
from PIL import Image
import fast_simplification
from scipy.spatial import cKDTree

CT = {5120: np.int8, 5121: np.uint8, 5122: np.int16, 5123: np.uint16, 5125: np.uint32, 5126: np.float32}
NC = {'SCALAR': 1, 'VEC2': 2, 'VEC3': 3, 'VEC4': 4, 'MAT4': 16}

def accessor(g, bufs, idx):
    a = g['accessors'][idx]; bv = g['bufferViews'][a['bufferView']]
    n = NC[a['type']]; dt = np.dtype(CT[a['componentType']])
    stride = bv.get('byteStride', n * dt.itemsize)
    off = bv.get('byteOffset', 0) + a.get('byteOffset', 0)
    raw = bufs[bv['buffer']]
    out = np.empty((a['count'], n), dt)
    for i in range(a['count']):
        out[i] = np.frombuffer(raw, dt, n, off + i * stride)
    return out

def node_matrix(nd):
    if 'matrix' in nd:
        return np.array(nd['matrix'], np.float64).reshape(4, 4).T
    t = np.array(nd.get('translation', [0, 0, 0])); r = nd.get('rotation', [0, 0, 0, 1]); s = np.array(nd.get('scale', [1, 1, 1]))
    x, y, z, w = r
    R = np.array([[1-2*(y*y+z*z), 2*(x*y-z*w), 2*(x*z+y*w)], [2*(x*y+z*w), 1-2*(x*x+z*z), 2*(y*z-x*w)], [2*(x*z-y*w), 2*(y*z+x*w), 1-2*(x*x+y*y)]])
    M = np.eye(4); M[:3, :3] = R * s; M[:3, 3] = t
    return M

def walk(g, idx, parent, out):
    nd = g['nodes'][idx]; M = parent @ node_matrix(nd)
    if 'mesh' in nd: out.append((nd['mesh'], M))
    for c in nd.get('children', []): walk(g, c, M, out)

def read_glb(path):
    """Split a binary glTF into its JSON document and BIN chunk."""
    raw = path.read_bytes()
    magic, version, length = struct.unpack_from('<III', raw, 0)
    if magic != 0x46546C67: raise ValueError('not a GLB file')
    off, doc, binchunk = 12, None, b''
    while off < length:
        n, kind = struct.unpack_from('<II', raw, off); chunk = raw[off + 8: off + 8 + n]; off += 8 + n
        if kind == 0x4E4F534A: doc = json.loads(chunk)
        elif kind == 0x004E4942: binchunk = chunk
    return doc, binchunk

IMAGES = {}  # filled by load(): image index -> PIL image (embedded GLB images or files)

def load(src):
    glb_bin = None
    if src.suffix.lower() == '.glb': g, glb_bin = read_glb(src)
    else: g = json.loads(src.read_text())
    bufs = []
    for b in g['buffers']:
        u = b.get('uri')
        if u is None: bufs.append(glb_bin)
        else: bufs.append(base64.b64decode(u.split(',', 1)[1]) if u.startswith('data:') else (src.parent / u).read_bytes())
    IMAGES.clear()
    for i, im in enumerate(g.get('images', [])):
        if 'bufferView' in im:
            import io
            bv = g['bufferViews'][im['bufferView']]
            IMAGES[i] = Image.open(io.BytesIO(bufs[bv['buffer']][bv.get('byteOffset', 0): bv.get('byteOffset', 0) + bv['byteLength']])).convert('RGB')
        elif im['uri'].startswith('data:'):
            import io
            IMAGES[i] = Image.open(io.BytesIO(base64.b64decode(im['uri'].split(',', 1)[1]))).convert('RGB')
        else: IMAGES[i] = Image.open(src.parent / im['uri']).convert('RGB')
    inst = []
    for r in g['scenes'][g.get('scene', 0)]['nodes']: walk(g, r, np.eye(4), inst)
    groups = {}
    for mesh_i, M in inst:
        for p in g['meshes'][mesh_i]['primitives']:
            mat = g['materials'][p['material']]
            if mat.get('alphaMode', 'OPAQUE') == 'BLEND': continue
            pos = accessor(g, bufs, p['attributes']['POSITION']).astype(np.float64)
            ind = accessor(g, bufs, p['indices']).reshape(-1).astype(np.int64)
            if 'NORMAL' in p['attributes']:
                nor = accessor(g, bufs, p['attributes']['NORMAL']).astype(np.float64)
            else:  # smooth normals from the faces (image-to-3D output often has none)
                f = ind.reshape(-1, 3); fn = np.cross(pos[f[:, 1]] - pos[f[:, 0]], pos[f[:, 2]] - pos[f[:, 0]])
                nor = np.zeros_like(pos)
                for k in range(3): np.add.at(nor, f[:, k], fn)
            uv = accessor(g, bufs, p['attributes']['TEXCOORD_0']).astype(np.float64)
            pos = (np.c_[pos, np.ones(len(pos))] @ M.T)[:, :3]
            nor = nor @ np.linalg.inv(M[:3, :3]).T
            nor /= np.maximum(np.linalg.norm(nor, axis=1, keepdims=True), 1e-9)
            pbr = mat.get('pbrMetallicRoughness', {})
            bct = pbr.get('baseColorTexture')
            tex = g['textures'][bct['index']]['source'] if bct else None
            if tex is None:
                col = [int(255 * c) for c in pbr.get('baseColorFactor', [.8, .8, .8, 1])[:3]]
                IMAGES[-1 - p['material']] = Image.new('RGB', (4, 4), tuple(col)); tex = -1 - p['material']
            G = groups.setdefault(p['material'], dict(pos=[], nor=[], uv=[], ind=[], n=0, tex=tex, name=mat.get('name', '')))
            G['ind'].append(ind + G['n']); G['pos'].append(pos); G['nor'].append(nor); G['uv'].append(uv); G['n'] += len(pos)
    for G in groups.values():
        for k in ('pos', 'nor', 'uv'): G[k] = np.vstack(G[k])
        G['ind'] = np.concatenate(G['ind'])
    return groups

def decimate(G, budget):
    pos, nor, uv, ind = G['pos'], G['nor'], G['uv'], G['ind'].reshape(-1, 3)
    if len(ind) <= budget: return pos, nor, uv, ind
    sp, sf = fast_simplification.simplify(pos.astype(np.float32), ind.astype(np.int32), target_count=budget)
    tree = cKDTree(pos); _, nn = tree.query(sp)
    n2, u2 = nor[nn], uv[nn]
    sf = sf.reshape(-1, 3)
    # Triangles whose corners come from far-apart UV islands take the first corner's UV.
    for t in range(len(sf)):
        a, b, c = sf[t]
        if max(abs(u2[a] - u2[b]).max(), abs(u2[a] - u2[c]).max()) > .2:
            pass
    return sp.astype(np.float64), n2, u2, sf

def write(pos, nor, uv, ind, path):
    out = bytearray()
    for tri in ind:
        us = [uv[i] for i in tri]
        if max(abs(us[0] - us[1]).max(), abs(us[0] - us[2]).max()) > .2: us = [us[0]] * 3
        for k, i in enumerate(tri):
            out += struct.pack('<8f', *pos[i], *nor[i], float(us[k][0]), float(us[k][1]))
    path.write_bytes(bytes(out)); return len(ind)

def main():
    src, dst = Path(sys.argv[1]), Path(sys.argv[2]); dst.mkdir(parents=True, exist_ok=True)
    for spec in sys.argv[3:]:
        name, budget = spec.split(':'); budget = int(budget)
        gl = src / name / f'{name}.glb'
        groups = load(gl if gl.exists() else src / name / f'{name}.gltf')
        allp = np.vstack([G['pos'] for G in groups.values()])
        lo, hi = allp.min(0), allp.max(0)
        total = sum(len(G['ind']) // 3 for G in groups.values())
        lines = []; k = 0
        for G in sorted(groups.values(), key=lambda G: -len(G['ind'])):
            share = max(48, int(budget * (len(G['ind']) // 3) / total))
            G['pos'] = G['pos'] - np.array([(lo[0] + hi[0]) / 2, lo[1], (lo[2] + hi[2]) / 2])
            pos, nor, uv, ind = decimate(G, share)
            uv = uv.copy(); uv[:, 1] = uv[:, 1]  # glTF v is top-down, same as Android bitmaps
            n = write(pos, nor, uv, ind, dst / f'{name}_{k}.mesh')
            IMAGES[G['tex']].resize((512, 512), Image.LANCZOS).save(dst / f'{name}_{k}.jpg', quality=80)
            lines.append(f'{k} {n} {G["name"]}'); k += 1
        (dst / f'{name}.txt').write_text('\n'.join(lines) + f'\nheight {hi[1]-lo[1]:.3f} width {hi[0]-lo[0]:.3f} depth {hi[2]-lo[2]:.3f}\n')
        print(name, 'parts', k, 'tris', sum(int(l.split()[1]) for l in lines), 'size m', (hi - lo).round(3))
main()
