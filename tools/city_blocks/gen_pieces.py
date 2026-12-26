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

DEPTH = 10  # 9 de cuerpo (z 0..8, fachada en z=8) + 1 de portal (z=9)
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
SHOP_FLOORS = (3, 4)
SHOP_PALETTES = ("brick", "sand")
BEDS = ["red", "blue", "green", "orange", "purple"]

# Comercios típicos de la planta baja: (color del toldo a rayas, ...). Dentro llevan mostrador y su decoración.
SHOPS = {
    "bakery": ("red", "white"),
    "grocer": ("green", "white"),
    "bar": ("brown", "orange"),
    "clothes": ("blue", "white"),
    "tobacco": ("yellow", "black"),
}


def bed_at(v, x, y, z, color):
    """Cama con la cabeza al norte (z) y los pies hacia el sur, a la altura y."""
    v.set(x, y, z, f"{color}_bed[facing=north,part=head]")
    v.set(x, y, z + 1, f"{color}_bed[facing=north,part=foot]")


def shop_interior(v, kind, w, zf, door_x):
    """Mostrador, estanterías y decoración de un comercio en la planta baja."""
    counter_z = 5
    for x in range(3, w - 1):
        v.set(x, 1, counter_z, "spruce_planks")
        v.set(x, 2, counter_z, "spruce_slab[type=bottom]")
    if kind == "bakery":
        for x in range(2, w - 2):
            v.set(x, 1, 1, "smoker[facing=south]" if x % 2 == 0 else "hay_block")
        v.set(w - 2, 1, 2, "composter")
        v.set(4, 3, counter_z, "cake")
    elif kind == "grocer":
        for x in range(2, w - 2):
            v.set(x, 1, 1, "barrel[facing=up]")
            v.set(x, 2, 1, ["melon", "pumpkin", "hay_block"][x % 3])
        v.set(w - 2, 1, 3, "barrel[facing=up]")
    elif kind == "bar":
        for x in range(2, w - 2):
            v.set(x, 1, 1, "barrel[facing=south]")
            v.set(x, 2, 1, "dark_oak_slab[type=bottom]")
        v.set(3, 3, counter_z, "brewing_stand")
        for x in range(4, w - 3, 2):
            v.set(x, 1, 6, "dark_oak_stairs[facing=north,half=bottom]")
    elif kind == "clothes":
        colors = ["red", "blue", "yellow", "lime", "white", "pink"]
        for x in range(2, w - 2):
            v.set(x, 1, 1, f"{colors[x % len(colors)]}_wool")
            v.set(x, 2, 1, f"{colors[(x + 2) % len(colors)]}_wool")
        v.set(w - 2, 1, 3, "loom[facing=west]")
    else:  # tobacco
        for x in range(2, w - 2):
            v.set(x, 1, 1, "bookshelf")
            v.set(x, 2, 1, "bookshelf")
        v.set(w - 2, 1, 3, "lectern[facing=west]")
        v.set(5, 3, counter_z, "flower_pot")


