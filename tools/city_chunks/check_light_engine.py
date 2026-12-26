#!/usr/bin/env python3
"""Verifica con la luz REAL del motor (volcado por `./gradlew runGameTest -Dlightdump=true` en build/luz/light_*.txt) que cada
pila de edificio no tiene celdas de aparicion a oscuras ni celdas andables con luz < 8. Complemento de check_light.py (modelo).

Uso:  python3 -I tools/city_chunks/check_light_engine.py [carpeta]   (por defecto build/luz)
"""
import glob
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import check_light as cl  # noqa: E402
import check_walk as cw  # noqa: E402


def stack_from_name(label):
    # light_<fam>_<bajo>_p<n>x<medio>.txt
    base = label[len("light_"):-len(".txt")]
    fam, rest = base.split("_", 1)
    bajo, rest2 = rest.rsplit("_p", 1)
    n, medio = rest2.split("x", 1)
    return fam, bajo, medio, int(n)


def main():
    folder = sys.argv[1] if len(sys.argv) > 1 else os.path.join(os.path.dirname(__file__), "..", "..", "build", "luz")
    bad_spawn = bad_dim = total = 0
    for f in sorted(glob.glob(os.path.join(folder, "light_*.txt"))):
        fam, bajo, medio, n = stack_from_name(os.path.basename(f))
        grid, top, _roof, _names = cw.stack(fam, bajo, medio, n, medio.split("_")[0])
        eng = {}
        for line in open(f):
            t = line.split()
            eng[(int(t[0]), int(t[1]), int(t[2]))] = int(t[3])
        total += 1
        spawn, dim = [], []
        for pos, can_spawn in cl.walk_cells(grid, range(16), range(1, top), range(16)):
            lv = eng.get(pos, 0)
            if lv < cl.MIN_LOOK:
                dim.append((pos, lv))
            if can_spawn and lv == 0:
                spawn.append(pos)
        if spawn:
            bad_spawn += 1
            print("SIN LUZ (aparicion):", os.path.basename(f), len(spawn), spawn[:5])
        if dim:
            bad_dim += 1
            print("POCA LUZ:", os.path.basename(f), len(dim), dim[:5])
    print("pilas:", total, "| con celdas de aparicion a 0:", bad_spawn, "| con celdas andables < 8:", bad_dim)
    return 1 if (bad_spawn or bad_dim or not total) else 0


if __name__ == "__main__":
    sys.exit(main())
