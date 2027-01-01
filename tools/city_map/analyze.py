#!/usr/bin/env python3
"""Analiza el volcado de CityNaturalTests.mapSites: tamano de los parches del bioma city frente a los biomas normales,
razon de rechazo por celda y mapa ASCII (+ PNG). Uso: python3 -I analyze.py <dir> [--ascii] [--png]
Generar el volcado:
  JAVA_TOOL_OPTIONS="-Dfabric-api.gametest.filter=*:*map_sites* -Dtrapicheo.seeds=1,2,3,4 -Dtrapicheo.radius=3000 -Dtrapicheo.map=<dir>" ./gradlew runGameTest
"""
import glob, math, os, re, struct, sys, zlib
from collections import Counter, deque

STEP = 20  # bloques por muestra de la rejilla
SYM = {"OK": "#", "NO_REGION": ".", "FEW_SAMPLES": "f", "ROUGH": "r", "TOO_LOW": "l", "TOO_HIGH": "h", "RING_HIGH": "g", "WET": "w", "CLIFF": "k", "SMALL": "s"}


def components(grid, same):
    h, w = len(grid), len(grid[0])
    seen = [[False] * w for _ in range(h)]
    out = []
    for y in range(h):
        for x in range(w):
            if seen[y][x]:
                continue
            key = same(grid[y][x])
            seen[y][x] = True
            q = deque([(x, y)])
            n = 0
            x0 = x1 = x; y0 = y1 = y
            while q:
                cx, cy = q.popleft(); n += 1
                x0 = min(x0, cx); x1 = max(x1, cx); y0 = min(y0, cy); y1 = max(y1, cy)
                for nx, ny in ((cx + 1, cy), (cx - 1, cy), (cx, cy + 1), (cx, cy - 1)):
                    if 0 <= nx < w and 0 <= ny < h and not seen[ny][nx] and same(grid[ny][nx]) == key:
                        seen[ny][nx] = True; q.append((nx, ny))
            out.append((key, n * STEP * STEP, (x1 - x0 + 1) * STEP, (y1 - y0 + 1) * STEP, x0, y0, x1, y1))
    return out


def stats(comps):
    if not comps:
        return "sin parches"
    # no cuenta los parches cortados por el borde del mapa ni los de menos de 4 muestras
    areas = sorted(c[1] for c in comps)
    tot = sum(areas)
    # diametro equivalente ponderado por area (lo que ve quien camina): sqrt(area)
    wd = sum(a * math.sqrt(a) for a in areas) / tot
    med = areas[len(areas) // 2]
    return "n=%d  diam. medio ponderado=%d  mediana=%d  mayor=%d (diam. equiv., bloques)" % (len(areas), wd, math.sqrt(med), math.sqrt(areas[-1]))


def png(path, rows, palette):
    h, w = len(rows), len(rows[0])
    raw = b"".join(b"\0" + bytes(c for ch in r for c in palette.get(ch, (90, 90, 90))) for r in rows)
    def chunk(t, d):
        c = struct.pack(">I", len(d)) + t + d
        return c + struct.pack(">I", zlib.crc32(t + d) & 0xFFFFFFFF)
    with open(path, "wb") as f:
        f.write(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, 2, 0, 0, 0)) + chunk(b"IDAT", zlib.compress(raw)) + chunk(b"IEND", b""))


