#!/usr/bin/env python3
"""Comprueba las ventanas de los edificios en mesetas enteras (mesa.py: los cuatro lados, ya girados, con sus vecinos, el patio
y las farolas): toda ventana debe dar al aire y no tener un mueble pegado por dentro.

Uso:  python3 -I tools/city_chunks/check_windows.py [-v] [--selftest]     (sale con codigo 1 si hay ventanas malas)

Reglas:
  * Hacia fuera (normal del muro), a la altura del cristal, las CLEAR primeras celdas no pueden tener nada que tape la vista
    (cubos, losas, escaleras, hojas, cofres...), sea del edificio, del vecino o del patio. Vallas, trampillas o macetas dejan ver.
  * Los muros laterales son medianeras: sin ventanas.
  * Hacia dentro (1 celda): ningun cubo entero (estanteria, barril...) pegado al cristal.
--selftest tapa una ventana de cada lado con un ladrillo y exige que salte (para saber que la prueba no pasa por pasar).
"""
import collections
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import check_walk as cw  # noqa: E402
import mesa as m  # noqa: E402

ZF, ZB = 4, 15
CLEAR = 3
FAR = 12  # hasta donde se mide la vista para el resumen
# nombres exactos o finales de bloques que dejan ver (nada de subcadenas: "light" casaba con light_gray_concrete)
SEE_NAMES = {"air", "light", "poppy", "dandelion", "golden_dandelion", "cornflower", "azure_bluet", "wildflowers", "bush",
             "firefly_bush", "water", "iron_bars", "lantern", "cake", "ladder", "cauldron", "grindstone"}
SEE_ENDS = ("glass", "glass_pane", "_door", "_trapdoor", "_fence", "_wall", "_carpet", "_pressure_plate", "_shelf")


def blocks_view(blk):
    if blk is None:
        return False
    name = blk[0]
    return not (name in SEE_NAMES or name.startswith("potted_") or name.endswith(SEE_ENDS))


def full_cube(blk):
    return blocks_view(blk) and not blk[0].endswith(("_slab", "stairs", "_bed", "chest"))


def is_glass(blk):
    return blk is not None and blk[0].endswith(("glass", "glass_pane"))


def windows(k):
    """(celda, hacia fuera, plantillas, lado del muro) de cada cristal de los muros exteriores de la meseta k."""
    for sx, sz, names in m.slots(k):
        side = m.facing(sx, sz)
        x0 = 3 if sx in (0, 3) and sz in (0, 3) else 0
        ox, oz = m.turn(0, 0, side)
        for name, y0 in names:
            g, _ = cw.load(name, y0)
            for (x, y, z), blk in g.items():
                if not is_glass(blk) or not (x0 <= x <= 15 and ZF <= z <= ZB):
                    continue
                if z == ZF or z == ZB:
                    d = (0, -1) if z == ZF else (0, 1)
                elif x in (x0, 15):
                    d = (-1, 0) if x == x0 else (1, 0)
                else:
                    continue  # cristal de interior (vitrinas de las tiendas)
                wx, wz = m.turn(x, z, side)
                nx, nz = m.turn(d[0], d[1], side)
                kind = "frente" if z == ZF else "fondo" if z == ZB else "medianera"
                yield (wx + sx * 16, y, wz + sz * 16), (nx - ox, nz - oz), f"{side} {names[0][0]} / {name}", kind


def audit(k, grid):
    """(celda, motivo o None, distancia a lo primero que tapa la vista, edificio) por ventana."""
    for (x, y, z), (dx, dz), label, kind in windows(k):
        view = next((i for i in range(1, FAR) if blocks_view(grid.get((x + dx * i, y, z + dz * i)))), FAR)
        inside = grid.get((x - dx, y, z - dz))
        reason = None
        if kind == "medianera":
            reason = "ventana en medianera"
        elif view <= CLEAR:
            reason = "%s: %s a %d celdas" % (kind, grid[(x + dx * view, y, z + dz * view)][0], view)
        elif full_cube(inside):
            reason = "%s: %s pegado por dentro" % (kind, inside[0])
        yield (x, y, z), reason, view, label, kind


def selftest():
    grid = m.mesa(0)
    ok = 0
    for kind in ("frente", "fondo"):
        for side in m.SIDES:
            (x, y, z), (dx, dz), *_ = next(w for w in windows(0) if w[3] == kind and w[2].startswith(side))
            broken = dict(grid)
            broken[(x + dx, y, z + dz)] = ("bricks", {})
            ok += any(cell == (x, y, z) and why for cell, why, *_ in audit(0, broken))
    print("autoprueba: %d de 8 ventanas tapadas detectadas" % ok)
    return 0 if ok == 8 else 1


def main():
    if "--selftest" in sys.argv:
        return selftest()
    bad, views, total = collections.Counter(), collections.Counter(), 0
    for k in range(m.COUNT):
        grid = m.mesa(k)
        for cell, why, view, label, kind in audit(k, grid):
            total += 1
            views[(kind, view)] += 1
            if why:
                bad[(why, label)] += 1
    for (why, label), count in bad.most_common(None if "-v" in sys.argv else 25):
        print("VENTANA MALA:", why, "|", label, "x%d" % count)
    print("vista libre (celdas, %d = sin limite):" % FAR, {"%s %d" % key: n for key, n in sorted(views.items())})
    print("mesetas:", m.COUNT, "| ventanas:", total, "| malas:", sum(bad.values()))
    return 1 if bad or not total else 0


if __name__ == "__main__":
    sys.exit(main())
