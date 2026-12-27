#!/usr/bin/env python3
"""Genera los kits de edificio por chunk (bajo / medio / azotea) y los cuatro cuartos del patio interior.

Uso (desde la raiz del repo):  python3 -I tools/city_chunks/gen_chunks.py

Convenciones (las del BuildingResolver / editor de la rama city-config-buildings):
  * Plantillas de 16 x H x 16 colocadas encima del suelo de la meseta (y=0 es la capa de suelo del edificio).
  * Dibujadas con la fachada hacia el NORTE (z=0 es el lado de fuera, z=15 el patio). El resolutor las gira.
  * Nombres: data/trapicheocity/structure/city/pisos/<familia>_<rol>[_<variante>].nbt. La variante "esquina" es para los
    chunks de esquina; "middle*" para los del borde que no son esquina ("pasaje" y "armeria" solo si el slot las pide).
  * z=0..3 es un paseo de 3 de ancho (z=1..3) con barandilla en z=0, a la misma altura que el suelo del edificio
    (sin escalones). El edificio empieza en z=4 (en la esquina deja ademas el hueco de la escalera de la meseta).

Planta (no esquina): vivienda izquierda (5 de ancho) | tabique | vestibulo de 3 con escalera en U | tabique | vivienda
derecha (4). En la esquina: una vivienda de 7 y el vestibulo al este. Cada piso son 4 de altura. El "bajo" son DOS pisos
(8 de alto: planta baja con tiendas o viviendas + primer piso), el "medio" son otros dos pisos y la "azotea" es el tejado
plano con farolas. Asi las farolas de la calle (7 de alto) caben enteras en la pieza baja.

Las viviendas son de 5 tipos distintos (distribucion y decoracion) y salen de 3 anchos; las tiendas tienen escaparate
con toldo y su propia puerta, y el portal va aparte. Nada de alfombras en el suelo (los aldeanos no las cruzan).

Comprobaciones (todas deben salir limpias): check_walk.py (simulador de paseo), check_light.py (luz de bloque con un modelo de
propagacion, validado contra el motor), `./gradlew runGameTest` (motor real, sin ventana ni EULA: aldeanos subiendo y bajando
por cada pila, celdas donde podria aparecer un monstruo y botin de los cofres) y, con `-Dlightdump=true`, check_light_engine.py (luz real del motor). Escalera: el pathfinding del
motor exige aire hasta 1,95 sobre el destino de cada salto en la celda de salida; por eso hay hueco tambien sobre el primer
escalon y los rellenos de los pisos altos no cuelgan sobre el descansillo. Colocar las piezas de arriba abajo (BuildingPlacer):
los faroles del ultimo piso cuelgan de la losa de la pieza de encima, que debe existir ya.
"""
import json
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(HERE, "..", "taiga_village"))
import gen_pieces as g  # noqa: E402

sys.path.insert(0, HERE)
import check_light as cl  # noqa: E402

n = g.n
ROOT = os.path.abspath(os.path.join(HERE, "..", ".."))
OUT = os.path.join(ROOT, "src/main/resources/data/trapicheocity/structure/city/pisos")
VILLAGERS = os.path.join(ROOT, "src/main/resources/data/trapicheocity/city/chunks/villagers.json")
CUSHIONS = os.path.join(ROOT, "src/main/resources/data/trapicheocity/city/chunks/cushions.json")
g.OUT = OUT

N = 16
H_BAJO, H_MEDIO, H_AZOTEA = 8, 8, 3
G_BAJO, G_MEDIO, G_AZOTEA = 0, 8, 8  # capa global del suelo de cada pieza (los medios y la azotea empiezan en 8 + 8k)

FAMILIES = {
    "ladrillo": dict(wall="bricks", trim="stone_bricks", base="stone_bricks", wood="oak", rug="cherry", c1="red", c2="white"),
    "arena": dict(wall="smooth_sandstone", trim="cut_sandstone", base="sandstone", wood="birch", rug="acacia", c1="orange", c2="yellow"),
    "blanco": dict(wall="white_concrete", trim="gray_concrete", base="stone_bricks", wood="spruce", rug="birch", c1="light_blue", c2="white"),
    "gris": dict(wall="light_gray_concrete", trim="stone_bricks", base="stone_bricks", wood="dark_oak", rug="jungle", c1="blue", c2="gray"),
}
# colores del toldo (2) y marco del escaparate
SHOPS = {"panaderia": ("red", "white", "brown_terracotta"), "fruteria": ("green", "white", "green_terracotta"),
         "chuches": ("pink", "white", "magenta_terracotta"), "bazar": ("orange", "yellow", "orange_terracotta"),
         "bar": ("brown", "orange", "dark_oak_planks"), "armas": ("gray", "black", "black_concrete")}
LOOT_FLAT = "trapicheocity:chests/piso"
LOOT_SHOP = "trapicheocity:chests/tienda"
LOOT_ARMS = "trapicheocity:chests/armeria"
OPEN = os.environ.get("TRAPI_OPEN_DOORS", "false")  # solo para pruebas visuales
VILL = {}  # plantilla -> {"chance":..., "cells":[...]}
CUSH = {}  # plantilla -> celdas de cojin [x, y (decimal, desde el origen de la plantilla), z, color, direccion]
PEND = []  # cojines de la pieza que se esta generando (se vuelcan a CUSH con el nombre al escribirla)

OPPD = {"north": "south", "south": "north", "east": "west", "west": "east"}
OPP = {"north": "south", "south": "north", "east": "west", "west": "east",
       "front": "back", "back": "front", "hall": "out", "out": "hall"}
LV = {"front": (0, -1), "back": (0, 1), "out": (1, 0), "hall": (-1, 0)}


class Vox(g.Vox):
    """Vox con datos de bloque (cofres con tabla de botin)."""

    def __init__(self, w, h, d):
        super().__init__(w, h, d)
        self.nbt = {}

    def chest(self, x, y, z, facing, table):
        self.set(x, y, z, f"chest[facing={facing},type=single,waterlogged=false]")
        self.nbt[(x, y, z)] = table

    def write(self, name):
        self.connect()
        pal, idx, blocks = [], {}, []
        for (x, y, z), (nm, pr) in sorted(self.b.items(), key=lambda kv: (kv[0][1], kv[0][2], kv[0][0])):
            key = (nm, tuple(sorted(pr.items())))
            if key not in idx:
                idx[key] = len(pal)
                e = {"id": n.s("minecraft:" + nm)}
                if pr:
                    e["properties"] = n.comp({k: n.s(v) for k, v in sorted(pr.items())})
                pal.append(n.comp(e))
            blk = {"state": n.i(idx[key]), "pos": n.lst(n.INT, [n.i(x), n.i(y), n.i(z)])}
            if (x, y, z) in self.nbt:
                blk["nbt"] = n.comp({"id": n.s("minecraft:chest"), "LootTable": n.s(self.nbt[(x, y, z)])})
            blocks.append(n.comp(blk))
        root = {
            "DataVersion": n.i(g.DATA_VERSION),
            "size": n.lst(n.INT, [n.i(self.w), n.i(self.h), n.i(self.d)]),
            "palette": n.lst(n.COMPOUND, pal),
            "blocks": n.lst(n.COMPOUND, blocks),
            "entities": n.lst(n.COMPOUND, []),
        }
        os.makedirs(OUT, exist_ok=True)
        n.write_gz(os.path.join(OUT, name + ".nbt"), root)


class Flat:
    def __init__(self, xa, xb, wall, toward):
        self.xa, self.xb, self.wall, self.toward = xa, xb, wall, toward


