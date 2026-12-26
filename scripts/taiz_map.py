"""Extract open road centrelines, building footprints and Mapzen terrain in central Taiz.
Data copyright OpenStreetMap contributors, ODbL 1.0. https://www.openstreetmap.org/copyright
"""
import osmium, gzip, struct, json, base64, zlib, math
ways = []
buildings = []
class Survey(osmium.SimpleHandler):
    def way(self, w):
        road = w.tags.get('highway')
        building = w.tags.get('building') or w.tags.get('historic')
        if not building and road not in ('primary','secondary','tertiary','unclassified','residential','trunk','service'): return
        pts = [(round((n.lon-44)*108200),round((n.lat-13.55)*111200)) for n in w.nodes if n.location.valid()]
        if len(pts)<2 or not any(200<x<4100 and -2200<y<3500 for x,y in pts): return
        if building and len(pts)>3:
            buildings.append([w.id,w.tags.get('name',''),w.tags.get('building:levels',''),pts])
        elif road:
            ways.append([w.id,w.tags.get('name',''),road,pts])
Survey().apply_file('yemen.osm.pbf',locations=True,idx='flex_mem')
dem=gzip.open('dem.gz','rb').read()
n=math.isqrt(len(dem)//2)
assert n==3601
grid=[[struct.unpack_from('>h',dem,2*(r*n+c))[0] for c in range(150)] for r in range(1490,1710)]
print('Taiz',len(ways),len(buildings),n)
for name,items in [('roads',ways),('buildings',buildings),('dem',grid)]:
    data=base64.b64encode(zlib.compress(json.dumps(items,ensure_ascii=False).encode(),9)).decode()
    for i in range(0,len(data),3500): print('GEODATA',name,data[i:i+3500])
