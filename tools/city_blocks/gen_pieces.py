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

DEPTH = 9  # 8 de cuerpo (z 0..7, fachada en z=7, interior z 1..6) + 1 de portal (z=8)
FACADE = DEPTH - 2
FLOOR_H = 4  # losa + 3 de alto libre

# (muro, adorno de esquinas y cornisas, base, color de la cama)
PALETTES = {
    "brick": ("bricks", "stone_bricks", "stone_bricks", "red"),
    "white": ("white_concrete", "gray_concrete", "stone_bricks", "white"),
    "sand": ("smooth_sandstone", "cut_sandstone", "sandstone", "orange"),
    "gray": ("light_gray_concrete", "stone_bricks", "stone_bricks", "blue"),
}
FLOORS = (3, 4, 5)
SHOP_PALETTES = ("brick", "sand")
BEDS = ["red", "blue", "green", "orange", "purple"]

# Comercios de barrio de la planta baja: (colores del toldo a rayas). Dentro llevan mostrador, estantes y tendero.
SHOPS = {
    "bakery": ("red", "white"),      # panadería
    "grocer": ("green", "white"),    # frutería
    "candy": ("pink", "white"),      # tienda de chuches
    "bazaar": ("orange", "yellow"),  # bazar
    "bar": ("brown", "orange"),      # bar de barrio
    "weapons": ("gray", "black"),    # armería (una por meseta; su dueño vende armas de otro mod)
}


def bed_at(v, x, y, z, color):
    """Cama con la cabeza al norte (z) y los pies hacia el sur, a la altura y."""
    v.set(x, y, z, f"{color}_bed[facing=north,part=head]")
    v.set(x, y, z + 1, f"{color}_bed[facing=north,part=foot]")


def stairwell(v, floors):
    """Escalera de dos tramos en U pegada a la pared oeste (x 1..2, z 1..6): sube de planta en planta.

    Tramo par (planta f -> f+1): carril x=1 hacia el norte, escalones en z=5..2, rellano en z=1.
    Tramo impar: carril x=2 hacia el sur, escalones en z=2..5, rellano en z=6. Devuelve las celdas de losa a vaciar.
    """
    holes = set()
    for f in range(floors - 1):
        y0 = FLOOR_H * f
        if f % 2 == 0:
            for i in range(1, 5):
                v.set(1, y0 + i, 6 - i, "stone_brick_stairs[facing=north,half=bottom]")
            holes |= {(1, y0 + 4, 3), (1, y0 + 4, 4), (1, y0 + 4, 2)}
        else:
            for i in range(1, 5):
                v.set(2, y0 + i, 1 + i, "stone_brick_stairs[facing=south,half=bottom]")
            holes |= {(2, y0 + 4, 3), (2, y0 + 4, 4), (2, y0 + 4, 5)}
    return holes