class Geo:
    """Huella del edificio dentro del chunk y reparto de su planta."""

    def __init__(self, corner):
        self.corner = corner
        self.zf, self.zb = 4, 15
        if corner:
            self.x0, self.x1 = 3, 15
            self.hx0, self.hx1 = 12, 14
            self.flats = [Flat(4, 10, 11, "east")]
        else:
            self.x0, self.x1 = 0, 15
            self.hx0, self.hx1 = 7, 9
            self.flats = [Flat(1, 5, 6, "east"), Flat(11, 14, 10, "west")]
        self.walls = [f.wall for f in self.flats]
        self.kx = self.hx0  # columna del tramo de subida (el de vuelta va en kx + 1)
        self.kz = self.zf + 2  # primera fila del hueco de la escalera (delante queda la fila de llegada, zf + 1)
        self.door_x = self.hx0 + 1  # puerta del portal (cae en la fila de llegada de la escalera)
        self.door_back = (self.hx0, self.hx0 + 1)  # puerta doble del pasaje al patio


def stair_holes(geo):
    """Celdas a vaciar en cada losa para dejar pasar la escalera en U."""
    a, k = geo.kx, geo.kz
    return {(a, k), (a, k + 1), (a, k + 2), (a + 1, k + 2), (a + 1, k + 1)}


def stairwell(v, geo, l, gl):
    """Escalera en U de la capa relativa l (capa global gl). Tramo de subida en x=kx hacia el sur (+z), meseta al fondo
    y tramo de vuelta en x=kx+1 hacia el norte; la capa de la losa lleva el ultimo escalon. Solo se rellena lo que no
    estorba el hueco libre de los tramos del piso de abajo. El motor (pathfinding de aldeanos, que mide lo mismo que el
    jugador y algo mas) exige, sobre cada celda desde la que se salta un escalon, aire hasta 3 por encima de los pies:
    por eso en los pisos altos (gl >= 4) se omiten el relleno bajo el descansillo (a+1, k+2) y bajo el primer escalon de
    vuelta (a+1, k+1), que quedarian justo sobre el descansillo y el tramo de vuelta del piso de abajo."""
    a, k = geo.kx, geo.kz
    r = gl % 4
    stone = "stone_bricks"
    upper = gl >= 4
    if r == 1:
        v.set(a, l, k, "stone_brick_stairs[facing=south,half=bottom]")
        for x, z in ((a, k + 1), (a, k + 2)) + (() if upper else ((a + 1, k + 2),)):
            v.set(x, l, z, stone)
    elif r == 2:
        v.set(a, l, k + 1, "stone_brick_stairs[facing=south,half=bottom]")
        v.set(a, l, k + 2, stone)
        v.set(a + 1, l, k + 2, stone)
        if not upper:
            v.set(a + 1, l, k + 1, stone)
    elif r == 3:
        v.set(a + 1, l, k + 1, "stone_brick_stairs[facing=north,half=bottom]")
        v.set(a + 1, l, k, stone)
    elif gl >= 4:
        v.set(a + 1, l, k, "stone_brick_stairs[facing=north,half=bottom]")


def build_shell(v, geo, fam, gl0, layers, roof=False):
    """Muros, tabiques, losas y escalera de las capas relativas 0..layers-1 (capa global gl0+l)."""
    p = FAMILIES[fam]
    for l in range(layers):
        gl = gl0 + l
        slab = gl % 4 == 0
        holes = stair_holes(geo) if slab and gl >= 4 else set()
        for x in range(geo.x0, geo.x1 + 1):
            for z in range(geo.zf, geo.zb + 1):
                edge = x in (geo.x0, geo.x1) or z in (geo.zf, geo.zb)
                corner = x in (geo.x0, geo.x1) and z in (geo.zf, geo.zb)
                inhall = geo.hx0 <= x <= geo.hx1 and geo.zf < z < geo.zb
                if slab:
                    if (x, z) in holes:
                        continue
                    if gl == 0 or roof:
                        block = "stone_bricks"
                    else:
                        block = "polished_andesite" if inhall else "spruce_planks"
                    v.set(x, l, z, block)
                elif edge:
                    # zocalo de piedra en la planta baja, esquinas y cornisa (ultima capa de cada piso) con adorno
                    if gl < 4 and not corner:
                        block = p["base"]
                    elif corner or gl % 4 == 3:
                        block = p["trim"]
                    else:
                        block = p["wall"]
                    v.set(x, l, z, block)
                elif x in geo.walls:
                    v.set(x, l, z, "spruce_planks")  # tabique de las viviendas
        if gl >= 1 and not (roof and l > 0):
            stairwell(v, geo, l, gl)


# ----------------------------------------------------------------------------------------------------------- viviendas
class Ctx:
    """Marco local de una vivienda: u=0 pegado al tabique del vestibulo, u crece hacia la pared exterior; w=0 junto a la
    fachada (z = zf+1), w crece hacia el patio. Las funciones de mobiliario trabajan en (u, w) y no pisan lo ocupado."""

    def __init__(self, v, geo, fl, l0, pal):
        self.v, self.geo, self.fl, self.l0, self.p = v, geo, fl, l0, pal
        self.W = fl.xb - fl.xa + 1
        self.D = geo.zb - 1 - geo.zf
        self.e = self.W - 1
        self.toward = fl.toward
        self.occ = set()
        self.res = {(0, 4), (0, 5), (0, 6), (1, 5)}  # entrada desde el vestibulo
        self.winadj = set()  # celdas pegadas a una ventana: a su altura (dy 2) solo caben cosas que dejen ver

    def X(self, u):
        return self.fl.xb - u if self.toward == "east" else self.fl.xa + u

    def Z(self, w):
        return self.geo.zf + 1 + w

    def wf(self, local):
        return {"front": "north", "back": "south", "hall": self.toward, "out": OPP[self.toward]}[local]

    def inside(self, u, w):
        return 0 <= u < self.W and 0 <= w < self.D

    def free(self, u, w):
        return self.inside(u, w) and (u, w) not in self.occ and (u, w) not in self.res

    def put(self, u, w, dy, spec, table=None):
        x, y, z = self.X(u), self.l0 + dy, self.Z(w)
        if dy == 2 and (u, w) in self.winadj and not see_through(spec):
            spec = "potted_fern"  # un barril o una estanteria tapando el cristal: se queda el mueble bajo y una maceta
        if table:
            self.v.chest(x, y, z, spec.split("[")[1].split(",")[0].split("=")[1], table)
        else:
            self.v.set(x, y, z, spec)
        if dy in (1, 2):
            self.occ.add((u, w))

    def floor(self, u, w, spec):
        self.v.set(self.X(u), self.l0, self.Z(w), spec)


SEE_THROUGH = ("potted_", "lantern", "carpet", "pressure_plate", "candle", "flower", "fern", "air")


def see_through(spec):
    return any(spec.startswith(p) or p in spec for p in SEE_THROUGH)


def stamp(c, parts):
    """Coloca un mueble (lista de (u, w, dy, spec[, tabla | "opt"])) solo si todo su hueco esta libre."""
    for part in parts:
        u, w, dy = part[:3]
        opt = len(part) > 4 and part[4] == "opt"
        if dy in (1, 2) and not opt and not c.free(u, w):
            return False
    for part in parts:
        u, w, dy, spec = part[:4]
        extra = part[4] if len(part) > 4 else None
        if extra == "opt" and dy in (1, 2) and not c.free(u, w):
            continue
        c.put(u, w, dy, spec, None if extra in (None, "opt") else extra)
    return True


def first(c, *options):
    for parts in options:
        if parts and stamp(c, parts):
            return True
    return False


def cushion(c, u, w, y, color, facing="north"):
    """Cojin (entidad de la 26.3, no un bloque): se guarda aparte en cushions.json y lo coloca BuildingCushions.
    y = altura sobre la capa del suelo de la pieza (suelo 1.0, asiento de escalera 1.5, cama 1.5625)."""
    PEND.append([c.X(u), c.l0 + y, c.Z(w), color, facing])


def flush_cush(name):
    if PEND:
        CUSH[f"city/pisos/{name}"] = {"cells": [list(x) for x in PEND]}
    PEND.clear()


