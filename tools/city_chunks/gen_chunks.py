#!/usr/bin/env python3
"""Genera los kits de edificio por chunk (bajo / medio / azotea) y los cuatro cuartos del patio interior.

Uso (desde la raiz del repo):  python3 -I tools/city_chunks/gen_chunks.py

Convenciones (las del BuildingResolver / editor de la rama city-config-buildings):
  * Plantillas de 16 x H x 16 colocadas encima del suelo de la meseta (y=0 es la capa de suelo del edificio, a la altura
    de los pies de quien camina por la acera).
  * Dibujadas con la fachada hacia el NORTE (z=0 es el lado de fuera, z=15 el patio). El resolutor las gira.
  * Nombres: data/trapicheocity/structure/city/pisos/<familia>_<rol>[_<variante>].nbt. La variante "esquina" es para los
    chunks de esquina; "middle_*" para los del borde que no son esquina ("pasaje" y "armeria" solo si el slot las pide).
  * El borde de la meseta lleva una acera de 3 con barandilla; el edificio queda 3 hacia dentro (en la esquina, 3 por dos
    lados, que es donde llega la escalera de la meseta).

Cada piso: dos viviendas (izquierda/derecha) y un vestibulo central con una escalera recta de dos tramos con meseta
(en U, como en un bloque de pisos de Espana): sube 2 hacia el patio, gira en la meseta y sube 2 de vuelta hacia la
calle. Cada piso son 4 de subida, asi que el medio, de 2 pisos, se repite sin costuras.
"""
import json
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(HERE, "..", "taiga_village"))
import gen_pieces as g  # noqa: E402

ROOT = os.path.abspath(os.path.join(HERE, "..", ".."))
OUT = os.path.join(ROOT, "src/main/resources/data/trapicheocity/structure/city/pisos")
VILLAGERS = os.path.join(ROOT, "src/main/resources/data/trapicheocity/city/chunks/villagers.json")
g.OUT = OUT

N = 16
H_BAJO, H_MEDIO, H_AZOTEA = 4, 8, 3
G_BAJO, G_MEDIO, G_AZOTEA = 0, 4, 4  # capa global del suelo de cada pieza (los medios y la azotea empiezan en 4 + 8k)

FAMILIES = {  # muro, adorno, base, color de cama
    "ladrillo": ("bricks", "stone_bricks", "stone_bricks", "red"),
    "arena": ("smooth_sandstone", "cut_sandstone", "sandstone", "orange"),
    "blanco": ("white_concrete", "gray_concrete", "stone_bricks", "white"),
    "gris": ("light_gray_concrete", "stone_bricks", "stone_bricks", "blue"),
}
SHOPS = {"panaderia": ("red", "white"), "fruteria": ("green", "white"), "chuches": ("pink", "white"),
         "bazar": ("orange", "yellow"), "bar": ("brown", "orange"), "armas": ("gray", "black")}
VILL = {}  # plantilla -> {"chance":..., "cells":[...]}


class Geo:
    """Huella del edificio dentro del chunk y reparto de su planta."""

    def __init__(self, corner):
        self.corner = corner
        self.x0, self.x1 = (3, 15) if corner else (0, 15)
        self.zf, self.zb = 3, 15
        self.xl = self.x0 + 4  # tabique de la vivienda izquierda
        self.xr = self.x1 - 4  # tabique de la derecha
        self.hx0, self.hx1 = self.xl + 1, self.xr - 1  # vestibulo
        self.kx = (self.hx0 + self.hx1) // 2 - 1  # columna del tramo de subida (el de vuelta va en kx + 1)
        self.kz = self.zf + 2  # primera fila del hueco de la escalera (delante queda una fila de descansillo)
        self.door_x = self.hx0 + (self.hx1 - self.hx0) // 2  # puerta del portal (en la esquina cae fuera de las escaleras)
        self.apt_l = (self.x0 + 1, self.xl - 1)
        self.apt_r = (self.xr + 1, self.x1 - 1)


def stair_holes(geo):
    """Celdas a vaciar en cada losa: todo el hueco de la escalera salvo la fila de salida (donde arranca el siguiente
    tramo de subida) y el primer escalon del tramo de vuelta."""
    a, k = geo.kx, geo.kz
    return {(a, k + 1), (a, k + 2), (a + 1, k + 2), (a + 1, k + 1)}