def shop_interior(v, kind, w, door_x):
    """Mostrador (z=4), estantes (z=1) y decoración del comercio. Interior en x 4..w-2, z 1..6."""
    x0, x1 = 4, w - 2
    for x in range(x0, x1):  # mostrador con hueco en x1 para que pase el tendero
        v.set(x, 1, 4, "spruce_planks")
    # pared entre el comercio y el portal del edificio
    for z in range(1, 7):
        for y in (1, 2, 3):
            v.set(3, y, z, "spruce_planks")
    if kind == "bakery":
        for x in range(x0, x1 + 1):
            v.set(x, 1, 1, "smoker[facing=south]" if x % 2 == 0 else "hay_block")
        v.set(x0, 2, 4, "cake")
        v.set(x1, 1, 2, "composter")
        v.set(x1, 1, 6, "barrel[facing=up]")
    elif kind == "grocer":
        for x in range(x0, x1 + 1):
            v.set(x, 1, 1, "barrel[facing=south]")
            v.set(x, 2, 1, ["melon", "pumpkin", "hay_block"][x % 3])
        for x in range(x0, x1, 2):
            v.set(x, 1, 6, "barrel[facing=up]")
            v.set(x, 2, 6, ["melon", "pumpkin"][x % 2])
    elif kind == "candy":
        cols = ["pink", "yellow", "lime", "light_blue", "magenta", "orange"]
        for x in range(x0, x1 + 1):
            v.set(x, 1, 1, f"{cols[x % 6]}_wool")
            v.set(x, 2, 1, f"{cols[(x + 3) % 6]}_wool")
            v.set(x, 3, 1, f"{cols[(x + 1) % 6]}_stained_glass")
        for x in range(x0, x1):
            v.set(x, 2, 4, f"{cols[x % 6]}_stained_glass")
        v.set(x1, 1, 6, "pink_wool")
        v.set(x1, 2, 6, "pink_candle[candles=3,lit=false]")
    elif kind == "bazaar":
        for x in range(x0, x1 + 1):
            v.set(x, 1, 1, ["chest[facing=south]", "barrel[facing=south]", "bookshelf"][x % 3])
            v.set(x, 2, 1, ["lantern[hanging=false]", "crafting_table", "cartography_table"][x % 3])
        for x in range(x0, x1, 2):
            v.set(x, 1, 6, "barrel[facing=up]")
        v.set(x0, 2, 4, "flower_pot")
        for x in range(x0, x1 + 1):
            v.set(x, 1, 5, "red_carpet")
    elif kind == "bar":
        for x in range(x0, x1 + 1):
            v.set(x, 1, 1, "barrel[facing=south]")
            v.set(x, 2, 1, "dark_oak_slab[type=bottom]")
        v.set(x0, 2, 4, "brewing_stand")
        for x in range(x0 + 1, x1, 2):
            v.set(x, 1, 6, "dark_oak_stairs[facing=north,half=bottom]")
    else:  # weapons
        for x in range(x0, x1 + 1):
            v.set(x, 1, 1, "dark_oak_planks")
            v.set(x, 2, 1, "iron_bars")
            v.set(x, 3, 1, "target" if x % 2 == 0 else "iron_bars")
        v.set(x0, 2, 4, "anvil[facing=north]")
        v.set(x1 - 1, 1, 3, "grindstone[face=floor,facing=north]")
        v.set(x1 - 1, 1, 2, "blast_furnace[facing=south,lit=false]")
        v.set(x0, 1, 6, "smithing_table")
        v.set(x1 - 1, 1, 6, "fletching_table")
        for x in range(x0 + 1, x1 - 1):
            v.set(x, 1, 5, "gray_carpet")