def sofa(c, u, w, face, n=2):
    f = LV[face]
    back = (-f[0], -f[1])
    perp = (abs(f[1]), abs(f[0]))
    wood, c1 = c.p["wood"], c.p["c1"]
    parts = []
    for k in range(n):
        su, sw = u + perp[0] * k, w + perp[1] * k
        parts.append((su, sw, 1, f"{c1}_wool_stairs[facing={c.wf(OPP[face])},half=bottom]"))
        parts.append((su + back[0], sw + back[1], 1, f"{c1}_wool"))
        parts.append((su + back[0], sw + back[1], 2, f"{c1}_carpet", "opt"))
    for k in (-1, n):
        au, aw = u + perp[0] * k, w + perp[1] * k
        parts.append((au, aw, 1, f"{c1}_wool", "opt"))
        parts.append((au + back[0], aw + back[1], 1, f"{c1}_wool", "opt"))
    return parts


def table(c, u, w, top="potted_fern"):
    return [(u, w, 1, f"{c.p['wood']}_slab[type=top]"), (u, w, 2, top)]


def shelves(c, u, w, face, n=3):
    """Mueble de pared de 2 de alto: estantes de libros, un arcon con botin, barriles y plantas (ver referencias)."""
    f = LV[face]
    perp = (abs(f[1]), abs(f[0]))
    fw = c.wf(face)
    cells = [(f"barrel[facing={fw}]", "bookshelf"), ("chest", "potted_azalea_bush"), ("bookshelf", "bookshelf"),
             (f"barrel[facing={fw}]", "potted_cactus")]
    parts = []
    for k in range(n):
        su, sw = u + perp[0] * k, w + perp[1] * k
        low, up = cells[k % len(cells)]
        if low == "chest":
            parts.append((su, sw, 1, f"chest[facing={fw},type=single,waterlogged=false]", LOOT_FLAT))
        else:
            parts.append((su, sw, 1, low))
        parts.append((su, sw, 2, up))
    return parts


def wardrobe(c, u, w, face):
    fw = c.wf(face)
    return [(u, w, 1, f"barrel[facing={fw}]"), (u, w, 2, f"barrel[facing={fw}]")]


def lootchest(c, u, w, face, table_id=LOOT_FLAT):
    return [(u, w, 1, f"chest[facing={c.wf(face)},type=single,waterlogged=false]", table_id), (u, w, 2, "potted_poppy")]


def bed(c, u, w, head, color):
    h = LV[head]
    fw = c.wf(head)
    return [(u, w, 1, f"{color}_bed[facing={fw},part=foot]"),
            (u + h[0], w + h[1], 1, f"{color}_bed[facing={fw},part=head]")]


def nightstand(c, u, w):
    return [(u, w, 1, "barrel[facing=up]"), (u, w, 2, "lantern[hanging=false]")]


def desk(c, u, w, face, n=2):
    """Escritorio de losas (n) con farol y planta, y silla delante (face = lado de la silla)."""
    f = LV[face]
    perp = (abs(f[1]), abs(f[0]))
    parts = []
    for k in range(n):
        parts.append((u + perp[0] * k, w + perp[1] * k, 1, f"{c.p['wood']}_slab[type=top]"))
    parts.append((u, w, 2, "lantern[hanging=false]"))
    if n > 1:
        parts.append((u + perp[0], w + perp[1], 2, "potted_fern"))
    parts.append((u + f[0], w + f[1], 1, f"{c.p['wood']}_stairs[facing={c.wf(face)},half=bottom]"))
    return parts


def kitchen(c, u, w, face, n=4):
    """Encimera de n celdas con fogones, fregadero y horno; face = lado hacia el que mira el mueble."""
    f = LV[face]
    perp = (abs(f[1]), abs(f[0]))
    fw = c.wf(face)
    blocks = ["crafting_table", f"smoker[facing={fw},lit=false]", "cauldron", f"furnace[facing={fw},lit=false]",
              f"barrel[facing={fw}]"]
    parts = []
    for k in range(n):
        su, sw = u + perp[0] * k, w + perp[1] * k
        parts.append((su, sw, 1, blocks[k % len(blocks)]))
        if k % 5 == 4:
            parts.append((su, sw, 2, "potted_fern"))
    return parts


def dining(c, u, w, along):
    """Mesa de comedor (fuste de valla y placa) de 2 celdas con sillas a los lados; along = eje de la mesa."""
    f = LV[along]
    wood = c.p["wood"]
    parts = []
    for k in range(2):
        parts.append((u + f[0] * k, w + f[1] * k, 1, f"{wood}_fence"))
        parts.append((u + f[0] * k, w + f[1] * k, 2, f"{wood}_pressure_plate"))
    perp = (abs(f[1]), abs(f[0]))
    for s, dirname in ((-1, "hall" if perp == (1, 0) else "front"), (1, "out" if perp == (1, 0) else "back")):
        parts.append((u + perp[0] * s, w + perp[1] * s, 1, f"{wood}_stairs[facing={c.wf(dirname)},half=bottom]", "opt"))
    return parts


def plant(c, u, w, name="potted_fern"):
    return [(u, w, 1, name)]


def floor_lamp(c, u, w):
    return [(u, w, 1, f"{c.p['wood']}_fence"), (u, w, 2, "lantern[hanging=false]")]


def lights(c, *cells):
    for u, w in cells:
        if c.inside(u, w):
            c.v.set(c.X(u), c.l0 + 3, c.Z(w), "lantern[hanging=true]")


def rug(c, u0, w0, u1, w1):
    """Alfombra: un recuadro de otra madera en el suelo (sin bloques de alfombra: los aldeanos no los cruzan)."""
    for u in range(max(0, u0), min(c.W - 1, u1) + 1):
        for w in range(max(0, w0), min(c.D - 1, w1) + 1):
            c.floor(u, w, f"{c.p['rug']}_planks")


def partition(c, wp, door_u=1):
    """Tabique interior a lo ancho (w = wp) con una puerta."""
    wood = c.p["wood"]
    for u in range(c.W):
        for dy in (1, 2, 3):
            c.v.set(c.X(u), c.l0 + dy, c.Z(wp), f"{wood}_planks")
        c.occ.add((u, wp))
    c.v.set(c.X(door_u), c.l0 + 1, c.Z(wp), f"{wood}_door[facing=north,half=lower,hinge=left,open=false]")
    c.v.set(c.X(door_u), c.l0 + 2, c.Z(wp), f"{wood}_door[facing=north,half=upper,hinge=left,open=false]")
    c.res |= {(door_u + du, wp + dw) for du in (-1, 0, 1) for dw in (-1, 0, 1)}


# -- los cinco tipos de vivienda (distinto reparto y decoracion) --------------------------------------------------------
def flat_a(c):
    """Salon delante con sofa y biblioteca, dormitorio de 3 de fondo detras."""
    e = c.e
    partition(c, 6)
    rug(c, 1, 1, e - 1, 4)
    first(c, sofa(c, e - 1, 2, "hall", 2))
    first(c, table(c, max(1, e - 3), 2))
    first(c, shelves(c, 0, 1, "out", 3))
    first(c, plant(c, e, 5, "potted_blue_orchid"), plant(c, e - 1, 5))
    first(c, floor_lamp(c, e, 0))
    first(c, bed(c, e, 7, "back", c.p["c1"]))
    first(c, nightstand(c, e - 1, 8))
    first(c, wardrobe(c, 1, 9, "front"))
    first(c, lootchest(c, 2, 9, "front"))
    lights(c, (1, 2), (e - 1, 3), (e - 1, 8), (1, 8))


def flat_b(c):
    """Dormitorio delante (la cama bajo la ventana) y salon-comedor con cocina detras."""
    e = c.e
    partition(c, 4)
    rug(c, 1, 5, e - 1, 8)
    first(c, bed(c, e, 1, "front", c.p["c1"]))
    first(c, nightstand(c, e - 1, 0))
    first(c, wardrobe(c, 0, 1, "out"))
    first(c, lootchest(c, 0, 2, "out"))
    first(c, kitchen(c, e, 5, "hall", 4))
    first(c, dining(c, max(1, e - 2), 6, "back"))
    first(c, sofa(c, 1, 8, "front", 2), sofa(c, 1, 8, "front", 1))
    first(c, plant(c, 0, 9, "potted_cactus"))
    lights(c, (1, 1), (e - 1, 2), (1, 6), (e - 1, 8))