def stairwell(v, geo, l, gl):
    """Escalera en U de la capa relativa l (capa global gl). Tramo de subida en x=kx hacia el sur (+z), meseta al fondo
    y tramo de vuelta en x=kx+1 hacia el norte; la capa de la losa lleva el ultimo escalon (sale a la planta de arriba)."""
    a, k = geo.kx, geo.kz
    r = gl % 4
    stone = "stone_bricks"
    if r == 1:
        v.set(a, l, k, "stone_brick_stairs[facing=south,half=bottom]")
        for x, z in ((a + 1, k), (a + 1, k + 1), (a, k + 1), (a, k + 2), (a + 1, k + 2)):
            v.set(x, l, z, stone)
    elif r == 2:
        v.set(a, l, k + 1, "stone_brick_stairs[facing=south,half=bottom]")
        v.set(a, l, k + 2, stone)
        v.set(a + 1, l, k + 2, stone)
        v.set(a + 1, l, k + 1, stone)
        v.set(a + 1, l, k, stone)
    elif r == 3:
        v.set(a + 1, l, k + 1, "stone_brick_stairs[facing=north,half=bottom]")
        v.set(a + 1, l, k, stone)
    elif gl >= 4:
        v.set(a + 1, l, k, "stone_brick_stairs[facing=north,half=bottom]")


def bed(v, x, y, z, color):
    v.set(x, y, z, f"{color}_bed[facing=north,part=head]")
    v.set(x, y, z + 1, f"{color}_bed[facing=north,part=foot]")


def build_shell(v, geo, fam, gl0, layers, roof=False):
    """Muros, tabiques, losas, pilar y escalones de las capas relativas 0..layers-1 (capa global gl0+l)."""
    wall, trim, base, color = FAMILIES[fam]
    for l in range(layers):
        gl = gl0 + l
        slab = gl % 4 == 0
        holes = stair_holes(geo) if slab and gl >= 4 else set()
        for x in range(geo.x0, geo.x1 + 1):
            for z in range(geo.zf, geo.zb + 1):
                edge = x in (geo.x0, geo.x1) or z in (geo.zf, geo.zb)
                corner = x in (geo.x0, geo.x1) and z in (geo.zf, geo.zb)
                if slab:
                    if (x, z) in holes:
                        continue
                    v.set(x, l, z, "stone_bricks" if gl == 0 or roof else "spruce_planks")
                elif edge:
                    # zocalo de ladrillo en la planta baja, esquinas y cornisa (ultima capa de cada piso) con adorno
                    if gl < 4 and not corner:
                        block = base
                    elif corner or gl % 4 == 3:
                        block = trim
                    else:
                        block = wall
                    v.set(x, l, z, block)
                elif x in (geo.xl, geo.xr):
                    v.set(x, l, z, "spruce_planks")  # tabique de las viviendas
        if gl >= 1 and not (roof and l > 0):
            stairwell(v, geo, l, gl)


def window_cols(geo):
    return [geo.apt_l[0] + 1, geo.door_x, geo.apt_r[0] + 1]


def windows(v, geo, l0, skip_front=()):
    """Ventanas de 2 de alto (capas l0+2, l0+3 de la planta que empieza en l0) en fachada y fondo."""
    for x in window_cols(geo):
        for dy in (2, 3):
            if x not in skip_front:
                v.set(x, l0 + dy, geo.zf, "glass_pane")
            v.set(x, l0 + dy, geo.zb, "glass_pane")


