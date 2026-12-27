#!/usr/bin/env python3
"""Comprueba la luz de bloque de los edificios generados (propagacion estilo Minecraft sobre la pila de plantillas).

Uso:  python3 -I tools/city_chunks/check_light.py [-v]       (sale con codigo 1 si hay celdas oscuras)

Objetivo A (mobs): ninguna celda donde pueda aparecer un monstruo (suelo con cara superior entera, 2 de hueco libre encima)
puede tener luz de bloque 0 (el limite de aparicion de monstruos del Overworld es 0).
Objetivo B (aspecto): toda celda andable (con 2 de hueco libre sobre un suelo) debe tener luz de bloque >= 8.
Opacos (cubos enteros) cortan la luz; el resto (aire, cristal, puertas, vallas, losas, escaleras, faroles...) la deja pasar con -1 por celda.
"""
import collections
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import check_walk as cw  # noqa: E402

MIN_LOOK = 8

TRANSPARENT_PARTS = ("air", "glass", "pane", "door", "trapdoor", "fence", "wall", "bars", "slab", "stairs", "lantern", "torch",
                     "carpet", "potted_", "poppy", "dandelion", "cornflower", "azure_bluet", "tulip", "orchid", "bed", "chest",
                     "cauldron", "anvil", "grindstone", "cake", "pressure_plate", "leaves", "water", "button", "sign",
                     "flower", "fern", "candle", "campfire", "end_rod", "rail", "scaffolding", "ladder", "lectern",
                     "enchanting", "banner", "_shelf", "bush", "wildflowers", "dandelion")
EMITTERS = {"lantern": 15, "sea_lantern": 15, "glowstone": 15, "jack_o_lantern": 15, "shroomlight": 15, "torch": 14,
            "wall_torch": 14, "soul_lantern": 10, "end_rod": 14, "campfire": 15, "redstone_lamp": 15, "ochre_froglight": 15,
            "verdant_froglight": 15, "pearlescent_froglight": 15}
# bloques con colision nula (o casi: el monstruo cabe) en su celda
FREE_PARTS = ("air", "torch", "pressure_plate", "button", "sign", "rail", "banner")


def base(name):
    return name


def emission(blk):
    name, props = blk
    if name == "light":
        return int(props.get("level", 15))
    if name in ("redstone_lamp",):
        return 15 if props.get("lit") == "true" else 0
    if name in ("campfire", "candle"):
        return (15 if name == "campfire" else 3) if props.get("lit", "true") == "true" else 0
    if name == "furnace" or name == "smoker" or name == "blast_furnace":
        return 13 if props.get("lit") == "true" else 0
    return EMITTERS.get(name, 0)


def opaque(blk):
    if blk is None:
        return False
    name = blk[0]
    if name == "leaves" or name.endswith("_leaves"):
        return False
    if name == "light" or name.endswith("_wall") or name.endswith("_head") or name == "bell":
        return False
    return not any(p in name for p in TRANSPARENT_PARTS if p != "wall")


def is_free(blk):
    """El monstruo cabe en la celda (sin colision relevante en el centro)."""
    if blk is None:
        return True
    name, props = blk
    if name == "light":
        return True
    if any(name == p or name.endswith("_" + p) or name.startswith(p) for p in FREE_PARTS):
        return True
    if name.endswith("_door"):
        return True
    if name.endswith("_trapdoor") and props.get("open") == "true":
        return True
    return False


def sturdy_top(blk):
    if blk is None:
        return False
    name, props = blk
    if name.endswith("_slab"):
        return props.get("type") in ("top", "double")
    if name.endswith("stairs") or name.endswith(("_fence", "_wall", "_fence_gate", "_bed", "_trapdoor", "_door", "bars", "pane")):
        return False
    if name in ("lantern", "sea_lantern", "glowstone", "shroomlight") or name.endswith("froglight"):
        return False  # emiten >= 14: no se puede aparecer encima
    if name.endswith(("chest", "cauldron", "anvil", "grindstone", "lectern", "cake", "carpet")) or "potted_" in name:
        return False
    return opaque(blk) or "glass" in name


DIRS6 = ((1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0), (0, 0, 1), (0, 0, -1))
HVEC = {"north": (0, 0, -1), "south": (0, 0, 1), "east": (1, 0, 0), "west": (-1, 0, 0)}


def full_faces(blk):
    """Caras de la celda que la forma del bloque cubre entera y que cortan la luz. En Minecraft solo cuentan los bloques con
    useShapeForLightOcclusion (losas y escaleras); puertas, trampillas, vallas, faroles... dejan pasar la luz sin mas."""
    if blk is None:
        return ()
    name, props = blk
    if name.endswith("_slab"):
        t = props.get("type", "bottom")
        return ((0, -1, 0),) if t == "bottom" else ((0, 1, 0),) if t == "top" else DIRS6
    if name.endswith("stairs"):
        back = HVEC[props.get("facing", "north")]
        return ((0, -1, 0) if props.get("half", "bottom") == "bottom" else (0, 1, 0), back)
    return ()