def flat_c(c):
    """Estudio abierto: escritorio junto a la ventana, salon en medio y zona de cama tras una libreria."""
    e = c.e
    rug(c, 1, 3, e - 1, 6)
    first(c, desk(c, 1, 0, "back", min(3, c.W - 2)))
    first(c, sofa(c, e - 1, 3, "hall", 2))
    first(c, table(c, max(1, e - 3), 3, "potted_azalea_bush"))
    for u in range(1, c.W):  # libreria divisoria con hueco junto al tabique
        stamp(c, [(u, 7, 1, "bookshelf"), (u, 7, 2, "bookshelf" if u % 2 else "potted_poppy")])
    first(c, bed(c, e, 8, "back", c.p["c1"]))
    if c.W >= 6:
        first(c, bed(c, e - 2, 8, "back", c.p["c2"]))
    first(c, nightstand(c, e - 1, 8))
    first(c, wardrobe(c, 0, 9, "out"))
    first(c, lootchest(c, 1, 9, "front"))
    first(c, plant(c, e, 5, "potted_blue_orchid"))
    lights(c, (1, 1), (e - 1, 4), (1, 8))


def flat_d(c):
    """Cocina-comedor pequena delante y salon grande con rincon de trabajo detras."""
    e = c.e
    partition(c, 3)
    rug(c, 1, 5, e - 1, 8)
    first(c, kitchen(c, e, 0, "hall", 3))
    first(c, dining(c, max(1, e - 2), 1, "back"), dining(c, 1, 0, "back"))
    first(c, shelves(c, e, 5, "hall", 3))
    first(c, sofa(c, 1, 8, "front", 2))
    first(c, table(c, 2 if e > 3 else 1, 6, "potted_poppy"))
    first(c, desk(c, e - 1, 9, "front", 1), desk(c, e, 9, "front", 1))
    first(c, bed(c, e, 7, "back", c.p["c2"]))
    first(c, lootchest(c, 0, 8, "out"))
    first(c, plant(c, 0, 9, "potted_fern"))
    lights(c, (1, 1), (e - 1, 6), (1, 8))


def flat_e(c):
    """Gran salon-comedor con barra y un dormitorio estrecho al fondo."""
    e = c.e
    partition(c, 7)
    rug(c, 1, 1, e - 1, 5)
    first(c, sofa(c, e - 1, 0, "hall", 2))
    first(c, table(c, max(1, e - 3), 1, "potted_cactus"))
    first(c, kitchen(c, e, 4, "hall", 3))
    first(c, dining(c, max(1, e - 2), 4, "back"))
    first(c, shelves(c, 0, 1, "out", 2))
    first(c, plant(c, e, 3))
    if e >= 3:
        first(c, bed(c, e - 1, 8, "out", c.p["c1"]))
    first(c, nightstand(c, e, 9))
    first(c, wardrobe(c, 1, 9, "front"))
    first(c, lootchest(c, 2, 9, "front"))
    lights(c, (1, 1), (e - 1, 2), (e - 1, 5), (1, 8))


FLAT_TYPES = [flat_a, flat_b, flat_c, flat_d, flat_e]
SHELF_BASES = ("barrel", "chest", "crafting_table", "smoker", "furnace", "cauldron", "cartography_table", "loom")


def finish_decor(c, fl):
    """Decoracion de la 26.3 sobre el mobiliario ya puesto: cojines en sofas, sillas y cabeceros, asiento bajo la ventana con
    cojin, pufs junto a la mesa y estantes de pared sobre los muebles de la pared exterior."""
    v, wood, c1, c2 = c.v, c.p["wood"], c.p["c1"], c.p["c2"]
    seats = (f"{c1}_wool_stairs", f"{wood}_stairs")
    for u in range(c.W):
        for w in range(c.D):
            b = v.b.get((c.X(u), c.l0 + 1, c.Z(w)))
            if b is None:
                continue
            if b[0] in seats and b[1].get("half") == "bottom":
                cushion(c, u, w, 1.5, c2, OPPD[b[1]["facing"]])  # el asiento mira al lado contrario al respaldo
            elif b[0].endswith("_bed") and b[1].get("part") == "head":
                cushion(c, u, w, 1.5625, b[0][:-4], b[1]["facing"])  # almohada del color de la cama
    seat_cols = []
    for col in window_cells(fl):  # asiento bajo la ventana de delante
        u = fl.xb - col if fl.toward == "east" else col - fl.xa
        x, z = c.X(u), c.Z(0)
        if c.free(u, 0) and all((x, c.l0 + dy, z) not in v.b for dy in (1, 2, 3)) and len(seat_cols) < 2:
            seat_cols.append(u)
            v.set(x, c.l0 + 1, z, f"{wood}_slab[type=bottom]")
            c.occ.add((u, 0))
            cushion(c, u, 0, 1.5, c2, "south")
    poufs = 0
    for u in range(c.W):  # pufs junto a la mesa de centro
        for w in range(c.D):
            if poufs >= 2 or not c.free(u, w) or (u, w) in c.winadj:
                continue
            for du in (-1, 1):
                nb = v.b.get((c.X(u + du), c.l0 + 1, c.Z(w)))
                if nb and nb[0].endswith("_slab") and nb[1].get("type") == "top" and (c.X(u), c.l0 + 1, c.Z(w)) not in v.b:
                    cushion(c, u, w, 1.0, (c1, c2)[poufs % 2], "south")
                    c.occ.add((u, w))
                    poufs += 1
                    break
    shelves = 0
    for w in range(1, c.D - 1):  # estantes sobre los muebles pegados a la pared exterior
        x, z = c.X(c.e), c.Z(w)
        base = v.b.get((x, c.l0 + 1, z))
        if shelves < 2 and base and base[0] in SHELF_BASES and (x, c.l0 + 2, z) not in v.b and (x, c.l0 + 3, z) not in v.b:
            v.set(x, c.l0 + 2, z, f"{wood}_shelf[facing={c.toward},powered=false,side_chain=unconnected,waterlogged=false]")
            shelves += 1


def furnish_flat(v, geo, fam, l0, fl, kind):
    """Amuebla una vivienda del tipo indicado y devuelve la celda de su aldeano (x, y, z)."""
    pal = FAMILIES[fam]
    c = Ctx(v, geo, fl, l0, pal)
    for col in window_cells(fl):  # ventanas del frente y (salvo en la esquina) del fondo
        u = fl.xb - col if fl.toward == "east" else col - fl.xa
        c.winadj.add((u, 0))
        if not geo.corner:
            c.winadj.add((u, c.D - 1))
    for u in range(c.W):
        for w in range(c.D):
            c.floor(u, w, f"{pal['wood']}_planks")
    door = f"{pal['wood']}_door[facing={fl.toward},half=%s,hinge=left,open=false]"  # puerta al vestibulo
    v.set(fl.wall, l0 + 1, geo.zf + 6, door % "lower")
    v.set(fl.wall, l0 + 2, geo.zf + 6, door % "upper")
    FLAT_TYPES[kind % len(FLAT_TYPES)](c)
    finish_decor(c, fl)
    for u, w in ((1, 3), (2, 2), (1, 2), (c.e - 1, 3), (2, 4), (1, 7), (1, 8), (c.e, 6)):
        if c.inside(u, w) and (u, w) not in c.occ and (u, w) not in c.res:
            return c.X(u), l0 + 1, c.Z(w)
    return c.X(1), l0 + 1, c.Z(0)


# --------------------------------------------------------------------------------------------------------- fachadas
def window_cells(fl):
    w = fl.xb - fl.xa + 1
    if w >= 7:
        return [fl.xa + 1, fl.xa + 2, fl.xa + 4, fl.xa + 5]
    s = fl.xa + (w - 2) // 2
    return [s, s + 1]