def flat(v, geo, fam, l0, left, shop=None, shop_kind=None):
    """Vivienda de una planta (suelo en la capa l0). left: izquierda o derecha. Devuelve (x, y, z) de su vecino."""
    color = FAMILIES[fam][3]
    xa, xb = geo.apt_l if left else geo.apt_r
    wallx = geo.xl if left else geo.xr
    # puerta al vestibulo
    dz = geo.zf + 2
    v.set(wallx, l0 + 1, dz, f"oak_door[facing={'east' if left else 'west'},half=lower,hinge=left]")
    v.set(wallx, l0 + 2, dz, f"oak_door[facing={'east' if left else 'west'},half=upper,hinge=left]")
    near, far = (xa, xb) if left else (xb, xa)  # lado del tabique / de la fachada lateral
    bz = geo.zb - 2
    bed(v, far, l0 + 1, bz, color)
    bed(v, xa + 1, l0 + 1, bz, "blue")
    v.set(far, l0 + 1, geo.zf + 5, "crafting_table")
    v.set(far, l0 + 1, geo.zf + 6, f"chest[facing={'east' if left else 'west'}]")
    v.set(xa + 1, l0 + 3, geo.zf + 6, "lantern[hanging=true]")
    return (xa + 1, l0 + 1, geo.zf + 8)


def shopfill(v, geo, kind, l0, left):
    """Tienda estrecha (3 de ancho) de la planta baja con mostrador y estantes; devuelve la celda del tendero."""
    xa, xb = geo.apt_l if left else geo.apt_r
    wallx = geo.xl if left else geo.xr
    zc = geo.zf + 3
    gap = xb if left else xa  # el tendero pasa por el lado del tabique
    for x in range(xa, xb + 1):
        if x != gap:
            v.set(x, l0 + 1, zc, "spruce_planks")
    zs = geo.zb - 1  # estantes al fondo
    cols = ["pink", "yellow", "lime", "light_blue", "magenta", "orange"]
    for k, x in enumerate(range(xa, xb + 1)):
        if kind == "panaderia":
            v.set(x, l0 + 1, zs, "smoker[facing=north]" if k % 2 == 0 else "hay_block")
            if k == 0:
                v.set(x, l0 + 2, zc, "cake")
        elif kind == "fruteria":
            v.set(x, l0 + 1, zs, "barrel[facing=north]")
            v.set(x, l0 + 2, zs, ["melon", "pumpkin", "hay_block"][k % 3])
            if k != 1:
                v.set(x, l0 + 1, geo.zf + 1, "barrel[facing=up]")
        elif kind == "chuches":
            v.set(x, l0 + 1, zs, f"{cols[k % 6]}_wool")
            v.set(x, l0 + 2, zs, f"{cols[(k + 3) % 6]}_wool")
            v.set(x, l0 + 3, zs, f"{cols[(k + 1) % 6]}_stained_glass")
            if x != gap:
                v.set(x, l0 + 2, zc, f"{cols[k % 6]}_stained_glass")
        elif kind == "bazar":
            v.set(x, l0 + 1, zs, ["chest[facing=north]", "barrel[facing=north]", "bookshelf"][k % 3])
            v.set(x, l0 + 2, zs, ["lantern[hanging=false]", "crafting_table", "cartography_table"][k % 3])
            v.set(x, l0 + 1, geo.zf + 1, "red_carpet")
        elif kind == "bar":
            v.set(x, l0 + 1, zs, "barrel[facing=north]")
            v.set(x, l0 + 2, zs, "dark_oak_slab[type=bottom]")
            if k == 1:
                v.set(x, l0 + 1, geo.zf + 1, "dark_oak_stairs[facing=north,half=bottom]")
        else:  # armas
            v.set(x, l0 + 1, zs, "dark_oak_planks")
            v.set(x, l0 + 2, zs, "iron_bars")
            v.set(x, l0 + 3, zs, "target" if k % 2 == 0 else "iron_bars")
            v.set(x, l0 + 1, geo.zf + 1, "gray_carpet")
    if kind == "armas":
        v.set(gap, l0 + 1, zs - 1, "blast_furnace[facing=north,lit=false]")
        v.set(xa if left else xb, l0 + 1, zs - 2, "grindstone[face=floor,facing=north]")
        v.set(xa + 1, l0 + 2, zc, "anvil[facing=east]")
    v.set(xa + 1, l0 + 3, geo.zf + 6, "lantern[hanging=true]")
    return (gap, l0 + 1, zc + 1)


