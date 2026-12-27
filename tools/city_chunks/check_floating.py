#!/usr/bin/env python3
"""Busca bloques flotando en la ciudad: monta mesetas enteras (mesa.py) y las piezas sueltas de la calle.

Uso:  python3 -I tools/city_chunks/check_floating.py        (sale con codigo 1 si hay algo volando)

Reglas:
  * Todo bloque tiene que estar unido por caras, bloque a bloque, con el terreno (las hojas cuentan; la luz invisible, no).
  * Lo que en el juego se apoya en el suelo (vallas, muros, troncos, muebles, plantas, macetas, camas, puertas...) tiene que
    tener algo debajo. Solo se libran los volados de verdad: marcos, toldos, sombreretes, faroles colgados, estantes, trampillas...
"""
import collections
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import check_walk as cw  # noqa: E402
import mesa as m  # noqa: E402

NEEDS_FLOOR = ("_fence", "_wall", "_log", "potted_", "_bed", "_door", "chest", "barrel", "bookshelf", "furnace", "smoker",
               "crafting_table", "cauldron", "loom", "grindstone", "anvil", "smithing_table", "cartography_table", "cake",
               "hay_block", "melon", "pumpkin", "carpet", "pressure_plate", "poppy", "dandelion", "cornflower", "azure_bluet",
               "bush", "wildflowers", "shroomlight", "iron_bars", "target", "stained_glass", "_slab")
HALF = ("_slab", "stairs", "carpet", "pressure_plate", "_bed")  # lo de encima quedaria con un hueco por debajo
STANDS = ("lantern", "potted_", "carpet", "pressure_plate", "candle", "torch", "cake")
AIR = ("air", "light")
DIRS = ((1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0), (0, 0, 1), (0, 0, -1))


def grounded(grid, top):
    """Celdas unidas al terreno. top(x, z) = y del bloque mas alto del terreno."""
    seen = {p for p in grid if p[1] - 1 == top(p[0], p[2])}
    queue = collections.deque(seen)
    while queue:
        x, y, z = queue.popleft()
        for dx, dy, dz in DIRS:
            p = (x + dx, y + dy, z + dz)
            if p in grid and p not in seen:
                seen.add(p)
                queue.append(p)
    return seen


def audit(grid, top):
    grid = {p: b for p, b in grid.items() if b[0] not in AIR}
    joined = grounded(grid, top)
    for p, (name, props) in sorted(grid.items()):
        x, y, z = p
        below = grid.get((x, y - 1, z))
        on_ground = y - 1 == top(x, z)
        if p not in joined:
            yield p, name, "suelto en el aire"
        elif name.endswith("lantern"):
            if props.get("hanging") == "true":
                if (x, y + 1, z) not in grid:
                    yield p, name, "farol colgado de nada"
            elif not on_ground and below is None:
                yield p, name, "sin apoyo debajo"
        elif not on_ground and below is None and props.get("type") != "top" and "trapdoor" not in name \
                and any(k in name for k in NEEDS_FLOOR):
            yield p, name, "sin apoyo debajo"
        if below and any(k in name for k in STANDS) and props.get("hanging") != "true" and below[0].endswith(HALF) \
                and below[1].get("type") != "top" and below[1].get("half") != "top":
            yield p, name, "sobre medio bloque (%s)" % below[0]


def lamp_fragments(grid):
    """Farolas partidas: cabeza sin poste, poste sin cabeza o trampillas sueltas. Cada farola tiene que estar entera o no estar."""
    def is_(p, name):
        return p in grid and grid[p][0] == name
    used = set()
    for (x, y, z), (name, _) in sorted(grid.items()):
        if name != "shroomlight":
            continue
        cells = [((x, y - 5, z), "spruce_log"), ((x, y - 4, z), "stone_brick_wall"), ((x, y + 1, z), "stone_bricks")]
        cells += [((x, y - k, z), "spruce_fence") for k in (1, 2, 3)]
        for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            cells += [((x + dx, y, z + dz), "mangrove_trapdoor"), ((x + dx, y + 1, z + dz), "stone_brick_stairs")]
        if all(is_(p, n) for p, n in cells):
            used.update(p for p, _ in cells)
            used.add((x, y, z))
        else:
            yield (x, y, z), "shroomlight", "farola partida (cabeza sin el resto)"
    for p, (name, props) in sorted(grid.items()):
        if p in used:
            continue
        if name == "mangrove_trapdoor" and props.get("open") == "true":
            yield p, name, "trampilla de farola suelta"
        elif name == "stone_brick_wall" and is_((p[0], p[1] - 1, p[2]), "spruce_log"):
            yield p, name, "poste de farola sin cabeza"


def main():
    bad = collections.Counter()
    where = {}
    for k in range(m.COUNT):
        grid = m.mesa(k)
        for p, name, why in lamp_fragments(grid):
            bad[(name, why)] += 1
            where.setdefault((name, why), (k, p))
        for p, name, why in audit(grid, m.terrain_top):
            bad[(name, why)] += 1
            where.setdefault((name, why), (k, p))
    city = os.path.join(cw.PISOS, "..")
    for name in ("bench", "bin", "statue", "streetlamp"):
        r = cw.read_nbt(os.path.join(city, name + ".nbt"))
        grid = {}
        for b in r["blocks"]:
            st = r["palette"][b["state"]]
            grid[tuple(b["pos"])] = (st["id"].split(":")[1], st.get("properties", {}))
        for p, block, why in audit(grid, lambda x, z: -1):
            bad[(block, why)] += 1
            where.setdefault((block, why), (name, p))
    for key, count in bad.most_common():
        print("FLOTA:", *key, "x%d" % count, "p. ej. (meseta o pieza, celda)", where[key])
    print("mesetas:", m.COUNT, "| tipos de bloque flotando:", len(bad))
    return 1 if bad else 0


if __name__ == "__main__":
    sys.exit(main())