def crosses(grid, a, b, d):
    """La luz puede pasar de la celda a a la vecina b (b = a + d)."""
    bb = grid.get(b)
    if opaque(bb):
        return False
    if d in full_faces(grid.get(a)):
        return False
    return (-d[0], -d[1], -d[2]) not in full_faces(bb)


def propagate(grid, bounds, sources=None):
    (xa, xb), (ya, yb), (za, zb) = bounds
    light = {}
    q = collections.deque()
    for pos, blk in (sources.items() if sources is not None else grid.items()):
        e = emission(blk)
        if e:
            light[pos] = e
            q.append(pos)
    while q:
        p = q.popleft()
        lv = light[p]
        if lv <= 1:
            continue
        for d in DIRS6:
            n = (p[0] + d[0], p[1] + d[1], p[2] + d[2])
            if not (xa <= n[0] <= xb and ya <= n[1] <= yb and za <= n[2] <= zb):
                continue
            if crosses(grid, p, n, d) and light.get(n, 0) < lv - 1:
                light[n] = lv - 1
                q.append(n)
    return light


def floor_ok(blk):
    """Suelo normal para caminar (no copas de arboles, vallas, faroles ni macetas: ahi no se camina a proposito)."""
    if blk is None or is_free(blk):
        return False
    name = blk[0]
    if name.endswith(("_slab", "stairs", "_bed")) or "glass" in name and "pane" not in name:
        return True
    return opaque(blk) and not name.endswith("leaves")


def standable(grid, x, y, z):
    """La celda es de pie: libre, con suelo normal debajo y libre encima (el aire de arriba cuenta como libre)."""
    here, up, down = grid.get((x, y, z)), grid.get((x, y + 1, z)), grid.get((x, y - 1, z))
    return is_free(here) and floor_ok(down) and is_free(up)


def walk_cells(grid, xs, ys, zs):
    """Celdas andables (x, y, z) y si el suelo permite que aparezca un monstruo."""
    for x in xs:
        for z in zs:
            for y in ys:
                if standable(grid, x, y, z):
                    yield (x, y, z), sturdy_top(grid.get((x, y - 1, z)))


def spread(grid, src, level, bounds):
    """Luz que da una sola fuente (para elegir donde poner farolas)."""
    return propagate(grid, bounds, {src: ("lantern", {})})


def analyse(grid, top, size=16):
    """Devuelve (celdas de aparicion sin luz, celdas andables con luz < MIN_LOOK, total andables)."""
    light = propagate(grid, ((0, size - 1), (0, top), (0, size - 1)))
    dark_spawn, dim_walk, walk = [], [], 0
    for pos, spawn in walk_cells(grid, range(size), range(1, top), range(size)):
        lv = light.get(pos, 0)
        walk += 1
        if lv < MIN_LOOK:
            dim_walk.append((pos, lv))
        if spawn and lv == 0:
            dark_spawn.append(pos)
    return dark_spawn, dim_walk, walk


def main():
    verbose = "-v" in sys.argv
    bad_spawn = bad_dim = 0
    worst = {}
    for fam in ("ladrillo", "arena", "blanco", "gris"):
        for corner in (False, True):
            medio = "esquina" if corner else "middle"
            bajos = ["esquina", "esquina_b", "esquina_c"] if corner else \
                ["middle_plain", "middle_plain_b", "middle_pasaje", "middle_tienda_panaderia", "middle_tienda_chuches",
                 "middle_tienda_bar", "middle_armeria"]
            for bajo in bajos:
                for n_medio in (1, 3):
                    for mv in ("", "_b", "_c"):
                        grid, top, roof_y, names = cw.stack(fam, bajo, medio + mv, n_medio, medio)
                        spawn, dim, walk = analyse(grid, top)
                        label = f"{fam} {bajo} +{n_medio}x{medio + mv}"
                        if spawn:
                            bad_spawn += 1
                            print("SIN LUZ (aparicion):", label, len(spawn), "celdas p.ej.", spawn[:6])
                        if dim:
                            bad_dim += 1
                            worst[label] = dim
                            if verbose:
                                print("POCA LUZ:", label, len(dim), "de", walk, "p.ej.", dim[:6])
    # patio: cuatro cuartos de 16 juntos (32 x 32)
    patio = {}
    for qn, (qx, qz) in {"nw": (0, 0), "ne": (16, 0), "sw": (0, 16), "se": (16, 16)}.items():
        g, _ = cw.load(f"patio_{qn}_bajo", 0)
        for (x, y, z), b in g.items():
            patio[(x + qx, y, z + qz)] = b
    spawn, dim, walk = analyse(patio, 8, 32)
    if spawn:
        bad_spawn += 1
        print("SIN LUZ (aparicion): patio", len(spawn), "celdas p.ej.", spawn[:6])
    if dim:
        bad_dim += 1
        print("POCA LUZ: patio", len(dim), "de", walk, "p.ej.", dim[:8])
    print("pilas con celdas de aparicion sin luz:", bad_spawn)
    print("pilas con celdas andables < %d: %d" % (MIN_LOOK, bad_dim))
    return 1 if (bad_spawn or bad_dim) else 0


if __name__ == "__main__":
    sys.exit(main())