def hall(v, geo, l0, ground):
    """Vestibulo: puerta de calle (planta baja), alfombra y faroles."""
    v.set(geo.hx1, l0 + 3, geo.zf + 2, "lantern[hanging=true]")
    v.set(geo.hx1, l0 + 3, geo.zb - 2, "lantern[hanging=true]")
    if ground:
        for x in range(geo.hx0, geo.hx1 + 1):
            for z in range(geo.zf + 1, geo.zb):
                if geo.kx <= x <= geo.kx + 1 and geo.kz <= z <= geo.kz + 2:
                    continue
                v.set(x, l0 + 1, z, "red_carpet")


def frontage(v, geo, fam, shops):
    """Puerta del portal, escalon de entrada, barandilla y farolas del paseo del borde (planta baja)."""
    wall, trim, base, color = FAMILIES[fam]
    dx = geo.door_x
    v.set(dx, 1, geo.zf, "dark_oak_door[facing=north,half=lower,hinge=left]")
    v.set(dx, 2, geo.zf, "dark_oak_door[facing=north,half=upper,hinge=left]")
    v.set(dx, 0, geo.zf - 1, "stone_brick_stairs[facing=south,half=bottom]")
    v.set(dx - 1, 3, geo.zf - 1, "stone_brick_slab[type=bottom]")
    v.set(dx, 3, geo.zf - 1, "stone_brick_slab[type=bottom]")
    v.set(dx + 1, 3, geo.zf - 1, "stone_brick_slab[type=bottom]")
    v.set(dx - 1, 2, geo.zf - 1, "lantern[hanging=true]")
    v.set(dx + 1, 2, geo.zf - 1, "lantern[hanging=true]")
    for left, kind in shops:
        xa, xb = geo.apt_l if left else geo.apt_r
        sx = xa + 1
        c1, c2 = SHOPS[kind]
        for x in range(xa, xb + 1):
            v.set(x, 3, geo.zf - 1, f"{c1 if (x - xa) % 2 == 0 else c2}_wool")
            if x != sx:
                for y in (2, 3):
                    v.set(x, y, geo.zf, "glass_pane")
                v.set(x, 1, geo.zf, base)
        v.set(sx, 1, geo.zf, "dark_oak_door[facing=north,half=lower,hinge=left]")
        v.set(sx, 2, geo.zf, "dark_oak_door[facing=north,half=upper,hinge=left]")
        v.set(sx, 0, geo.zf - 1, "stone_brick_stairs[facing=south,half=bottom]")
        v.set(xa, 2, geo.zf - 1, "lantern[hanging=true]")
        v.set(xb, 2, geo.zf - 1, "lantern[hanging=true]")
    # barandilla del paseo y farolas (no sobre las escaleras de la esquina)
    xs = range(9, 16) if geo.corner else range(0, 16)
    for x in xs:
        v.set(x, 0, 0, "oak_fence")
    if geo.corner:
        for z in range(9, 16):
            v.set(0, 0, z, "oak_fence")
    lamps = [(12, 1)] + ([(1, 12)] if geo.corner else [(3, 1)])
    for lx, lz in lamps:
        for y in range(0, 3):
            v.set(lx, y, lz, "stone_brick_wall[up=true]")
        v.set(lx, 3, lz, "lantern[hanging=false]")


def passage(v, geo):
    """Pasaje al patio: en el fondo del vestibulo, una puerta doble de abeto, sencilla, que no llama la atencion."""
    for x, hinge in ((geo.door_x, "left"), (geo.door_x + 1, "right")):
        v.set(x, 1, geo.zb, f"spruce_door[facing=south,half=lower,hinge={hinge},open=false]")
        v.set(x, 2, geo.zb, f"spruce_door[facing=south,half=upper,hinge={hinge},open=false]")


def parapet(v, geo, fam):
    wall, trim, base, color = FAMILIES[fam]
    for x in range(geo.x0, geo.x1 + 1):
        for z in range(geo.zf, geo.zb + 1):
            if x in (geo.x0, geo.x1) or z in (geo.zf, geo.zb):
                v.set(x, 1, z, trim)
    v.set(geo.x0 + 2, 2, geo.zf + 2, "lantern[hanging=false]")
    v.set(geo.x1 - 2, 2, geo.zb - 2, "lantern[hanging=false]")
    v.set(geo.x1 - 2, 2, geo.zf + 2, "lantern[hanging=false]")


