#!/usr/bin/env python3
"""Генерує палітру та 3D-моделі зброї. Запуск: python3 frontline/tools/make_models.py

Числа HOLD мають збігатися з таблицею в ClientHands.java (позиції рук і прицілу).
"""
import json
import math
import os
import random

from PIL import Image

random.seed(7)
ASSETS = os.path.join(os.path.dirname(__file__), '..', 'src', 'main', 'resources', 'assets', 'frontline')

COLORS = {
    'black': (38, 40, 45), 'gun': (78, 83, 92), 'steel': (134, 141, 152), 'wood': (146, 90, 44),
    'darkwood': (104, 62, 30), 'tan': (168, 150, 112), 'olive': (86, 101, 66), 'brass': (204, 166, 68),
    'red': (170, 40, 40), 'glass': (96, 178, 226), 'dot': (255, 50, 50), 'flash': (255, 236, 140),
    'fire': (255, 154, 36), 'white': (235, 235, 235),
}
KEYS = list(COLORS)


def palette():
    image = Image.new('RGBA', (64, 64), (0, 0, 0, 0))
    for i, key in enumerate(KEYS):
        flat = key in ('flash', 'fire', 'dot', 'white')
        for x in range(16):
            for y in range(16):
                noise = 0 if flat else random.randint(-7, 7) + (12 if y in (0, 1) else 0) - (10 if y == 15 else 0)
                color = tuple(max(0, min(255, c + noise)) for c in COLORS[key]) + (255,)
                image.putpixel((i % 4 * 16 + x, i // 4 * 16 + y), color)
    os.makedirs(os.path.join(ASSETS, 'textures', 'item'), exist_ok=True)
    image.save(os.path.join(ASSETS, 'textures', 'item', 'palette.png'))


def box(x0, x1, y0, y1, z0, z1, color, angle=None):
    i = KEYS.index(color)
    u, v = i % 4 * 4, i // 4 * 4
    faces = {f: {'uv': [u + .25, v + .25, u + 3.75, v + 3.75], 'texture': '#p'}
             for f in ('north', 'south', 'east', 'west', 'up', 'down')}
    element = {'from': [x0, y0, z0], 'to': [x1, y1, z1], 'faces': faces}
    if angle:
        element['rotation'] = {'angle': angle, 'axis': 'x', 'origin': [8, (y0 + y1) / 2, (z0 + z1) / 2]}
    return element


def B(width, y0, y1, z0, z1, color, angle=None, dx=0):
    """Брусок, центрований по X (dx зсуває вбік). Дуло дивиться в -Z."""
    return box(8 - width / 2 + dx, 8 + width / 2 + dx, y0, y1, z0, z1, color, angle)


def M(*args, **kwargs):
    """Деталь магазина: її немає в моделі під час перезарядки."""
    return dict(box_tag=True, **B(*args, **kwargs))


def sights(front_z, rear_z, base_front, base_rear, top):
    """Відкритий приціл: тонка мушка спереду та дві стійки ззаду."""
    return [B(.3, base_front, top, front_z, front_z + .6, 'black'),
            B(.14, top - .35, top + .02, front_z + .6, front_z + .66, 'white'),
            B(.5, base_rear, top + .15, rear_z, rear_z + .8, 'black', dx=-.75),
            B(.5, base_rear, top + .15, rear_z, rear_z + .8, 'black', dx=.75),
            B(2, base_rear, base_rear + .4, rear_z, rear_z + .8, 'black')]


def trigger(z, y):
    return [B(.3, y - 1.2, y, z, z + .35, 'steel', 22.5),
            B(.5, y - 1.8, y - 1.4, z - 1.2, z + 1.4, 'black'),
            B(.5, y - 1.8, y, z - 1.2, z - .8, 'black')]


MODELS = {
    'm4a1': [
        B(1.9, 8, 10.5, 3, 13.5, 'gun'), B(1.7, 7.2, 8, 3.5, 12.5, 'black'),
        B(2.3, 7.9, 10.2, -5, 3, 'black'), B(2.5, 8.5, 8.9, -4.5, -3.8, 'gun'), B(2.5, 8.5, 8.9, -2.5, -1.8, 'gun'),
        B(2.5, 8.5, 8.9, -.5, .2, 'gun'), B(2.5, 8.5, 8.9, 1.5, 2.2, 'gun'),
        B(1.1, 10.2, 10.6, -5, 13, 'black'), B(.9, 8.7, 9.6, -10.5, -5, 'steel'),
        B(1.4, 8.45, 9.85, -12, -10.5, 'black'), B(.3, 9.9, 10.2, -11.7, -10.8, 'steel'),
        B(1.1, 7.7, 8.7, -7.5, -5.5, 'black'), B(.2, 9, 10, 6, 9, 'black', dx=1.0),
        B(1.8, 10.6, 11, 12.4, 13.6, 'gun'),
        M(1.5, 3.2, 7.4, 4, 6.4, 'black', -22.5), M(1.7, 2.7, 3.4, 2.7, 5.1, 'gun', -22.5),
        B(1.5, 4.2, 8, 11, 12.8, 'black', 22.5),
        B(1.2, 8.4, 9.6, 13.5, 18, 'gun'), B(1.9, 6.6, 10, 16.5, 20.5, 'black'), B(1.9, 5.6, 6.6, 18.5, 20.5, 'black'),
        B(2.1, 5.6, 10, 20.5, 21.3, 'gun'),
    ] + sights(-4.8, 11.2, 10.2, 10.6, 12) + trigger(9.4, 8),
    'ak47': [
        B(1.9, 8, 10, 3, 13.5, 'gun'), B(1.5, 10, 10.5, 4, 12.5, 'black'), B(.2, 9, 9.6, 6, 9, 'black', dx=1.0),
        B(.5, 8.8, 9.3, 8.5, 9.5, 'steel', dx=1.2),
        B(2.3, 7.6, 9.4, -3.5, 3, 'wood'), B(1.6, 9.4, 10.4, -3.5, 3, 'darkwood'), B(2.5, 8.3, 8.7, -2, 1.5, 'darkwood'),
        B(.9, 8.6, 9.5, -9, -3.5, 'gun'), B(.8, 9.5, 10.1, -7.5, -3.5, 'black'), B(.7, 8.7, 9.4, -11.5, -9, 'black'),
        B(1.1, 8.55, 9.55, -12.6, -11.5, 'black'), B(1.1, 8.4, 10.5, -8.6, -7.6, 'black'), B(.3, 8, 8.3, -10, -3.5, 'steel'),
        M(1.5, 5.7, 8, 4.4, 7.2, 'black'), M(1.5, 3.6, 5.9, 3.5, 6.3, 'black', 22.5), M(1.5, 2.2, 3.8, 2.4, 5.2, 'black', 45),
        B(1.5, 4.2, 8, 11, 12.8, 'darkwood', 22.5),
        B(1.6, 7.6, 9.8, 13.5, 16, 'wood'), B(1.8, 6.8, 9.6, 16, 21, 'wood'), B(1.8, 6, 7.2, 18, 21, 'darkwood'),
        B(2, 6, 9.6, 21, 21.6, 'black'),
    ] + sights(-8.4, 4.4, 10.5, 10.5, 11.9) + trigger(9.4, 8),
    'mp5': [
        B(1.9, 8, 10.4, 0, 13, 'black'), B(1.2, 10.4, 10.8, 0, 12, 'gun'),
        B(2.4, 7.5, 9.4, -5, .5, 'gun'), B(2.6, 8, 8.4, -4, -.5, 'black'),
        B(.9, 8.7, 9.7, -8, -5, 'steel'), B(1.2, 8.55, 9.85, -9, -8, 'black'), B(.8, 9.7, 10.4, -7, 0, 'black'),
        B(.6, 10, 10.6, -4, -2.6, 'steel', dx=-1.1), B(.2, 9, 9.8, 5, 8, 'gun', dx=1.0),
        M(1.3, 4.8, 8, 2.2, 4, 'black', -22.5), M(1.3, 2.8, 5, 1.1, 2.9, 'black', -45),
        B(1.5, 4.2, 8, 9.2, 11, 'black', 22.5),
        B(.5, 9.2, 9.8, 13, 19, 'steel', dx=.6), B(.5, 9.2, 9.8, 13, 19, 'steel', dx=-.6), B(1.8, 6.5, 10.2, 19, 20.2, 'black'),
    ] + sights(-6.8, 10.6, 10.4, 10.8, 12.1) + trigger(7.4, 8),
    'm1911': [
        B(1.8, 9.2, 11.2, 2, 13, 'steel'), B(1.6, 8.2, 9.2, 3, 12.6, 'gun'), B(.9, 9.7, 10.6, 1, 2, 'black'),
        B(.2, 9.8, 10.8, 5, 8, 'black', dx=.92), B(.2, 9.6, 11, 9.5, 9.9, 'gun', dx=.92), B(.2, 9.6, 11, 10.5, 10.9, 'gun', dx=.92),
        B(.2, 9.6, 11, 11.5, 11.9, 'gun', dx=.92), B(.2, 9.6, 11, 9.5, 9.9, 'gun', dx=-.92),
        B(.2, 9.6, 11, 10.5, 10.9, 'gun', dx=-.92), B(.2, 9.6, 11, 11.5, 11.9, 'gun', dx=-.92),
        B(.5, 10, 11.4, 13, 13.8, 'black', 22.5),
        B(1.7, 4, 8.6, 9.4, 12, 'darkwood', 22.5), B(1.9, 4.8, 7.6, 9.8, 11.6, 'wood', 22.5), M(1.9, 3.2, 4.2, 10.4, 13.2, 'black'),
    ] + sights(2.2, 12, 11.2, 11.2, 11.9) + trigger(7.6, 8.4),
    'm870': [
        B(1.9, 8, 10.4, 3, 12, 'gun'), B(.2, 8.8, 9.8, 5, 9, 'black', dx=1.0),
        B(1.1, 9.2, 10.3, -12, 3, 'black'), B(1.3, 9.1, 10.4, -12.4, -11.4, 'gun'),
        B(1, 7.9, 9, -10, 3, 'steel'), B(1.2, 7.8, 9.1, -10.5, -9.8, 'black'),
        B(2.3, 7.4, 9.2, -7, -1, 'wood'), B(2.5, 7.8, 8.2, -6.4, -5.4, 'darkwood'), B(2.5, 7.8, 8.2, -4.6, -3.6, 'darkwood'),
        B(2.5, 7.8, 8.2, -2.8, -1.8, 'darkwood'),
        B(1.4, 6.2, 8.4, 10, 13.2, 'darkwood', 22.5), B(1.8, 6.6, 9.6, 12.5, 16, 'wood'), B(1.9, 6, 9.4, 16, 21, 'wood'),
        B(2.1, 6, 9.4, 21, 21.8, 'black'),
        B(.5, 8.4, 9, 6, 7, 'brass', dx=1.1),
    ] + sights(-11.4, 10.6, 10.3, 10.4, 11.3) + trigger(9.6, 8),
    'awm': [
        B(2.1, 7.4, 9.6, -2, 14, 'olive'), B(2.3, 7.4, 8.8, -7, -2, 'olive'), B(1.4, 9.6, 10.2, 2, 13, 'gun'),
        B(.9, 8.8, 9.7, -15, 2, 'black'), B(1.5, 8.5, 10, -16, -13.8, 'black'), B(.3, 9.9, 10.2, -15.6, -14.4, 'steel'),
        B(1.7, 11, 12.8, 2, 11, 'black'), B(2.5, 10.7, 13.1, -.5, 2, 'black'), B(2.4, 10.8, 13, 11, 13, 'black'),
        B(1.9, 11.1, 12.7, -.7, -.5, 'glass'), B(1.8, 11.2, 12.6, 13, 13.2, 'glass'),
        B(.9, 12.8, 13.6, 5.5, 7, 'gun'), B(.8, 11.4, 12.4, 5.5, 7, 'gun', dx=1.2),
        B(.8, 10, 11, 3, 4, 'gun'), B(.8, 10, 11, 9, 10, 'gun'),
        B(.5, 8.8, 9.4, 10, 11, 'steel', dx=1.4), B(.8, 8.2, 9, 9.8, 11.2, 'black', dx=2),
        M(1.4, 5.6, 7.4, 4, 7, 'black'), B(1.6, 4.2, 8, 11, 12.8, 'olive', 22.5),
        B(1.8, 6.2, 9.8, 14, 17, 'olive'), B(2.2, 5.6, 9.6, 17, 22, 'olive'), B(1.6, 9.6, 10.4, 15, 20, 'black'),
        B(2.4, 5.6, 9.6, 22, 22.8, 'black'),
        B(.45, 3, 7.4, -5.5, -4.5, 'steel', 22.5, dx=-.9), B(.45, 3, 7.4, -5.5, -4.5, 'steel', 22.5, dx=.9),
    ] + trigger(9.2, 7.8),
}

# gui: масштаб іконки рахується з розмірів; third: масштаб у руках; muzzle: (y, z) дула
HOLD = {
    'm4a1': {'first': (-3, 3, -2), 'grip': (8, 6, 11.8), 'third': .6, 'muzzle': (9.15, -12)},
    'ak47': {'first': (-3, 3, -2), 'grip': (8, 6, 11.8), 'third': .6, 'muzzle': (9.05, -12.6)},
    'mp5': {'first': (-3, 3, -2.5), 'grip': (8, 6, 10), 'third': .65, 'muzzle': (9.2, -9)},
    'm1911': {'first': (-3, 3, -4.5), 'grip': (8, 6, 10.8), 'third': .7, 'muzzle': (10.15, 1)},
    'm870': {'first': (-3, 3, -2), 'grip': (8, 7, 11.8), 'third': .6, 'muzzle': (9.75, -12.4)},
    'awm': {'first': (-3, 3, -1.5), 'grip': (8, 6, 11.8), 'third': .55, 'muzzle': (9.25, -16)},
}


def rotate_gui(vector, tilt):
    """Вид збоку з нахилом: дуло вправо-вгору. Відповідає rotation [90, tilt-90, 90]."""
    x, y, z = vector
    x, z = -z, x
    t = math.radians(tilt)
    return (x * math.cos(t) - y * math.sin(t), x * math.sin(t) + y * math.cos(t), z)


def gui_transform(elements, tilt=35):
    points = [(x, y, z) for e in elements for x in (e['from'][0], e['to'][0])
              for y in (e['from'][1], e['to'][1]) for z in (e['from'][2], e['to'][2])]
    projected = [rotate_gui((x - 8, y - 8, z - 8), tilt) for x, y, z in points]
    xs, ys = [p[0] for p in projected], [p[1] for p in projected]
    scale = round(15.5 / max(max(xs) - min(xs), max(ys) - min(ys)), 3)
    shift = [round(-scale * (max(xs) + min(xs)) / 2, 2), round(-scale * (max(ys) + min(ys)) / 2, 2), 0]
    return {'rotation': [90, tilt - 90, 90], 'translation': shift, 'scale': [scale] * 3}


def display(name, elements):
    hold = HOLD[name]
    scale = hold['third']
    third = {'rotation': [0, 0, 0], 'scale': [scale] * 3,
             'translation': [round(-scale * (c - 8), 2) for c in hold['grip']]}
    first = {'rotation': [0, 0, 0], 'translation': list(hold['first']), 'scale': [.7] * 3}
    gui = gui_transform(elements)
    return {'thirdperson_righthand': third, 'thirdperson_lefthand': third,
            'firstperson_righthand': first, 'firstperson_lefthand': first,
            'gui': gui, 'fixed': gui,
            'ground': {'rotation': [0, 0, 0], 'translation': [0, 3, 0], 'scale': [.45] * 3}}


def flash(name):
    y, z = HOLD[name]['muzzle']
    far = max(-16, z - 4)
    near = max(-15.5, z)
    return [B(1.1, y - .55, y + .55, far, near, 'flash'),
            B(3.4, y - .2, y + .2, max(-16, near - 1.6), near, 'fire'),
            B(.4, y - 1.6, y + 1.6, max(-16, near - 1.6), near, 'fire'),
            B(2, y - 1, y + 1, max(-16, near - .5), near, 'flash')]


def write(path, data):
    if 'elements' in data:
        data = dict(data, elements=[{k: v for k, v in e.items() if k != 'box_tag'} for e in data['elements']])
    full = os.path.join(ASSETS, path)
    os.makedirs(os.path.dirname(full), exist_ok=True)
    with open(full, 'w') as file:
        json.dump(data, file, separators=(',', ':'))


def model(name, elements, transforms, overrides=None):
    data = {'textures': {'p': 'frontline:item/palette', 'particle': 'frontline:item/palette'},
            'gui_light': 'front', 'elements': elements, 'display': transforms}
    if overrides:
        data['overrides'] = overrides
    write(f'models/item/{name}.json', data)


def main():
    palette()
    for name, elements in MODELS.items():
        transforms = display(name, elements)
        muzzle_y, muzzle_z = HOLD[name]['muzzle']
        end = max(-16, muzzle_z - 6)
        silencer = [B(1.8, muzzle_y - .9, muzzle_y + .9, end, max(end + 6, muzzle_z), 'black'),
                    B(2, muzzle_y - 1, muzzle_y + 1, end + 1, end + 1.6, 'gun')]
        bare = [e for e in elements if 'box_tag' not in e]
        # пізніший запис має пріоритет
        overrides = [{'predicate': {'frontline:firing': 1}, 'model': f'frontline:item/{name}_flash'}]
        if len(bare) < len(elements):
            overrides.append({'predicate': {'frontline:nomag': 1}, 'model': f'frontline:item/{name}_nomag'})
        overrides.append({'predicate': {'frontline:suppressed': 1}, 'model': f'frontline:item/{name}_suppressed'})
        if len(bare) < len(elements):
            overrides.append({'predicate': {'frontline:suppressed': 1, 'frontline:nomag': 1},
                              'model': f'frontline:item/{name}_suppressed_nomag'})
            model(name + '_nomag', bare, transforms)
            model(name + '_suppressed_nomag', bare + silencer, transforms)
        model(name, elements, transforms, overrides)
        model(name + '_flash', elements + flash(name), transforms)
        model(name + '_suppressed', elements + silencer, transforms)
    grenade = [B(3.6, 5, 10, 6.2, 9.8, 'olive'), B(4, 6.6, 7.4, 6, 10, 'olive'), B(2, 10, 11.4, 7, 9, 'gun'),
               B(.6, 8, 11.8, 9, 9.8, 'steel'), B(1.4, 11.4, 12.2, 6.4, 7.4, 'brass')]
    side = {'rotation': [30, 45, 0], 'translation': [0, 0, 0], 'scale': [1.5] * 3}
    model('grenade', grenade, {
        'gui': side, 'fixed': side,
        'thirdperson_righthand': {'rotation': [0, 0, 0], 'translation': [0, 1, 0], 'scale': [.6] * 3},
        'firstperson_righthand': {'rotation': [0, 0, 0], 'translation': [0, 2, 0], 'scale': [.7] * 3},
        'ground': {'rotation': [0, 0, 0], 'translation': [0, 2, 0], 'scale': [.5] * 3}})


if __name__ == '__main__':
    main()
