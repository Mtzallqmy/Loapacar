"""Verify every playable vehicle has two independent finite authored mesh LODs."""
import csv
import hashlib
import math
import re
import struct
from pathlib import Path

root = Path(__file__).resolve().parents[1]
game = root / 'app/src/main/java/com/masalik/yemen/game/GameModels.kt'
enum = game.read_text().split('enum class VehicleId {', 1)[1].split('}', 1)[0]
ids = {word.lower() for word in re.findall(r'[A-Z][A-Z_0-9]+', enum)}
with (root/'art/fleet/shapes.csv').open() as source:
    authored = {row['id'] for row in csv.DictReader(source)}
assert ids == authored, (ids - authored, authored - ids)
digests = set()
for vehicle in sorted(ids):
    sizes = []
    for lod in ('high','low'):
        data = (root/'app/src/main/assets/fleet'/f'{vehicle}_{lod}.mesh').read_bytes()
        assert data and len(data) % 96 == 0, (vehicle,lod)
        assert all(math.isfinite(x[0]) for x in struct.iter_unpack('<f',data)), (vehicle,lod)
        digest = hashlib.sha256(data).hexdigest()
        assert digest not in digests, (vehicle,lod,'duplicate geometry')
        digests.add(digest)
        sizes.append(len(data))
    assert sizes[0] > sizes[1], vehicle
print(f'PASS: {len(ids)} vehicles, {len(digests)} distinct finite meshes')