def make_building(name, w, floors, palette, shop=None, back=False):
    wall, trim, base, color = PALETTES[palette]
    h = FLOOR_H * floors + 2
    zf = FACADE
    v = g.Vox(w, h, DEPTH)
    door_x = (3 + w - 2) // 2 if shop else 3
    holes = stairwell(v, floors)

    for x in range(w):
        for z in range(0, zf + 1):
            v.set(x, 0, z, "spruce_planks")
    for k in range(1, floors + 1):
        y = FLOOR_H * k
        for x in range(w):
            for z in range(0, zf + 1):
                if (x, y, z) in holes:
                    continue
                if k < floors:
                    v.set(x, y, z, "spruce_planks")
                else:
                    on_edge = x in (0, w - 1) or z in (0, zf)
                    v.set(x, y, z, "stone_brick_slab[type=bottom]" if on_edge else "stone_bricks")
    # los escalones de los tramos vuelven a ponerse (la losa de arriba no los pisa)
    holes = stairwell(v, floors)
    for y in range(1, FLOOR_H * floors):
        band = y % FLOOR_H == 0
        for x in range(w):
            for z in range(0, zf + 1):
                if not (x in (0, w - 1) or z in (0, zf)):
                    continue
                corner = x in (0, w - 1) and z in (0, zf)
                if y < FLOOR_H and not corner:
                    block = base
                elif corner or band:
                    block = trim
                else:
                    block = wall
                v.set(x, y, z, block)

    # ventanas (cristal de 2 de alto): fachada y fondo cada 2 columnas; laterales solo en pisos altos
    win_xs = [x for x in range(4, w - 2) if x % 2 == 0]
    for k in range(floors):
        wy = FLOOR_H * k + 2
        for x in win_xs:
            if shop and k == 0:
                continue
            for dy in (0, 1):
                v.set(x, wy + dy, zf, "glass_pane")
                v.set(x, wy + dy, 0, "glass_pane")
        if k >= 1:
            for dy in (0, 1):
                v.set(1, wy + dy, zf, "glass_pane")  # el rellano de la escalera también tiene luz
                for z in (2, 4):
                    v.set(0, wy + dy, z, "glass_pane")
                    v.set(w - 1, wy + dy, z, "glass_pane")
    # puerta principal (y escaparate si es un comercio)
    v.set(door_x, 1, zf, "dark_oak_door[facing=south,half=lower,hinge=left]")
    v.set(door_x, 2, zf, "dark_oak_door[facing=south,half=upper,hinge=left]")
    if shop:
        c1, c2 = SHOPS[shop]
        for x in range(3, w - 1):
            v.set(x, 3, DEPTH - 1, f"{c1 if x % 2 == 0 else c2}_wool")
        v.set(3, 2, DEPTH - 1, "lantern[hanging=true]")
        v.set(w - 2, 2, DEPTH - 1, "lantern[hanging=true]")
        for x in range(4, w - 1):  # escaparate a los lados de la puerta
            if abs(x - door_x) >= 1:
                for y in (2, 3):
                    v.set(x, y, zf, "glass_pane")
                v.set(x, 1, zf, base)
        # portal del edificio (escalera de los pisos), a la izquierda del comercio
        v.set(1, 1, zf, "spruce_door[facing=south,half=lower,hinge=left]")
        v.set(1, 2, zf, "spruce_door[facing=south,half=upper,hinge=left]")
        v.set(1, 3, DEPTH - 1, "stone_brick_slab[type=bottom]")
        v.set(2, 3, DEPTH - 1, "stone_brick_slab[type=bottom]")
        v.set(1, 2, DEPTH - 1, "lantern[hanging=true]")
    else:
        v.set(door_x - 1, 2, DEPTH - 1, "lantern[hanging=true]")
        v.set(door_x + 1, 2, DEPTH - 1, "lantern[hanging=true]")
        v.set(door_x - 1, 3, DEPTH - 1, "stone_brick_slab[type=bottom]")
        v.set(door_x + 1, 3, DEPTH - 1, "stone_brick_slab[type=bottom]")
    # puerta al patio por el fondo del portal
    if back and not shop:
        v.set(3, 1, 0, "spruce_door[facing=north,half=lower,hinge=left]")
        v.set(3, 2, 0, "spruce_door[facing=north,half=upper,hinge=left]")
    # faroles por dentro y del tejado
    for k in range(floors):
        y = FLOOR_H * (k + 1) - 1
        v.set(3, y, 3, "lantern[hanging=true]")
        if w >= 10:
            v.set(w - 3, y, 5, "lantern[hanging=true]")
    ry = FLOOR_H * floors + 1
    for x in range(w):
        for z in range(0, zf + 1):
            if x in (0, w - 1) or z in (0, zf):
                v.set(x, ry, z, "stone_brick_slab[type=bottom]")
    v.set(w // 2, ry, 3, "lantern[hanging=false]")
    v.set(w // 2, ry, 5, "lantern[hanging=false]")

    beds = 0
    villagers = []  # [x, z, dy]

    def flat(y, ground):
        """Vivienda de una planta: cama(s), mesa y cofre en el lado este (ground=True: sala x 6..w-2)."""
        nonlocal beds
        x_lo = 6 if ground else 3
        bed_at(v, w - 2, y, 1, color if ground else BEDS[(y + w) % len(BEDS)])
        beds += 1
        if w - 2 - x_lo >= 2:
            bed_at(v, w - 3, y, 1, "blue")
            beds += 1
        v.set(x_lo, y, 3, "crafting_table")
        v.set(x_lo, y, 4, "chest[facing=east]")

    if shop:
        shop_interior(v, shop, w, door_x)
        villagers.append([w - 2, 3, 0])  # tendero, tras el mostrador
    else:
        # portal: pasillo x 3..4 de punta a punta (puerta de la calle -> puerta al patio), alfombra y buzones
        for z in range(1, zf):
            for x in (3, 4):
                v.set(x, 1, z, "red_carpet")
        # tabique entre el pasillo y la vivienda de la planta baja, con puerta
        for z in range(1, 7):
            for y in (1, 2, 3):
                v.set(5, y, z, "spruce_planks")
        v.set(5, 1, 5, "spruce_door[facing=west,half=lower,hinge=left]")
        v.set(5, 2, 5, "spruce_door[facing=west,half=upper,hinge=left]")
        flat(1, True)
        villagers.append([w - 2, 5, 0])
    # pisos: un piso = una vivienda con su cama, su mesa y un vecino
    for k in range(1, floors):
        y = FLOOR_H * k + 1
        flat(y, False)
        villagers.append([(3 + w - 2) // 2, 3, FLOOR_H * k])
    v.write(name)
    return dict(id=name, kind="building", w=w, d=DEPTH, h=h, frontX=door_x, beds=beds,
                villagers=villagers, singleChunk=False, shop=shop or "", back=bool(back and not shop))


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
    v.set(0, 0, 0, "spruce_log[axis=y]")
    v.set(0, 1, 0, "stone_brick_wall[up=true]")
    v.set(0, 2, 0, "spruce_fence")
    v.set(0, 3, 0, "spruce_fence")
    v.set(0, 4, 0, "shroomlight")
    v.set(0, 5, 0, "stone_brick_slab[type=bottom]")
    v.write(name)
    return dict(id=name, kind="decor", w=1, d=1, h=6, frontX=None, beds=0, villagers=[], singleChunk=False)


def make_bush(name="bush"):
    """Seto de 2x2 para las esquinas del patio."""
    v = g.Vox(2, 4, 2)
    for x in range(2):
        for z in range(2):
            v.set(x, 0, z, "podzol")
            v.set(x, 1, z, "oak_leaves[persistent=true,distance=1]")
            v.set(x, 2, z, "oak_leaves[persistent=true,distance=1]")
    v.set(0, 3, 0, "oak_leaves[persistent=true,distance=1]")
    v.set(1, 3, 1, "oak_leaves[persistent=true,distance=1]")
    v.write(name)
    return dict(id=name, kind="decor", w=2, d=2, h=4, frontX=None, beds=0, villagers=[], singleChunk=False)


def make_fountain(name="fountain"):
    """Fuente de 4x4: borde de ladrillo con losa y dos por dos de agua con un pilar de farol."""
    v = g.Vox(4, 4, 4)
    for x in range(4):
        for z in range(4):
            edge = x in (0, 3) or z in (0, 3)
            v.set(x, 0, z, "stone_bricks" if edge else "water")
            if edge:
                v.set(x, 1, z, "stone_brick_slab[type=bottom]")
    v.set(1, 1, 1, "stone_brick_wall[up=true]")
    v.set(1, 2, 1, "stone_brick_wall[up=true]")
    v.set(1, 3, 1, "lantern[hanging=false]")
    v.write(name)
    return dict(id=name, kind="decor", w=4, d=4, h=4, frontX=None, beds=0, villagers=[], singleChunk=False)


def main():
    pieces = []
    for floors in FLOORS:
        for palette in PALETTES:
            pieces.append(make_building(f"building_w8_f{floors}_{palette}", 8, floors, palette))
            pieces.append(make_building(f"building_w8_f{floors}_{palette}_patio", 8, floors, palette, back=True))
            pieces.append(make_building(f"building_w10_f{floors}_{palette}_patio", 10, floors, palette, back=True))
            pieces.append(make_building(f"building_w10_f{floors}_{palette}", 10, floors, palette))
    for w in (8, 10):
        for floors in FLOORS:
            for palette in SHOP_PALETTES:
                for shop in SHOPS:
                    pieces.append(make_building(f"shop_{shop}_w{w}_f{floors}_{palette}", w, floors, palette, shop))
    pieces.append(make_bench())
    pieces.append(make_planter())
    pieces.append(make_street_lamp())
    pieces.append(make_bush())
    pieces.append(make_fountain())
    os.makedirs(os.path.dirname(META), exist_ok=True)
    with open(META, "w") as f:
        json.dump({"style": "city_blocks", "villager_profession": g.VILLAGER_PROFESSION, "pieces": pieces}, f, indent=2)
        f.write("\n")
    print("piezas:", len(pieces))


if __name__ == "__main__":
    main()