def add_vill(name, cell, chance=1.0, profession=None):
    ent = VILL.setdefault(f"city/pisos/{name}", {"chance": chance, "cells": []})
    ent["chance"] = min(ent["chance"], chance)
    ent["cells"].append(list(cell) + ([profession] if profession else []))


def make_bajo(fam, variant, corner=False, left_shop=None, right_shop=None, passage_on=False):
    geo = Geo(corner)
    name = f"{fam}_bajo_{variant}"
    v = g.Vox(N, H_BAJO, N)
    build_shell(v, geo, fam, G_BAJO, H_BAJO)
    hall(v, geo, 0, True)
    shops = []
    vill = []
    for left, kind in ((True, left_shop), (False, right_shop)):
        if kind:
            shops.append((left, kind))
            cell = shopfill(v, geo, kind, 0, left)
            vill.append(cell + ((("minecraft:weaponsmith",) if kind == "armas" else ())))
        else:
            vill.append(flat(v, geo, fam, 0, left))
    windows(v, geo, 0, skip_front={geo.door_x} | {geo.apt_l[0] + 1 if left_shop else -9, geo.apt_r[0] + 1 if right_shop else -9})
    for left, kind in ((True, left_shop), (False, right_shop)):
        if not kind:
            continue
        # el tabique con el vestibulo de una tienda no lleva puerta
        wallx = geo.xl if left else geo.xr
        for y in (1, 2):
            v.set(wallx, y, geo.zf + 2, "spruce_planks")
    frontage(v, geo, fam, shops)
    if passage_on:
        passage(v, geo)
    v.write(name)
    for c in vill:
        add_vill(name, c[:3], 1.0, c[3] if len(c) > 3 else None)
    return name


def make_medio(fam, variant, corner=False):
    geo = Geo(corner)
    name = f"{fam}_medio_{variant}"
    v = g.Vox(N, H_MEDIO, N)
    build_shell(v, geo, fam, G_MEDIO, H_MEDIO)
    for l0 in (0, 4):
        hall(v, geo, l0, False)
        for left in (True, False):
            cell = flat(v, geo, fam, l0, left)
            add_vill(name, cell, 0.65)
        windows(v, geo, l0)
    v.write(name)
    return name


def make_azotea(fam, variant, corner=False):
    geo = Geo(corner)
    name = f"{fam}_azotea_{variant}"
    v = g.Vox(N, H_AZOTEA, N)
    build_shell(v, geo, fam, G_AZOTEA, 1, roof=True)
    parapet(v, geo, fam)
    v.write(name)
    return name