def make_building(name, w, floors, palette, shop=None):
    wall, trim, base, color = PALETTES[palette]
    h = FLOOR_H * floors + 2
    v = g.Vox(w, h, DEPTH)
    door_x = w // 2
    z0, zf = 0, DEPTH - 2  # fachada en z=8; z=9 es el portal

    for x in range(w):
        for z in range(z0, zf + 1):
            v.set(x, 0, z, "spruce_planks")
    for k in range(1, floors + 1):
        y = FLOOR_H * k
        for x in range(w):
            for z in range(z0, zf + 1):
                if (x, z) == (1, 1):
                    continue  # hueco de la escalera de mano
                if k < floors:
                    v.set(x, y, z, "spruce_planks")
                else:
                    on_edge = x in (0, w - 1) or z in (z0, zf)
                    v.set(x, y, z, "stone_brick_slab[type=bottom]" if on_edge else "stone_bricks")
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
    # ventanas de 2 de alto cada 2 columnas; las de la fachada en la planta baja del comercio son un escaparate
    for k in range(floors):
        wy = FLOOR_H * k + 2
        for x in range(2, w - 2):
            if x % 2 == 0 and not (k == 0 and abs(x - door_x) <= (1 if shop else 0)):
                for dy in (0, 1):
                    v.set(x, wy + dy, zf, "glass_pane")
                    v.set(x, wy + dy, z0, "glass_pane")
        for z in range(3, zf - 1, 3):
            for dy in (0, 1):
                v.set(0, wy + dy, z, "glass_pane")
                v.set(w - 1, wy + dy, z, "glass_pane")
    if shop:
        # escaparate: la fachada de la planta baja se abre en cristal a ambos lados de la puerta
        for x in range(2, w - 2):
            if abs(x - door_x) >= 2:
                for y in (1, 2, 3):
                    v.set(x, y, zf, "glass_pane" if y != 1 else base)
    v.set(door_x, 1, zf, "dark_oak_door[facing=south,half=lower,hinge=left]")
    v.set(door_x, 2, zf, "dark_oak_door[facing=south,half=upper,hinge=left]")
    # marquesina (en los comercios, toldo a rayas de todo el ancho) con faroles
    if shop:
        c1, c2 = SHOPS[shop]
        for x in range(1, w - 1):
            v.set(x, 3, DEPTH - 1, f"{c1 if x % 2 == 0 else c2}_wool")
        v.set(1, 2, DEPTH - 1, "lantern[hanging=true]")
        v.set(w - 2, 2, DEPTH - 1, "lantern[hanging=true]")
    else:
        for dx in (-1, 0, 1):
            v.set(door_x + dx, 3, DEPTH - 1, "stone_brick_slab[type=bottom]")
        v.set(door_x - 1, 2, DEPTH - 1, "lantern[hanging=true]")
        v.set(door_x + 1, 2, DEPTH - 1, "lantern[hanging=true]")
    for y in range(1, FLOOR_H * floors + 1):
        v.set(1, y, 1, "ladder[facing=south]")
    for k in range(floors):
        y = FLOOR_H * (k + 1) - 1
        for lx in ([w // 2] if w <= 8 else [w // 3 + 1, 2 * w // 3]):
            v.set(lx, y, 4, "lantern[hanging=true]")
    ry = FLOOR_H * floors + 1
    for x in range(w):
        for z in range(z0, zf + 1):
            if x in (0, w - 1) or z in (z0, zf):
                v.set(x, ry, z, "stone_brick_slab[type=bottom]")
    v.set(w // 2, ry, 3, "lantern[hanging=false]")
    v.set(w // 2, ry, 6, "lantern[hanging=false]")

    beds = 0
    villagers = []  # [x, z, dy]
    # planta baja
    if shop:
        shop_interior(v, shop, w, zf, door_x)
        villagers.append([w // 2 + 1, 3, 0])  # el tendero, detrás del mostrador
    else:
        bed_at(v, 3, 1, 1, color)
        beds += 1
        if w >= 10:
            bed_at(v, 6, 1, 1, "blue")
            beds += 1
        v.set(w - 2, 1, 4, "crafting_table")
        v.set(w - 2, 1, 5, "chest[facing=west]")
        villagers.append([door_x, 6, 0])
    # pisos: un piso = un apartamento con su cama, su mesa y un vecino
    for k in range(1, floors):
        y = FLOOR_H * k + 1
        bed_at(v, 3, y, 1, BEDS[(k + w) % len(BEDS)])
        beds += 1
        v.set(w - 2, y, 4, "crafting_table")
        v.set(w - 2, y, 5, "chest[facing=west]")
        villagers.append([w // 2, 6, FLOOR_H * k])
    v.write(name)
    return dict(id=name, kind="building", w=w, d=DEPTH, h=h, frontX=door_x, beds=beds,
                villagers=villagers, singleChunk=False, shop=shop or "")


def make_bench(name="bench"):
    """Banco de 3x1 mirando al SUR (dos escaleras con el respaldo al norte y una losa en medio)."""
    v = g.Vox(3, 1, 1)
    v.set(0, 0, 0, "oak_stairs[facing=south,half=bottom]")
    v.set(1, 0, 0, "oak_slab[type=bottom]")
    v.set(2, 0, 0, "oak_stairs[facing=south,half=bottom]")
    v.write(name)
    return dict(id=name, kind="decor", w=3, d=1, h=1, frontX=None, beds=0, villagers=[], singleChunk=False)


def make_planter(name="planter"):
    """Arriate de 3x3 con un arbolito y flores."""
    v = g.Vox(3, 6, 3)
    for x in range(3):
        for z in range(3):
            v.set(x, 0, z, "stone_bricks" if (x, z) != (1, 1) else "podzol")
    v.set(1, 1, 1, "oak_log[axis=y]")
    v.set(1, 2, 1, "oak_log[axis=y]")
    for dx in range(3):
        for dz in range(3):
            v.set(dx, 3, dz, "oak_leaves[persistent=true,distance=1]")
    v.set(1, 4, 1, "oak_leaves[persistent=true,distance=1]")
    for (x, z) in ((0, 0), (2, 0), (0, 2), (2, 2)):
        v.set(x, 1, z, "dandelion" if (x + z) % 4 == 0 else "poppy")
    v.write(name)
    return dict(id=name, kind="decor", w=3, d=3, h=6, frontX=None, beds=0, villagers=[], singleChunk=False)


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
        for floors in SHOP_FLOORS:
            for palette in SHOP_PALETTES:
                for shop in SHOPS:
                    pieces.append(make_building(f"shop_{shop}_w{w}_f{floors}_{palette}", w, floors, palette, shop))
    pieces.append(make_bench())
    pieces.append(make_planter())
    pieces.append(make_street_lamp())
    os.makedirs(os.path.dirname(META), exist_ok=True)
    with open(META, "w") as f:
        json.dump({"style": "city_blocks", "villager_profession": g.VILLAGER_PROFESSION, "pieces": pieces}, f, indent=2)
        f.write("\n")
    print("piezas:", len(pieces))


if __name__ == "__main__":
    main()
