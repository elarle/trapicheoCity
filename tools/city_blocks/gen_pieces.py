#!/usr/bin/env python3
"""Genera los edificios de la ciudad por bloques (estilo `city_blocks`) y su catálogo pieces.json.

Uso (desde la raíz del repo):  python3 -I tools/city_blocks/gen_pieces.py

Mismas convenciones que la villa de taiga (tools/taiga_village): x este, z sur, y=0 es la capa de suelo, la entrada
mira al SUR y la celda delante de la puerta es (frontX, d-1). Cada edificio mide d=12: 11 de cuerpo (z 0..10, con la
fachada en z=10) y una fila de portal (z=11) con marquesina y faroles. Las piezas se giran para que esa fachada mire
a la calle.
"""
import json
import os
import random
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(HERE, "..", "taiga_village"))
import gen_pieces as g  # noqa: E402  (Vox, bed, spawn_cells, make_lamp...)

ROOT = os.path.abspath(os.path.join(HERE, "..", ".."))
g.OUT = os.path.join(ROOT, "src/main/resources/data/trapicheocity/structure/city/blocks")
META = os.path.join(ROOT, "src/main/resources/data/trapicheocity/city/blocks/pieces.json")

DEPTH = 12
FLOOR_H = 4  # losa + 3 de alto libre

# (muro, adorno de esquinas y cornisas, base, color de la cama)
PALETTES = {
    "brick": ("bricks", "stone_bricks", "stone_bricks", "red"),
    "white": ("white_concrete", "gray_concrete", "stone_bricks", "white"),
    "sand": ("smooth_sandstone", "cut_sandstone", "sandstone", "orange"),
    "gray": ("light_gray_concrete", "stone_bricks", "stone_bricks", "blue"),
}
WIDTHS = (8, 10, 12)
FLOORS = (3, 4, 5)


def make_building(name, w, floors, palette):
    wall, trim, base, color = PALETTES[palette]
    h = FLOOR_H * floors + 2
    v = g.Vox(w, h, DEPTH)
    door_x = w // 2
    z0, zf = 0, DEPTH - 2  # fachada en z=10; z=11 es el portal

    # suelo de planta baja y losas de cada piso (el hueco de la escalera de mano queda en (1, z=1))
    for x in range(w):
        for z in range(z0, zf + 1):
            v.set(x, 0, z, "spruce_planks")
    for k in range(1, floors + 1):
        y = FLOOR_H * k
        for x in range(w):
            for z in range(z0, zf + 1):
                if k < floors:
                    if (x, z) == (1, 1):
                        continue
                    v.set(x, y, z, "spruce_planks")
                else:
                    if (x, z) == (1, 1):
                        continue
                    on_edge = x in (0, w - 1) or z in (z0, zf)
                    v.set(x, y, z, "stone_brick_slab[type=bottom]" if on_edge else "stone_bricks")
    # paredes
    for y in range(1, FLOOR_H * floors):
        band = y % FLOOR_H == 0
        for x in range(w):
            for z in range(z0, zf + 1):
                if not (x in (0, w - 1) or z in (z0, zf)):
                    continue
                corner = x in (0, w - 1) and z in (z0, zf)
                if y < FLOOR_H and not corner:
                    block = base
                elif corner or band:
                    block = trim
                else:
                    block = wall
                v.set(x, y, z, block)
    # ventanas: panel de cristal en el hueco de cada piso, cada 2 columnas, en las cuatro fachadas
    for k in range(floors):
        wy = FLOOR_H * k + 2
        for x in range(2, w - 2):
            if x % 2 == 0 and not (k == 0 and abs(x - door_x) <= 0):
                for dy in (0, 1):
                    v.set(x, wy + dy, zf, "glass_pane")
                    v.set(x, wy + dy, z0, "glass_pane")
        for z in range(3, zf - 2, 3):
            for dy in (0, 1):
                v.set(0, wy + dy, z, "glass_pane")
                v.set(w - 1, wy + dy, z, "glass_pane")
    # puerta y hueco libre delante (la ventana sobre la puerta se quita)
    v.set(door_x, 1, zf, "dark_oak_door[facing=south,half=lower,hinge=left]")
    v.set(door_x, 2, zf, "dark_oak_door[facing=south,half=upper,hinge=left]")
    # marquesina con dos faroles colgados junto a la puerta
    for dx in (-1, 0, 1):
        v.set(door_x + dx, 3, DEPTH - 1, "stone_brick_slab[type=bottom]")
    v.set(door_x - 1, 2, DEPTH - 1, "lantern[hanging=true]")
    v.set(door_x + 1, 2, DEPTH - 1, "lantern[hanging=true]")
    # escalera de mano hasta el tejado (pegada a la pared norte)
    for y in range(1, FLOOR_H * floors + 1):
        v.set(1, y, 1, "ladder[facing=south]")
    # farol colgado del techo de cada piso, dos por piso en los anchos
    for k in range(floors):
        y = FLOOR_H * (k + 1) - 1
        for lx in ([w // 2] if w <= 8 else [w // 3 + 1, 2 * w // 3]):
            v.set(lx, y, 5, "lantern[hanging=true]")
    # tejado plano: pretil y dos faroles de pie
    ry = FLOOR_H * floors + 1
    for x in range(w):
        for z in range(z0, zf + 1):
            if x in (0, w - 1) or z in (z0, zf):
                v.set(x, ry, z, "stone_brick_slab[type=bottom]")
    v.set(w // 2, ry, 4, "lantern[hanging=false]")
    v.set(w // 2, ry, 8, "lantern[hanging=false]")
    # planta baja: cama(s) contra la pared norte, mesa y cofre
    beds = 2 if w >= 10 else 1
    for b in range(beds):
        g.bed(v, 3 + 3 * b, 1, [color, "blue"][b], "north")
    v.set(w - 2, 1, 4, "crafting_table")
    v.set(w - 2, 1, 5, "chest[facing=west]")
    spawn = g.spawn_cells(v, 1, w - 2, 1, zf - 1, door_x, 1)
    v.write(name)
    return dict(id=name, kind="building", w=w, d=DEPTH, h=h, frontX=door_x, beds=beds,
                villagers=spawn, singleChunk=False)


def make_street_lamp(name="street_lamp"):
    v = g.Vox(1, 6, 1)
    for y in range(0, 4):
        v.set(0, y, 0, "stone_brick_wall[up=true]")
    v.set(0, 4, 0, "iron_bars")
    v.set(0, 5, 0, "lantern[hanging=false]")
    v.write(name)
    return dict(id=name, kind="decor", w=1, d=1, h=6, frontX=None, beds=0, villagers=[], singleChunk=False)


def main():
    rng = random.Random(7)
    pieces = []
    for w in WIDTHS:
        for floors in FLOORS:
            for palette in PALETTES:
                pieces.append(make_building(f"building_w{w}_f{floors}_{palette}", w, floors, palette))
    pieces.append(make_street_lamp())
    os.makedirs(os.path.dirname(META), exist_ok=True)
    with open(META, "w") as f:
        json.dump({"style": "city_blocks", "villager_profession": g.VILLAGER_PROFESSION, "pieces": pieces}, f, indent=2)
        f.write("\n")
    print("piezas:", len(pieces))


if __name__ == "__main__":
    main()
