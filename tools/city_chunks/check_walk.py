#!/usr/bin/env python3
"""Comprueba que un jugador (1,8 de alto, escalones de medio bloque, escaleras solo en el sentido de subida) puede ir
desde la acera hasta la azotea y hasta la celda de cada aldeano de los edificios generados. Modela tambien la exigencia del
pathfinding del motor al saltar un escalon (ver CityBuildingGameTests, que es la prueba de verdad).

Uso:  python3 -I tools/city_chunks/check_walk.py        (sale con codigo 1 si algo no se alcanza)
"""
import collections
import gzip
import json
import os
import struct
import sys

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
PISOS = os.path.join(ROOT, "src/main/resources/data/trapicheocity/structure/city/pisos")
VILL = json.load(open(os.path.join(ROOT, "src/main/resources/data/trapicheocity/city/chunks/villagers.json")))

PASS = ("air", "door", "lantern", "potted_", "poppy", "dandelion", "cornflower", "azure_bluet", "carpet", "pressure_plate",
        "trapdoor", "torch", "cake", "tulip", "bush", "wildflowers")  # sin colision que importe (trampillas: abiertas)
DIRS = {"north": (0, -1), "south": (0, 1), "east": (1, 0), "west": (-1, 0)}


def read_nbt(path):
    d = gzip.open(path).read()
    pos = [0]

    def rd(fmt):
        size = struct.calcsize(fmt)
        v = struct.unpack_from(fmt, d, pos[0])
        pos[0] += size
        return v[0]

    def rstr():
        n = rd(">H")
        s = d[pos[0]:pos[0] + n].decode()
        pos[0] += n
        return s

    def payload(t):
        if t in (1, 2, 3, 4, 5, 6):
            return rd({1: ">b", 2: ">h", 3: ">i", 4: ">q", 5: ">f", 6: ">d"}[t])
        if t == 7:
            n = rd(">i")
            pos[0] += n
        if t == 8:
            return rstr()
        if t == 9:
            it = rd(">b")
            n = rd(">i")
            return [payload(it) for _ in range(n)]
        if t == 10:
            r = {}
            while True:
                tt = rd(">b")
                if tt == 0:
                    return r
                k = rstr()
                r[k] = payload(tt)
        if t == 11:
            n = rd(">i")
            pos[0] += 4 * n
        if t == 12:
            n = rd(">i")
            pos[0] += 8 * n
        return None

    t = rd(">b")
    rstr()
    return payload(t)


def load(name, dy):
    r = read_nbt(os.path.join(PISOS, name + ".nbt"))
    pal = r["palette"]
    out = {}
    for b in r["blocks"]:
        st = pal[b["state"]]
        x, y, z = b["pos"]
        out[(x, y + dy, z)] = (st["id"].split(":")[1], st.get("properties", {}))
    return out, r["size"][1]


def height(blk):
    """Altura de la colision (0 = no estorba)."""
    if blk is None:
        return 0.0
    name, props = blk
    if name in ("air", "cave_air", "light") or any(name.endswith(k) or k in name for k in PASS if k != "trapdoor") and "stairs" not in name:
        return 0.0
    if "trapdoor" in name:
        return 0.0 if props.get("open") == "true" else 0.2
    if name.endswith("_slab"):
        return 0.5 if props.get("type") == "bottom" else 1.0
    if name.endswith("_bed"):
        return 0.5
    if name.endswith(("_fence", "_wall", "_fence_gate")):
        return 1.5
    return 1.0


