#!/usr/bin/env python3
"""Comprueba las ventanas de los edificios generados: toda ventana (panel o bloque de cristal en un muro exterior) debe
tener espacio libre de verdad delante y nada que tape la vista detras.

Uso:  python3 -I tools/city_chunks/check_windows.py [-v]       (sale con codigo 1 si hay ventanas malas)

Reglas:
  * Hacia fuera (normal del muro), en las celdas 1..3 y a la misma altura que el cristal, no puede haber bloques que tapen
    la vista (cubos enteros, losas, escaleras, hojas, cofres, barriles...). Las vallas, trampillas, macetas, faroles... dejan ver.
  * Frente (z = zf): hacia la acera, dentro de la pieza. Fondo (z = zb): en las esquinas da al muro lateral del edificio
    vecino (prohibido: no se ponen ventanas), en el resto da al patio (se comprueba contra el patio real, 4 cuartos).
  * Muros laterales (x = x0 / x = x1): medianeras compartidas con otro edificio, sin ventanas.
  * Hacia dentro (1 celda): ningun cubo entero (estanteria, barril...) pegado al cristal tapandolo.
Se recorren todas las familias, variantes y pilas (bajo + 1 o 3 medios + azotea).
"""
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import check_walk as cw  # noqa: E402

ZF, ZB = 4, 15
SEE_THROUGH = ("air", "glass", "pane", "door", "trapdoor", "fence", "wall", "bars", "potted_", "poppy", "dandelion",
               "cornflower", "azure_bluet", "tulip", "orchid", "torch", "lantern", "carpet", "pressure_plate", "button",
               "sign", "flower", "fern", "candle", "rail", "ladder", "banner", "chain", "water", "cushion", "light",
               "end_rod", "lightning_rod", "bush", "cactus_flower", "wildflowers", "firefly", "dandelion", "cake",
               "cauldron", "anvil", "grindstone", "lectern", "campfire", "bell", "sea_pickle", "dead_bush", "grass")
LEAVES = ("leaves",)


def blocks_view(blk):
    """El bloque tapa la vista a su altura (cubos, losas, escaleras, hojas, muebles grandes)."""
    if blk is None:
        return False
    name = blk[0]
    if any(name.endswith(p) for p in LEAVES):
        return True
    if name.endswith(("_slab", "stairs", "_bed", "chest", "barrel")):
        return True
    return not any(p in name for p in SEE_THROUGH)


def full_cube(blk):
    if blk is None:
        return False
    name = blk[0]
    if name.endswith(("_slab", "stairs", "_bed", "chest")):
        return False
    return blocks_view(blk)


def is_glass(blk):
    return blk is not None and ("glass" in blk[0] or blk[0].endswith("_pane"))


def patio_grid():
    patio = {}
    for qn, (qx, qz) in {"nw": (0, 0), "ne": (16, 0), "sw": (0, 16), "se": (16, 16)}.items():
        g, _ = cw.load(f"patio_{qn}_bajo", 0)
        for (x, y, z), b in g.items():
            patio[(x + qx, y, z + qz)] = b
    return patio


PATIO = patio_grid()


def audit(grid, top, corner, label, out):
    """Devuelve el numero de ventanas malas de la pila y apunta los motivos en out."""
    bad = 0
    x0, x1 = (3, 15) if corner else (0, 15)
    for (x, y, z), blk in sorted(grid.items()):
        if not is_glass(blk):
            continue
        if z not in (ZF, ZB) and x not in (x0, x1):
            continue  # cristal interior (escaparates de tienda, vitrinas)
        if z not in (ZF, ZB) and (x in (x0, x1)) and not (ZF < z < ZB):
            continue
        if z in (ZF, ZB) and not (x0 <= x <= x1):
            continue
        reason = None
        if z not in (ZF, ZB):
            reason = "ventana en medianera lateral x=%d" % x
        elif z == ZF:
            for k in range(1, 4):
                b = grid.get((x, y, z - k))
                if blocks_view(b):
                    reason = "frente: %s a %d celdas" % (b[0], k)
                    break
            ins = grid.get((x, y, z + 1))
            if reason is None and full_cube(ins):
                reason = "frente: %s pegado por dentro" % ins[0]
        else:
            if corner:
                reason = "fondo de esquina: da al muro del edificio vecino"
            else:
                for k in range(1, 4):
                    b = PATIO.get((x, y, k - 1))  # lado norte; el patio es simetrico salvo los bancos (a ras de suelo)
                    if blocks_view(b):
                        reason = "fondo: %s del patio a %d celdas" % (b[0], k)
                        break
            ins = grid.get((x, y, z - 1))
            if reason is None and full_cube(ins):
                reason = "fondo: %s pegado por dentro" % ins[0]
        if reason:
            bad += 1
            out.append((label, (x, y, z), reason))
    return bad


def main():
    verbose = "-v" in sys.argv
    total = 0
    seen = set()
    stacks = 0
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
                        out = []
                        audit(grid, top, corner, f"{fam} {bajo} +{n_medio}x{medio + mv}", out)
                        stacks += 1
                        for label, pos, why in out:
                            key = (fam, bajo, medio + mv, pos, why)
                            if key in seen:
                                continue
                            seen.add(key)
                            total += 1
                            if verbose or total <= 25:
                                print("VENTANA MALA:", label, pos, why)
    print("pilas revisadas:", stacks)
    print("ventanas malas (distintas):", total)
    return 1 if total else 0


if __name__ == "__main__":
    sys.exit(main())
