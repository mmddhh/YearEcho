"""Bake static model-space locator transforms for both game servers."""
import json
import math
from pathlib import Path


def transform(point, bone):
    pivot = bone.get('pivot', (0, 0, 0))
    xyz = [a - b for a, b in zip(point, pivot)]
    # Bedrock pivots and offsets are in model pixels. Apply local X, Y, Z, then parents.
    for axis, degrees in enumerate(bone.get('rotation', (0, 0, 0))):
        first, second = (axis + 1) % 3, (axis + 2) % 3
        # With X reflected at load, GeckoLib's (-X, -Y, Z) becomes (-X, Y, -Z) here.
        angle = math.radians(degrees if axis == 1 else -degrees)
        c, s = math.cos(angle), math.sin(angle)
        x, y = xyz[first], xyz[second]
        xyz[first], xyz[second] = x * c - y * s, x * s + y * c
    return [a + b for a, b in zip(xyz, pivot)]


def points(model):
    bones = {bone['name']: bone for bone in model['bones']}
    result = {}
    for bone in bones.values():
        for name, offset in bone.get('locators', {}).items():
            if name in result:
                raise ValueError(f'Duplicate locator {name}')
            pos = offset['offset'] if isinstance(offset, dict) else offset
            node = bone
            while node:
                pos = transform(pos, node)
                node = bones[node['parent']] if 'parent' in node else None
            result[name] = [round(value / 16, 9) for value in pos]
    return result


def numbered(locators, prefix):
    count = sum(key.startswith(prefix + '_') for key in locators)
    return [locators[f'{prefix}_{index:02d}'] for index in range(1, count + 1)]


def export(assets, check=False):
    data = {}
    for path in sorted((assets / 'geo/entity').rglob('*.geo.json')):
        model = json.loads(path.read_text(encoding='utf-8'))['minecraft:geometry'][0]
        kind = model['description']['identifier'].removeprefix('geometry.')
        if not kind.startswith(('firecracker_', 'firework_')):
            continue
        locators = points(model)
        entry = {'spark': locators['spark']}
        if 'fuse_root' in locators:
            entry['fuse_root'] = locators['fuse_root']
        if kind.startswith('firework_tube_'):
            entry['launch'] = numbered(locators, 'launch')
            if not entry['launch']:
                raise ValueError(f'Missing launch points in {path}')
        if kind == 'firecracker_chain':
            entry['burst'] = numbered(locators, 'burst')
            segments = {b['name'] for b in model['bones'] if b['name'].startswith('cracker_')}
            if not segments or segments != {f'cracker_{i+1:02d}' for i in range(len(entry['burst']))}:
                raise ValueError(f'Inconsistent chain segments in {path}')
        data[kind] = entry
    target = assets / 'firework_locators.json'
    content = json.dumps(data, indent=2) + '\n'
    if not target.exists() or target.read_text(encoding='utf-8') != content:
        if check:
            print('Locator data needs to be refreshed')
        else:
            target.write_text(content, encoding='utf-8', newline='\n')


if __name__ == '__main__':
    import sys
    export(Path(__file__).resolve().parents[4] / 'src/main/resources/assets/yearecho', '--check' in sys.argv)