def facade(v, geo, fam, l0, gl, shop_flats=()):
    """Ventanas (2 de alto) del frente y del fondo; en pisos altos, contraventanas y jardineras. l0: capa del suelo."""
    p = FAMILIES[fam]
    upper = gl >= 4
    flat_cols = {x for fl in geo.flats for x in window_cells(fl)}
    for fl in geo.flats:
        cols = window_cells(fl)
        for x in cols:
            for dy in (2, 3):
                if fl not in shop_flats:
                    v.set(x, l0 + dy, geo.zf, "glass_pane")
                    if not geo.corner:  # en la esquina el fondo da al muro del edificio vecino; las tiendas tienen mostrador
                        v.set(x, l0 + dy, geo.zb, "glass_pane")
        if upper:
            groups = [cols[:2], cols[2:]] if len(cols) == 4 else [cols]
            for grp in groups:
                for x in (grp[0] - 1, grp[-1] + 1):
                    for dy in (2, 3):
                        if x not in flat_cols and geo.x0 < x < geo.x1:
                            v.set(x, l0 + dy, geo.zf - 1, f"{p['wood']}_trapdoor[facing=north,half=bottom,open=true]")
                for x in grp:
                    v.set(x, l0 + 1, geo.zf - 1, f"{p['wood']}_planks")
                    v.set(x, l0 + 2, geo.zf - 1,
                          ["potted_poppy", "potted_cornflower", "potted_azure_bluet", "potted_red_tulip"][(x + gl) % 4])
    for dy in (2, 3):  # ventana del vestibulo (pisos altos) y del fondo
        if upper:
            v.set(geo.door_x, l0 + dy, geo.zf, "glass_pane")
        if not geo.corner:
            v.set(geo.hx1, l0 + dy, geo.zb, "glass_pane")


# ----------------------------------------------------------------------------------------------------------- calle
LAMP_WOOD = "spruce"  # referencia: farolas de poste fino sobre base de tronco y muro, cabeza de rejilla luminosa y tejadillo de piedra
DIRV = {"east": (1, 0), "west": (-1, 0), "south": (0, 1), "north": (0, -1)}


def lamp_head(put, hx, hz, y, inb, roof_ok, roof_dirs):
    """Cabeza: bloque que brilla (shroomlight, nunca redstone ni farol) con trampillas de hierro abiertas alrededor (rejilla) y
    sombrerete de ladrillos de piedra: bloque encima, escaleras en escalon por los lados y losa arriba."""
    put(hx, y, hz, "shroomlight")
    for d, (dx, dz) in DIRV.items():
        if inb(hx + dx, hz + dz):
            put(hx + dx, y, hz + dz, f"iron_trapdoor[facing={d},half=bottom,open=true]")
    put(hx, y + 1, hz, "stone_bricks")
    put(hx, y + 2, hz, "stone_brick_slab[type=bottom]")
    for dx, dz in roof_dirs:
        if inb(hx + dx, hz + dz) and roof_ok(hx + dx, hz + dz):
            back = {(1, 0): "west", (-1, 0): "east", (0, 1): "north", (0, -1): "south"}[(dx, dz)]
            put(hx + dx, y + 1, hz + dz, f"stone_brick_stairs[facing={back},half=bottom]")


def street_lamp(put, x, z, y0, inb, axis="x", arms=(-1, 1), roof_ok=lambda x, z: True):
    """Farola de calle: base de tronco de abeto y muro de ladrillo, poste fino de vallas, brazo de vallas (si lo lleva) y una o
    dos cabezas luminosas encima de los extremos (arms = lados: (-1, 1) doble, (1,) o (-1,) sencilla; axis = eje del brazo).
    Con y0 = 1: tronco y0, muro y0+1, vallas y0+2..y0+3 (el brazo va a y0+3), cabeza y0+4, sombrerete y0+5 y losa y0+6 (el
    techo de la pieza baja es y=7). La cabeza descansa en el brazo y este en el poste: nada flota. roof_ok(x, z) limita los
    escalones del sombrerete (en la acera solo sobre la barandilla, para no tapar las ventanas de enfrente)."""
    w = LAMP_WOOD
    ax = (1, 0) if axis == "x" else (0, 1)
    put(x, y0, z, f"{w}_log[axis=y]")
    put(x, y0 + 1, z, "stone_brick_wall[up=true]")
    put(x, y0 + 2, z, f"{w}_fence")
    put(x, y0 + 3, z, f"{w}_fence")
    for s in arms:
        for k in (1, 2):
            px, pz = x + ax[0] * s * k, z + ax[1] * s * k
            if not inb(px, pz):
                break
            put(px, y0 + 3, pz, f"{w}_fence")  # brazo
            if k == 1:
                put(px, y0 + 2, pz, f"{w}_trapdoor[facing={'north' if axis == 'x' else 'east'},half=top,open=true]")
            else:
                lamp_head(put, px, pz, y0 + 4, inb, roof_ok, [(ax[0], ax[1]), (-ax[0], -ax[1])])
    if not arms:
        lamp_head(put, x, z, y0 + 4, inb, roof_ok, [(ax[0], ax[1]), (-ax[0], -ax[1])])


def short_lamp(put, x, z, y0, inb, roof_ok=lambda x, z: True, base_present=False):
    """Farola baja (poste de vallas + cabeza luminosa con sombrerete), para completar la luz de acera y patio."""
    w = LAMP_WOOD
    if not base_present:
        put(x, y0, z, f"{w}_fence")
    put(x, y0 + 1, z, f"{w}_fence")
    lamp_head(put, x, z, y0 + 2, inb, roof_ok, [(1, 0), (-1, 0)])


def walkway(v, geo):
    """Acera de 3 con barandilla y farolas, a la altura del suelo del edificio."""
    for x in range(10 if geo.corner else 0, 16):
        for z in range(0, geo.zf):
            v.set(x, 0, z, "stone_bricks" if (x + z) % 4 else "polished_andesite")
        v.set(x, 1, 0, "oak_fence")
    if geo.corner:
        for z in (1, 2):
            v.set(9, 0, z, "stone_brick_stairs[facing=east,half=bottom]")
        for x in range(3, 10):
            v.set(x, 0, 3, "stone_bricks")
        for z in range(9, 16):
            v.set(0, 1, z, "oak_fence")
    inb = lambda x, z: 0 <= x < 16 and 0 <= z < 16  # noqa: E731
    put = lambda x, y, z, s: v.set(x, y, z, s)  # noqa: E731
    if geo.corner:  # doble en la fachada principal, sencilla en la lateral (solo el tejadillo sobre la barandilla)
        street_lamp(put, 12, 0, 1, inb, "x", (-1, 1), lambda x, z: z == 0)
        street_lamp(put, 0, 12, 1, inb, "z", (1,), lambda x, z: x == 0)
    else:
        for lx in (3, 12):
            street_lamp(put, lx, 0, 1, inb, "x", (-1, 1), lambda x, z: z == 0)


def entrance(v, geo, fam):
    """Puerta del portal en el frente, con marquesina."""
    p = FAMILIES[fam]
    dx = geo.door_x
    v.set(dx, 1, geo.zf, "dark_oak_door[facing=north,half=lower,hinge=left,open=false]")
    v.set(dx, 2, geo.zf, "dark_oak_door[facing=north,half=upper,hinge=left,open=false]")
    for x in (dx - 1, dx + 1):
        v.set(x, 1, geo.zf, p["trim"])
        v.set(x, 2, geo.zf, p["trim"])
    v.set(dx, 3, geo.zf, p["trim"])
    for x in (dx - 1, dx, dx + 1):
        v.set(x, 3, geo.zf - 1, "stone_brick_stairs[facing=south,half=top]")


def passage(v, geo):
    """Pasaje al patio: en el fondo del vestibulo, una puerta doble de abeto con las bisagras en los lados."""
    xw, xe = geo.door_back
    for x, hinge in ((xw, "right"), (xe, "left")):  # noqa
        v.set(x, 1, geo.zb, f"spruce_door[facing=south,half=lower,hinge={hinge},open={OPEN}]")
        v.set(x, 2, geo.zb, f"spruce_door[facing=south,half=upper,hinge={hinge},open={OPEN}]")