def make_patio():
    """Patio de 32x32 (cuatro chunks) cortado en cuartos: suelo, fuente central, caminos, jardines, bancos y farolas."""
    H = 8
    S = 32
    can = {}

    def put(x, y, z, b):
        can[(x, y, z)] = b

    c = 15.5
    for x in range(S):
        for z in range(S):
            put(x, 0, z, "cobblestone" if (x + z) % 7 else "stone_bricks")
    # anillo-camino de ladrillo (2 de ancho) y brazos hasta los muros (alineados con los pasajes: 7-8 y 23-24)
    for x in range(S):
        for z in range(S):
            ring = (7 <= x <= 24 and 7 <= z <= 24) and not (9 <= x <= 22 and 9 <= z <= 22)
            spoke = (7 <= x <= 8 and (z < 7 or z > 24)) or (23 <= x <= 24 and (z < 7 or z > 24)) \
                or (7 <= z <= 8 and (x < 7 or x > 24)) or (23 <= z <= 24 and (x < 7 or x > 24))
            if ring or spoke:
                put(x, 0, z, "stone_bricks")
    # jardin interior del anillo y esquinas
    for x in range(S):
        for z in range(S):
            inner = 9 <= x <= 22 and 9 <= z <= 22
            corner = (x <= 6 or x >= 25) and (z <= 6 or z >= 25)
            if inner or corner:
                put(x, 0, z, "grass_block")
                if (x * 7 + z * 13) % 5 == 0:
                    put(x, 1, z, ["poppy", "dandelion", "cornflower", "azure_bluet"][(x + z) % 4])
    # fuente: piscina octogonal con pilar central
    for x in range(S):
        for z in range(S):
            dx, dz = abs(x - c), abs(z - c)
            if max(dx, dz) <= 5.5 and dx + dz <= 8:
                put(x, 0, z, "stone_bricks")
                put(x, 1, z, "stone_brick_slab[type=bottom]")
                put(x, 2, z, None)
                if max(dx, dz) <= 4.5 and dx + dz <= 7:
                    put(x, 1, z, None)
                    put(x, 0, z, "water")
    for x in (15, 16):
        for z in (15, 16):
            put(x, 0, z, "stone_bricks")
            for y in (1, 2):
                put(x, y, z, "stone_bricks")
            put(x, 3, z, "stone_brick_slab[type=bottom]")
    for x, z in ((15, 15), (16, 16)):
        put(x, 4, z, "lantern[hanging=false]")
    # arboles en las cuatro esquinas, bancos pegados a los muros
    for tx, tz in ((3, 3), (28, 3), (3, 28), (28, 28)):
        put(tx, 0, tz, "podzol")
        for y in (1, 2, 3, 4):
            put(tx, y, tz, "oak_log[axis=y]")
        for dx in range(-2, 3):
            for dz in range(-2, 3):
                for y, r in ((4, 2), (5, 2), (6, 1)):
                    if max(abs(dx), abs(dz)) <= r and not (abs(dx) == r and abs(dz) == r and y != 5):
                        if (dx, dz) != (0, 0) or y >= 5:
                            put(tx + dx, y, tz + dz, "oak_leaves[persistent=true,distance=1]")
    for bx, bz, face in ((12, 0, "north"), (19, 31, "south"), (0, 12, "west"), (31, 19, "east")):
        for k in (0, 1, 2):
            xx, zz = (bx + k, bz) if face in ("south", "north") else (bx, bz + k)
            put(xx, 1, zz, f"oak_stairs[facing={face},half=bottom]" if k != 1 else "oak_slab[type=bottom]")
    for lx, lz in ((9, 9), (22, 9), (9, 22), (22, 22), (6, 6), (25, 25), (6, 25), (25, 6)):
        for y in (1, 2, 3):
            put(lx, y, lz, "stone_brick_wall[up=true]")
        put(lx, 4, lz, "lantern[hanging=false]")
    # cuatro cuartos
    ids = {"nw": (0, 0), "ne": (16, 0), "sw": (0, 16), "se": (16, 16)}
    spots = [(8, 12), (12, 8), (23, 12), (19, 8), (8, 20), (12, 24), (24, 20), (19, 24)]
    for qn, (qx, qz) in ids.items():
        v = g.Vox(N, H, N)
        for (x, y, z), b in can.items():
            if qx <= x < qx + 16 and qz <= z < qz + 16 and b and y < H:
                v.set(x - qx, y, z - qz, b)
        name = f"patio_{qn}_bajo"
        v.write(name)
        for sx, sz in spots:
            if qx <= sx < qx + 16 and qz <= sz < qz + 16:
                add_vill(name, (sx - qx, 1, sz - qz), 1.0)


def main():
    names = []
    for fam in FAMILIES:
        names.append(make_bajo(fam, "esquina", corner=True))
        names.append(make_bajo(fam, "middle_plain"))
        names.append(make_bajo(fam, "middle_pasaje", passage_on=True))
        names.append(make_bajo(fam, "middle_tienda_panaderia", left_shop="panaderia", right_shop="fruteria"))
        names.append(make_bajo(fam, "middle_tienda_chuches", left_shop="chuches", right_shop="bazar"))
        names.append(make_bajo(fam, "middle_tienda_bar", left_shop="bar"))
        names.append(make_bajo(fam, "middle_armeria", left_shop="armas"))
        names.append(make_medio(fam, "esquina", corner=True))
        names.append(make_medio(fam, "middle"))
        names.append(make_azotea(fam, "esquina", corner=True))
        names.append(make_azotea(fam, "middle"))
    make_patio()
    os.makedirs(os.path.dirname(VILLAGERS), exist_ok=True)
    with open(VILLAGERS, "w") as f:
        json.dump(VILL, f, indent=1, sort_keys=True)
        f.write("\n")
    print("plantillas:", len(names) + 4)


if __name__ == "__main__":
    main()
