#!/usr/bin/env python3
"""Monta en memoria una meseta entera (4 x 4 piezas ya giradas, voladizos incluidos) sobre el terreno, como BuildingPlacer.

Coordenadas: x, z = 0..63 en la meseta (las calles son -16..-1 y 64..79); y = 0 es la capa de suelo de los edificios.
Terreno: lo macizo de la meseta llega a y = -1 y sus escaleras de esquina bajan hasta la acera de la calle (y = -7).
"""
import itertools
import json
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import check_walk as cw  # noqa: E402

CHUNKS = os.path.join(cw.ROOT, "src/main/resources/data/trapicheocity/city/chunks")
OVERHANGS = json.load(open(os.path.join(CHUNKS, "overhangs.json")))
FAMILIES = ("ladrillo", "arena", "blanco", "gris")
SIDES = ["north", "east", "south", "west"]
SIZE = 64
STREET = -7  # y del suelo de la acera de la calle
CORNER_BAJOS = ["esquina", "esquina_b", "esquina_c"]
SIDE_BAJOS = ["middle_plain", "middle_plain_b", "middle_pasaje", "middle_tienda_panaderia", "middle_tienda_chuches",
              "middle_tienda_bar", "middle_armeria"]


def facing(sx, sz):
    """Lado hacia el que mira la fachada de un hueco del borde (el mismo reparto que BuildingResolver)."""
    corners = {(0, 0): "north", (3, 0): "east", (3, 3): "south", (0, 3): "west"}
    if (sx, sz) in corners:
        return corners[(sx, sz)]
    return "north" if sz == 0 else "south" if sz == 3 else "west" if sx == 0 else "east"


def turn(x, z, side):
    """Celda (x, z) de una plantilla de 16 x 16 dibujada mirando al norte, girada hacia side."""
    return {"north": (x, z), "east": (15 - z, x), "south": (15 - x, 15 - z), "west": (z, 15 - x)}[side]


def turn_props(props, side):
    k = SIDES.index(side)
    out = dict(props)
    if props.get("facing") in SIDES:
        out["facing"] = SIDES[(SIDES.index(props["facing"]) + k) % 4]
    return out


def parse(spec):
    name, _, rest = spec.split(":")[1].partition("[")
    return name, dict(kv.split("=") for kv in rest.rstrip("]").split(",") if kv)


def building(sx, sz, names):
    """{(x, y, z): bloque} de un edificio en el hueco (sx, sz); names = [(plantilla, y)] de abajo arriba."""
    side, out = facing(sx, sz), {}
    for name, y0 in names:
        g, _ = cw.load(name, y0)
        for x, y, z, spec in OVERHANGS.get("city/pisos/" + name, []):
            g[(x, y + y0, z)] = parse(spec)
        for (x, y, z), (nm, props) in g.items():
            wx, wz = turn(x, z, side)
            out[(wx + sx * 16, y, wz + sz * 16)] = (nm, turn_props(props, side))
    return out


def pieces(fam, bajo, medio, n_medio, corner):
    out = [(f"{fam}_bajo_{bajo}", 0)] + [(f"{fam}_medio_{medio}", 8 + 8 * k) for k in range(n_medio)]
    return out + [(f"{fam}_azotea_{'esquina' if corner else 'middle'}", 8 + 8 * n_medio)]


def terrain_top(x, z):
    """y del bloque mas alto del terreno en la columna (escaleras de esquina de la meseta incluidas)."""
    if not (0 <= x < SIZE and 0 <= z < SIZE):
        return STREET
    dx, dz = min(x, SIZE - 1 - x), min(z, SIZE - 1 - z)
    if dx < 3 and dz < 3:
        return STREET
    if dz < 3 and dx < 9:
        return STREET + dx - 2
    if dx < 3 and dz < 9:
        return STREET + dz - 2
    return -1


def slots(k):
    """Huecos del borde de la meseta numero k: (sx, sz, plantillas). En COUNT mesetas cada hueco pasa por todas las
    combinaciones de familia, bajo y medio."""
    for i, (sx, sz) in enumerate((sx, sz) for sz in range(4) for sx in range(4) if not (sx in (1, 2) and sz in (1, 2))):
        corner = sx in (0, 3) and sz in (0, 3)
        combos = list(itertools.product(FAMILIES, CORNER_BAJOS if corner else SIDE_BAJOS, ("", "_b", "_c")))
        fam, bajo, suffix = combos[(k + 13 * i) % len(combos)]
        yield sx, sz, pieces(fam, bajo, ("esquina" if corner else "middle") + suffix, 1 + (k + i) % 3, corner)


def mesa(k):
    """{(x, y, z): bloque} de la meseta numero k."""
    grid = {}
    for sx, sz, q in ((1, 1, "nw"), (2, 1, "ne"), (1, 2, "sw"), (2, 2, "se")):
        g, _ = cw.load(f"patio_{q}_bajo", 0)
        grid.update({(x + sx * 16, y, z + sz * 16): b for (x, y, z), b in g.items()})
    for sx, sz, names in slots(k):
        grid.update(building(sx, sz, names))
    return grid


COUNT = len(FAMILIES) * len(SIDE_BAJOS) * 3