def hall(v, geo, l0):
    """Vestibulo: faroles y plantas."""
    v.set(geo.hx1, l0 + 3, geo.zf + 2, "lantern[hanging=true]")
    v.set(geo.hx1, l0 + 3, geo.zb - 2, "lantern[hanging=true]")
    v.set(geo.hx0, l0 + 3, geo.zb - 2, "lantern[hanging=true]")
    v.set(geo.hx1, l0 + 1, geo.zb - 1, "potted_fern")


def parapet(v, geo, fam):
    p = FAMILIES[fam]
    for x in range(geo.x0, geo.x1 + 1):
        for z in range(geo.zf, geo.zb + 1):
            if x in (geo.x0, geo.x1) or z in (geo.zf, geo.zb):
                v.set(x, 1, z, p["trim"])
    # farolas del tejado: que no salgan monstruos
    near_x = geo.hx0 - 2 if geo.corner else geo.x1 - 2  # fuera de la salida de la escalera
    spots = [(geo.x0 + 2, geo.zf + 2), (near_x, geo.zf + 2), (geo.x0 + 2, geo.zb - 2), (geo.x1 - 2, geo.zb - 2),
             ((geo.x0 + geo.x1) // 2, (geo.zf + geo.zb) // 2 + 2)]
    for x, z in spots:
        v.set(x, 1, z, "spruce_fence")
        v.set(x, 2, z, "lantern[hanging=false]")


def add_vill(name, cell, chance=1.0, profession=None):
    ent = VILL.setdefault(f"city/pisos/{name}", {"chance": chance, "cells": []})
    ent["chance"] = min(ent["chance"], chance)
    ent["cells"].append(list(cell) + ([profession] if profession else []))


# ----------------------------------------------------------------------------------------------------------- tiendas
def stock_panaderia(c):
    first(c, [(u, 9, 1, "smoker[facing=north,lit=false]" if u % 2 == 0 else "hay_block") for u in range(c.W)])
    first(c, [(c.e, w, 1, f"barrel[facing={c.wf('hall')}]") for w in (6, 7, 8)])
    first(c, [(u, 1, 1, "barrel[facing=up]") for u in range(1, c.W - 1)])
    c.v.set(c.X(1), c.l0 + 2, c.Z(1), "cake")


def stock_fruteria(c):
    first(c, [(u, 9, 1, "barrel[facing=north]") for u in range(c.W)]
          + [(u, 9, 2, ["melon", "pumpkin", "hay_block"][u % 3]) for u in range(c.W)])
    first(c, [(u, 1, 1, "barrel[facing=up]") for u in range(1, c.W - 1)])
    first(c, [(c.e, w, 1, f"barrel[facing={c.wf('hall')}]") for w in (6, 7, 8)]
          + [(c.e, w, 2, "melon" if w % 2 else "pumpkin") for w in (6, 7, 8)])


def stock_chuches(c):
    cols = ["pink", "yellow", "lime", "light_blue", "magenta", "orange"]
    first(c, [(u, 9, 1, f"{cols[u % 6]}_wool") for u in range(c.W)]
          + [(u, 9, 2, f"{cols[(u + 3) % 6]}_stained_glass") for u in range(c.W)]
          + [(u, 9, 3, f"{cols[(u + 1) % 6]}_wool") for u in range(c.W)])
    first(c, [(c.e, w, 1, f"{cols[w % 6]}_stained_glass") for w in (6, 7, 8)])
    if first(c, [(u, 1, 1, f"{cols[u % 6]}_concrete") for u in range(1, c.W - 1)]):
        for u in range(1, c.W - 1):  # cojines de muestra sobre las cajas de colores
            cushion(c, u, 1, 2.0, cols[(u + 2) % 6], "south")


def stock_bazar(c):
    parts = []
    for u in range(c.W):
        if u % 3 == 0:
            parts.append((u, 9, 1, "chest[facing=north,type=single,waterlogged=false]", LOOT_SHOP))
        else:
            parts.append((u, 9, 1, ["barrel[facing=north]", "bookshelf"][u % 2]))
        parts.append((u, 9, 2, ["lantern[hanging=false]", "crafting_table", "cartography_table"][u % 3]))
    first(c, parts)
    first(c, [(c.e, w, 1, "bookshelf") for w in (6, 7, 8)] + [(c.e, w, 2, "bookshelf") for w in (6, 7, 8)])
    first(c, [(u, 1, 1, "loom[facing=south]") for u in range(1, c.W - 1, 2)])


def stock_bar(c):
    first(c, [(u, 9, 1, "barrel[facing=north]") for u in range(c.W)]
          + [(u, 9, 2, "dark_oak_slab[type=bottom]") for u in range(c.W)])
    if first(c, [(u, 4, 1, "dark_oak_stairs[facing=north,half=bottom]") for u in range(1, c.W - 1)]):
        for u in range(1, c.W - 1):  # taburetes con cojin
            cushion(c, u, 4, 1.5, "orange", "north")
    first(c, [(c.e, w, 1, f"barrel[facing={c.wf('hall')}]") for w in (6, 7)])


def stock_armas(c):
    parts = []
    for u in range(c.W):
        parts += [(u, 9, 1, "dark_oak_planks"), (u, 9, 2, "iron_bars"),
                  (u, 9, 3, "target" if u % 2 == 0 else "iron_bars")]
    first(c, parts)
    first(c, [(c.e, 6, 1, f"blast_furnace[facing={c.wf('hall')},lit=false]")])
    first(c, [(c.e, 7, 1, "grindstone[face=floor,facing=north]")])
    first(c, [(c.e, 8, 1, "smithing_table")])
    first(c, [(2, 1, 1, "anvil[facing=east]")])
    first(c, lootchest(c, 0, 8, "out", LOOT_ARMS))
    first(c, lootchest(c, 0, 7, "out", LOOT_ARMS))


STOCK = {"panaderia": stock_panaderia, "fruteria": stock_fruteria, "chuches": stock_chuches, "bazar": stock_bazar,
         "bar": stock_bar, "armas": stock_armas}


def shop(v, geo, fam, fl, kind):
    """Tienda de barrio en la planta baja: escaparate con toldo y puerta propia (el portal va aparte, sin paso entre
    tienda y portal); devuelve la celda del tendero."""
    p = FAMILIES[fam]
    c1, c2, frame = SHOPS[kind]
    c = Ctx(v, geo, fl, 0, p)
    c.res = set()
    for u in range(c.W):
        for w in range(c.D):
            c.floor(u, w, "white_concrete" if (u + w) % 2 else ("gray_concrete" if kind == "armas" else f"{c1}_concrete"))
    z = geo.zf
    dx = fl.xa + 2 if c.W == 5 else fl.xa + 1
    for x in range(fl.xa, fl.xb + 1):
        if x == dx:
            v.set(x, 1, z, "dark_oak_door[facing=north,half=lower,hinge=left,open=false]")
            v.set(x, 2, z, "dark_oak_door[facing=north,half=upper,hinge=left,open=false]")
        else:
            v.set(x, 1, z, "glass_pane")
            v.set(x, 2, z, "glass_pane")
        v.set(x, 3, z, frame)
        for k in (1, 2):  # toldo a rayas
            v.set(x, 3, z - k, f"{c1 if (x - fl.xa) % 2 == 0 else c2}_wool")
    for x in (fl.xa - 1, fl.xb + 1):  # pilastras del escaparate
        for y in (1, 2, 3):
            v.set(x, y, z, frame)
    STOCK[kind](c)
    lights(c, (1, 2), (c.e - 1, 5), (1, 7), (c.e - 1, 8))
    return c.X(1), 1, c.Z(7)


# --------------------------------------------------------------------------------------------------------------- luz
def lamp_parts(v, x, z, y0, inb, roof_ok=lambda x, z: True, base_present=False):
    """Bloques de una farola baja que caben donde esta v (poste y cabeza obligatorios; trampillas y tejadillo, solo los libres)."""
    parts = []
    short_lamp(lambda px, py, pz, sp: parts.append(((px, py, pz), sp)), x, z, y0, inb, roof_ok, base_present)
    need = 2 if base_present else 3  # poste (1 o 2 vallas) + cabeza
    if any(pos in v.b for pos, _ in parts[:need]):
        return None
    return [(pos, sp) for pos, sp in parts if pos not in v.b]


LIGHT_TARGET = 10  # luz de bloque minima que busca el generador en toda celda andable (el verificador exige 8)


def light_candidates(v, geo, H, roof):
    """Sitios donde se puede colgar o poner una farola sin estorbar: (celda de la farola, [bloques a colocar])."""
    a, k = geo.kx, geo.kz
    out = []
    # el pasillo de la escalera (columnas del tramo + fila de llegada) debe quedar libre de farolas colgadas
    keep_x = range(a - 1, a + 3)
    keep_z = range(geo.zf + 1, k + 4)
    if roof:
        for x in range(geo.x0 + 1, geo.x1):
            for z in range(geo.zf + 1, geo.zb):
                if x in keep_x and z in keep_z:
                    continue
                if v.b.get((x, 1, z)) is None and v.b.get((x, 2, z)) is None:
                    out.append(((x, 2, z), [((x, 1, z), "spruce_fence"), ((x, 2, z), "lantern[hanging=false]")]))
        return out
    for l0 in range(0, H, 4):
        y = l0 + 3
        for x in range(geo.x0 + 1, geo.x1):
            for z in range(geo.zf + 1, geo.zb):
                if x in keep_x and z in keep_z:
                    continue
                if v.b.get((x, y, z)) is not None:
                    continue
                ceil = v.b.get((x, y + 1, z))
                if y + 1 < H and (ceil is None or not cl.opaque(ceil)):
                    continue
                out.append(((x, y, z), [((x, y, z), "lantern[hanging=true]")]))
    # farolas bajas sobre la barandilla de la acera (a la altura del suelo, delante del edificio); el tejadillo solo sobre la
    # barandilla para no tapar las ventanas de enfrente
    inb = lambda x, z: 0 <= x < 16 and 0 <= z < 16  # noqa: E731
    for x in range(0, 16):
        if v.b.get((x, 1, 0), ("", {}))[0] == "oak_fence" and v.b.get((x, 2, 0)) is None:
            parts = lamp_parts(v, x, 0, 1, inb, lambda px, pz: pz == 0, True)
            if parts:
                out.append(((x, 3, 0), parts))
    return out


def greedy_light(v, cands, bounds, penalty=None, target=LIGHT_TARGET, relaxed=None):
    """Pone las farolas (cands: lista de (celda, [(pos, spec)])) que mas celdas andables oscuras arreglen, hasta que toda
    celda andable tenga luz >= LIGHT_TARGET (solo con las fuentes de v: la luz de piezas vecinas solo suma). Devuelve lo puesto."""
    (xa, xb), (ya, yb), (za, zb) = bounds
    maps = {key: cl.spread(v.b, key, 15, bounds) for key, _ in cands}
    placed = []
    for _ in range(200):
        light = cl.propagate(v.b, bounds)
        dim = [pos for pos, _ in cl.walk_cells(v.b, range(xa, xb + 1), range(max(ya, 1), yb + 1), range(za, zb + 1))
               if light.get(pos, 0) < (cl.MIN_LOOK if relaxed and relaxed(pos) else target)]
        if not dim:
            return placed
        best, best_score = None, 0
        for key, parts in cands:
            if any(pos in v.b for pos, _ in parts):
                continue
            m = maps[key]
            score = sum(1 for pos in dim if m.get(pos, 0) >= (cl.MIN_LOOK if relaxed and relaxed(pos) else target))
            if score == 0:
                score = sum(0.01 for pos in dim if m.get(pos, 0) > light.get(pos, 0))
            if penalty:
                score -= penalty(key)
            if score > best_score:
                best, best_score = parts, score
        if best is None:
            print("AVISO: celdas sin luz suficiente que no se pueden arreglar:", dim[:5])
            return placed
        for pos, spec in best:
            v.set(pos[0], pos[1], pos[2], spec)
            placed.append((pos, spec))
    return placed


def autolight(v, geo, H, roof=False):
    """Pone las farolas que falten en una pieza de edificio para que toda celda andable llegue a LIGHT_TARGET."""
    # la acera (delante del edificio) solo necesita el minimo (8): las farolas altas ya la alumbran y no se llena la barandilla
    greedy_light(v, light_candidates(v, geo, H, roof), ((0, 15), (0, H - 1), (0, 15)), relaxed=lambda pos: pos[2] < geo.zf)


def patio_lights(can, size, height):
    """Faroles bajos (poste de valla + farol) sobre el suelo libre del patio hasta que no quede celda oscura."""
    v = Vox(size, height, size)
    for (x, y, z), b in can.items():
        if b and y < height and not (y == 1 and b.split("[")[0] in PATIO_FLORA + ["wildflowers"]):  # las flores ceden el sitio
            v.set(x, y, z, b)
    cands = []
    inb = lambda x, z: 0 <= x < size and 0 <= z < size  # noqa: E731
    for x in range(3, size - 3):  # lejos de los muros (las ventanas de los edificios dan al patio)
        for z in range(3, size - 3):
            floor = v.b.get((x, 0, z))
            if floor and floor[0] != "water" and all((x, y, z) not in v.b for y in (1, 2, 3, 4)):
                parts = lamp_parts(v, x, z, 1, inb)
                if parts:
                    cands.append(((x, 3, z), parts))
    placed = greedy_light(v, cands, ((0, size - 1), (0, height - 1), (0, size - 1)),
                          penalty=lambda key: 0.5 if v.b.get((key[0], 0, key[2]), ("",))[0] == "stone_bricks" else 0.0,
                          target=cl.MIN_LOOK)
    for (x, y, z), spec in placed:
        can[(x, y, z)] = spec
    return len(placed)


# ----------------------------------------------------------------------------------------------------------- piezas
def pick_kind(fam, variant_index, floor, side):
    return (sum(map(ord, fam)) + variant_index * 3 + floor * 2 + side) % len(FLAT_TYPES)


def make_bajo(fam, variant, vi, corner=False, left_shop=None, right_shop=None, passage_on=False):
    geo = Geo(corner)
    name = f"{fam}_bajo_{variant}"
    v = Vox(N, H_BAJO, N)
    build_shell(v, geo, fam, G_BAJO, H_BAJO)
    walkway(v, geo)
    hall(v, geo, 0)
    hall(v, geo, 4)
    shops = {}
    if left_shop:
        shops[0] = left_shop
    if right_shop and len(geo.flats) > 1:
        shops[1] = right_shop
    vill = []
    shop_flats = []
    for idx, fl in enumerate(geo.flats):
        if idx in shops:
            vill.append(tuple(shop(v, geo, fam, fl, shops[idx])) + (("minecraft:weaponsmith",) if shops[idx] == "armas" else ()))
            shop_flats.append(fl)
        else:
            vill.append(furnish_flat(v, geo, fam, 0, fl, pick_kind(fam, vi, 0, idx)))
    facade(v, geo, fam, 0, 0, shop_flats)
    entrance(v, geo, fam)
    for idx, fl in enumerate(geo.flats):  # primer piso
        add_vill(name, furnish_flat(v, geo, fam, 4, fl, pick_kind(fam, vi, 1, idx)), 0.6)
    facade(v, geo, fam, 4, 4)
    if passage_on:
        passage(v, geo)
    autolight(v, geo, H_BAJO)
    v.write(name)
    flush_cush(name)
    for c in vill:
        add_vill(name, c[:3], 1.0, c[3] if len(c) > 3 else None)
    return name


def make_medio(fam, variant, vi, corner=False):
    geo = Geo(corner)
    name = f"{fam}_medio_{variant}"
    v = Vox(N, H_MEDIO, N)
    build_shell(v, geo, fam, G_MEDIO, H_MEDIO)
    for fi, l0 in enumerate((0, 4)):
        hall(v, geo, l0)
        for idx, fl in enumerate(geo.flats):
            add_vill(name, furnish_flat(v, geo, fam, l0, fl, pick_kind(fam, vi, 2 + fi, idx)), 0.6)
        facade(v, geo, fam, l0, G_MEDIO + l0)
    autolight(v, geo, H_MEDIO)
    v.write(name)
    flush_cush(name)
    return name


def make_azotea(fam, variant, corner=False):
    geo = Geo(corner)
    name = f"{fam}_azotea_{variant}"
    v = Vox(N, H_AZOTEA, N)
    build_shell(v, geo, fam, G_AZOTEA, 1, roof=True)
    parapet(v, geo, fam)
    autolight(v, geo, H_AZOTEA, roof=True)
    v.write(name)
    return name


PATIO_FLORA = ["poppy", "dandelion", "cornflower", "azure_bluet", "bush", "wildflowers[flower_amount=3,facing=north]",
               "golden_dandelion", "firefly_bush"]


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
    for x in range(S):
        for z in range(S):
            ring = (7 <= x <= 24 and 7 <= z <= 24) and not (9 <= x <= 22 and 9 <= z <= 22)
            spoke = (7 <= x <= 8 and (z < 7 or z > 24)) or (23 <= x <= 24 and (z < 7 or z > 24)) \
                or (7 <= z <= 8 and (x < 7 or x > 24)) or (23 <= z <= 24 and (x < 7 or x > 24))
            if ring or spoke:
                put(x, 0, z, "stone_bricks")
    for x in range(S):
        for z in range(S):
            inner = 9 <= x <= 22 and 9 <= z <= 22
            corner = (x <= 6 or x >= 25) and (z <= 6 or z >= 25)
            if inner or corner:
                put(x, 0, z, "grass_block")
                if (x * 7 + z * 13) % 5 == 0:
                    put(x, 1, z, PATIO_FLORA[(x + z) % len(PATIO_FLORA)])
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
    for tx, tz in ((5, 5), (26, 5), (5, 26), (26, 26)):  # a >= 3 de los muros: las ventanas no dan a las hojas
        put(tx, 0, tz, "podzol")
        for y in (1, 2, 3, 4):
            put(tx, y, tz, "oak_log[axis=y]")
        for dx in range(-2, 3):
            for dz in range(-2, 3):
                for y, r in ((4, 2), (5, 2), (6, 1)):
                    if max(abs(dx), abs(dz)) <= r and not (abs(dx) == r and abs(dz) == r and y != 5):
                        if (dx, dz) != (0, 0) or y >= 5:
                            put(tx + dx, y, tz + dz, "oak_leaves[persistent=true,distance=1]")
    pcush = []
    for bx, bz, face in ((12, 0, "north"), (19, 31, "south"), (0, 12, "west"), (31, 19, "east")):
        for k in (0, 1, 2):
            xx, zz = (bx + k, bz) if face in ("south", "north") else (bx, bz + k)
            put(xx, 1, zz, f"oak_stairs[facing={face},half=bottom]" if k != 1 else "oak_slab[type=bottom]")
            if k != 1:  # cojin en cada asiento del banco (mira al lado contrario al respaldo)
                pcush.append((xx, 1.5, zz, ["red", "orange", "green", "blue"][len(pcush) % 4], OPPD[face]))
    inb = lambda x, z: 0 <= x < S and 0 <= z < S  # noqa: E731
    for lx, lz, axis, arms in ((9, 9, "x", (-1, 1)), (22, 9, "z", (-1, 1)), (9, 22, "z", (-1, 1)), (22, 22, "x", (-1, 1)),
                               (15, 5, "x", (1,)), (16, 26, "x", (-1,))):
        street_lamp(lambda x, y, z, s: put(x, y, z, s), lx, lz, 1, inb, axis, arms)
    for lx, lz in ((1, 1), (30, 1), (1, 30), (30, 30), (1, 7), (30, 24)):  # esquinas del patio, junto a las columnas sin ventana
        short_lamp(lambda x, y, z, s: put(x, y, z, s), lx, lz, 1, inb)
    print("patio: farolas extra", patio_lights(can, S, H))
    ids = {"nw": (0, 0), "ne": (16, 0), "sw": (0, 16), "se": (16, 16)}
    spots = [(8, 12), (12, 8), (23, 12), (19, 8), (8, 20), (12, 24), (24, 20), (19, 24)]
    for qn, (qx, qz) in ids.items():
        v = Vox(N, H, N)
        for (x, y, z), b in can.items():
            if qx <= x < qx + 16 and qz <= z < qz + 16 and b and y < H:
                v.set(x - qx, y, z - qz, b)
        name = f"patio_{qn}_bajo"
        v.write(name)
        PEND.extend([x - qx, y, z - qz, col, fc] for x, y, z, col, fc in pcush if qx <= x < qx + 16 and qz <= z < qz + 16)
        flush_cush(name)
        for sx, sz in spots:
            if qx <= sx < qx + 16 and qz <= sz < qz + 16:
                add_vill(name, (sx - qx, 1, sz - qz), 1.0)


VARIANTS = [("", 0), ("_b", 1), ("_c", 2)]


def make_street_lamps():
    """Farolas de las calles (aceras de las calles rectas), como plantillas sueltas para StreetChunk / el editor de la ciudad:
    city/streetlamp_double.nbt (brazo en T, 7 de ancho, poste en x=3) y city/streetlamp_single.nbt (poste con cabeza, 3 de
    ancho, poste en x=1). Altura 7, fondo 3 (poste en z=1 para que las trampillas de la cabeza no salgan de la acera).
    Simetricas en z: el giro de la plantilla solo cambia el eje del brazo (a lo largo de la calle) y el lado del brazo sencillo."""
    out = os.path.abspath(os.path.join(g.OUT, ".."))
    for name, w, px, arms in (("streetlamp_double", 7, 3, (-1, 1)), ("streetlamp_single", 3, 1, ())):
        v = Vox(w, 7, 3)
        street_lamp(lambda x, y, z, sp: v.set(x, y, z, sp), px, 1, 0, lambda x, z: 0 <= x < w and 0 <= z < 3, "x", arms)
        saved = globals()["OUT"]
        globals()["OUT"] = out
        v.write(name)
        globals()["OUT"] = saved


def main():
    make_street_lamps()
    names = []
    for fam in FAMILIES:
        for suffix, vi in VARIANTS:
            names.append(make_bajo(fam, "esquina" + suffix, vi, corner=True))
            names.append(make_medio(fam, "esquina" + suffix, vi, corner=True))
            names.append(make_medio(fam, "middle" + suffix, vi))
        for suffix, vi in VARIANTS[:2]:
            names.append(make_bajo(fam, "middle_plain" + suffix, vi))
        names.append(make_bajo(fam, "middle_pasaje", 2, passage_on=True))
        names.append(make_bajo(fam, "middle_tienda_panaderia", 0, left_shop="panaderia", right_shop="fruteria"))
        names.append(make_bajo(fam, "middle_tienda_chuches", 1, left_shop="chuches", right_shop="bazar"))
        names.append(make_bajo(fam, "middle_tienda_bar", 2, left_shop="bar"))
        names.append(make_bajo(fam, "middle_armeria", 0, left_shop="armas"))
        names.append(make_azotea(fam, "esquina", corner=True))
        names.append(make_azotea(fam, "middle"))
    make_patio()
    os.makedirs(os.path.dirname(VILLAGERS), exist_ok=True)
    with open(VILLAGERS, "w") as f:
        json.dump(VILL, f, indent=1, sort_keys=True)
        f.write("\n")
    with open(CUSHIONS, "w") as f:
        json.dump(CUSH, f, indent=1, sort_keys=True)
        f.write("\n")
    print("plantillas:", len(names) + 4)


if __name__ == "__main__":
    main()