def main():
    d = sys.argv[1]
    want_ascii = "--ascii" in sys.argv
    want_png = "--png" in sys.argv
    tot_in = tot_ok = 0
    tot_land = [0, 0]
    for gf in sorted(glob.glob(os.path.join(d, "grid_*.txt"))):
        seed = re.search(r"grid_(.+)\.txt", gf).group(1)
        grid = [l.rstrip("\n") for l in open(gf)]
        print("=== semilla", seed, "mapa %dx%d bloques" % (len(grid[0]) * STEP, len(grid) * STEP))
        city = components(grid, lambda c: c in "CS")
        city = [c for c in city if c[0]]
        print("  region city:   ", stats(city))
        sel = [c for c in components(grid, lambda c: c == "S") if c[0]]
        print("  ciudad real (celdas elegidas):", stats(sel))
        van = components(grid, lambda c: c)
        van = [c for c in van if c[0] not in "CS"]
        print("  biomas normales:", stats(van))
        cells = {}
        depths = []
        wets = []
        for l in list(open(os.path.join(d, "cells_%s.csv" % seed)))[1:]:
            ix, iz, v, sel, n, dmin, dmax, wr, hmin, hmax = (l.strip().split(",") + ["0", "0", "0"])[:10]
            if v == "WET": wets.append((int(wr), int(hmin), int(hmax)))
            cells[(int(ix), int(iz))] = v
            if v != "NO_REGION" and int(n) >= 6:
                depths.append(((float(dmin) + float(dmax)) / 2, float(dmax) - float(dmin)))
        cnt = Counter(cells.values())
        inside = sum(n for v, n in cnt.items() if v != "NO_REGION")
        tot_in += inside; tot_ok += cnt["OK"]
        land = inside - cnt["WET"] - cnt["FEW_SAMPLES"]
        tot_land[0] += land; tot_land[1] += cnt["OK"]
        print("  sin mar/lago (WET) ni bordes finos de region (FEW_SAMPLES): %d celdas, ciudad %.0f%%" % (land, 100 * cnt["OK"] / max(1, land)))
        print("  celdas con el centro en region city: %d, ciudad: %d (%.0f%%); rechazos: %s" % (inside, cnt["OK"], 100 * cnt["OK"] / max(1, inside), {k: v for k, v in cnt.items() if k not in ("OK", "NO_REGION")}))
        if depths and "--depth" in sys.argv:
            ms = sorted(d[0] for d in depths); rs = sorted(d[1] for d in depths)
            q = lambda a, f: a[int(f * (len(a) - 1))]
            print("  profundidad media p5/p25/p50/p75/p95: " + " ".join("%.3f" % q(ms, f) for f in (.05, .25, .5, .75, .95)))
            print("  rango en el nucleo p5/p25/p50/p75/p95: " + " ".join("%.3f" % q(rs, f) for f in (.05, .25, .5, .75, .95)))
        if wets and "--depth" in sys.argv:
            print("  WET: muestras reales bajo el mar (de 25) p25/p50/p75: %s; altura max natural p50: %d" % (
                " ".join(str(sorted(w[0] for w in wets)[int(f * (len(wets) - 1))]) for f in (.25, .5, .75)), sorted(w[2] for w in wets)[len(wets) // 2]))
        xs = [k[0] for k in cells]; zs = [k[1] for k in cells]
        if want_ascii:
            for iz in range(min(zs), max(zs) + 1):
                print("  " + "".join(SYM[cells[(ix, iz)]] for ix in range(min(xs), max(xs) + 1)))
        if want_png:
            pal = {"#": (200, 60, 60), ".": (60, 110, 60)}
            rows = []
            for iz in range(min(zs), max(zs) + 1):
                rows.append("".join(SYM[cells[(ix, iz)]] for ix in range(min(xs), max(xs) + 1)))
            png(os.path.join(d, "cells_%s.png" % seed), [r for r in rows for _ in range(6)] and [("".join(ch * 6 for ch in r)) for r in rows for _ in range(6)],
                {"#": (210, 50, 50), ".": (70, 120, 70), "w": (50, 80, 200), "r": (230, 170, 40), "h": (150, 100, 60), "g": (190, 140, 90), "k": (120, 0, 120), "f": (160, 200, 80), "l": (60, 160, 200)})
        if city:
            big = max(city, key=lambda c: c[1])
            print("  parche city mayor: bbox bloques x[%d..%d] z[%d..%d]; centro aprox (%d, %d)" % (
                big[4] * STEP - len(grid[0]) * STEP // 2, big[6] * STEP - len(grid[0]) * STEP // 2,
                big[5] * STEP - len(grid) * STEP // 2, big[7] * STEP - len(grid) * STEP // 2,
                (big[4] + big[6]) * STEP // 2 - len(grid[0]) * STEP // 2, (big[5] + big[7]) * STEP // 2 - len(grid) * STEP // 2))
    print("TOTAL tierra firme dentro de la region: %d celdas, ciudad %.0f%%" % (tot_land[0], 100 * tot_land[1] / max(1, tot_land[0])))
    print("TOTAL celdas en region: %d, ciudad: %d (%.0f%%)" % (tot_in, tot_ok, 100 * tot_ok / max(1, tot_in)))


main()