class Walk:
    def __init__(self, grid, top):
        self.g = grid
        self.top = top

    def h(self, x, y, z):
        return height(self.g.get((x, y, z)))

    def surfaces(self, x, z):
        out = []
        for y in range(-1, self.top + 2):
            h = self.h(x, y, z)
            if h > 0:
                out.append((y + h, y))
        return out

    def clear(self, x, z, s, ysup):
        """Libre de s a s+1,8 en la columna, salvo el bloque que sostiene."""
        for y in range(int(s) - 1, int(s + 1.8) + 2):
            if y == ysup:
                continue
            h = self.h(x, y, z)
            if h > 0 and y < s + 1.8 - 1e-6 and y + h > s + 1e-6:
                return False
        return True

    def column_free(self, x, z, lo, hi):
        """Sin colision en la columna (x, z) entre las alturas lo y hi (sin contar el suelo que pisa en lo)."""
        for y in range(int(lo) - 1, int(hi) + 1):
            h = self.h(x, y, z)
            if h > 0 and y < hi - 1e-6 and y + h > lo + 1e-6:
                return False
        return True

    def moves(self, st):
        x, z, s = st
        for d, (dx, dz) in DIRS.items():
            nx, nz = x + dx, z + dz
            for s1, ysup in self.surfaces(nx, nz):
                rise = s1 - s
                blk = self.g.get((nx, ysup, nz))
                stair = blk is not None and "stairs" in blk[0] and blk[1].get("half") == "bottom"
                if rise > 0.5 + 1e-6:
                    if not (stair and blk[1].get("facing") == d and rise <= 1.0 + 1e-6):
                        continue
                if rise < -3.5:
                    continue
                if not self.clear(nx, nz, s1, ysup):
                    continue
                if rise > 0.5 + 1e-6 and not self.column_free(x, z, s, s1 + 1.95):
                    continue  # el pathfinding del motor exige aire sobre la celda de salida de un salto hasta 1,95 sobre el destino
                yield (nx, nz, s1)


def reach(grid, top, start):
    w = Walk(grid, top)
    seen = {start}
    q = collections.deque([start])
    while q:
        st = q.popleft()
        for nx in w.moves(st):
            if nx not in seen:
                seen.add(nx)
                q.append(nx)
    return seen


def stack(fam, bajo, medio, n_medio, azotea):
    grid, y = {}, 0
    names = []
    g, h = load(f"{fam}_bajo_{bajo}", y)
    grid.update(g)
    names.append((f"{fam}_bajo_{bajo}", y))
    y += h
    for _ in range(n_medio):
        g, h = load(f"{fam}_medio_{medio}", y)
        grid.update(g)
        names.append((f"{fam}_medio_{medio}", y))
        y += h
    g, h = load(f"{fam}_azotea_{azotea}", y)
    grid.update(g)
    return grid, y + h, y, names


def main():
    bad = 0
    for fam in ("ladrillo", "arena", "blanco", "gris"):
        for corner in (False, True):
            medio = "esquina" if corner else "middle"
            azotea = medio
            bajos = ["esquina", "esquina_b", "esquina_c"] if corner else \
                ["middle_plain", "middle_plain_b", "middle_pasaje", "middle_tienda_panaderia", "middle_tienda_chuches",
                 "middle_tienda_bar", "middle_armeria"]
            for bajo in bajos:
                for n_medio in (1, 3):
                    for mv in ("", "_b", "_c"):
                        grid, top, roof_y, names = stack(fam, bajo, medio + mv, n_medio, azotea)
                        dx = 13 if corner else 8
                        start = (dx, 2, 1.0)
                        seen = reach(grid, top, start)
                        label = f"{fam} {bajo} +{n_medio}x{medio + mv}"
                        if not any(s[2] >= roof_y + 1 - 1e-6 and 4 <= s[1] <= 15 for s in seen):
                            print("NO LLEGA A LA AZOTEA:", label)
                            bad += 1
                        cells = {(x, z, y) for (x, z, s) in seen for y in [s]}
                        for nm, oy in names:
                            for c in VILL.get("city/pisos/" + nm, {}).get("cells", []):
                                x, y, z = c[0], c[1] + oy, c[2]
                                if not any(abs(s[2] - y) < 1e-6 and s[0] == x and s[1] == z for s in seen):
                                    print("ALDEANO SIN ACCESO:", label, nm, c)
                                    bad += 1
    print("fallos:", bad)
    return 1 if bad else 0


if __name__ == "__main__":
    sys.exit(main())
