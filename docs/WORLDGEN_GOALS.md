# Worldgen refactor goals / status

Tracks the active objective: implement the architecture in `city-worldgen-architecture.md` from phase 1 through phase 5.

- [x] Phase 1 - layout and chunk definitions: `CityConfig`, `CityLayout`, `ChunkPlan`, four orientations, reusable street/mesa/intersection types.
- [x] Phase 2 - layer-based terrain: `ChunkBaseGenerator`, solid/air/street/mesa generators, procedural stairs as column override, biome mask, thin terrain mixin adapter.
- [x] Phase 3 - first template and placement engine: NBT lamp template, `AssetDefinition`, `AssetCatalog`, `AssetPlacement`, `AssetPlacer`, `FixedScatter`, decoration adapter, rotation/pivot/bounds/biome validation.
- [x] Phase 4 - replace old lamps: legacy `isLamp/getLamp` removed from terrain mixin; eight fixed lamp placements per straight street chunk; same absolute Y; daylight detector state moved into the NBT template.
- [x] Phase 5 - extend asset library: bench/bin/statue templates registered in catalog; independent fixed bench/bin/statue scatters; `GridScatter` and deterministic `RandomScatter` available; collision policy applied in registration order.

## Repeatable status checks

```bash
./gradlew build --offline
./gradlew runCityValidate --offline   # dev Fabric server, fresh world in run-validate/
```

The validator runs on `ServerLifecycleEvents.SERVER_STARTED` when the JVM flag
`-Dtrapicheo.validate=true` is set (wired by the `cityValidate` Loom run config).
It force-loads fresh CITY chunks and writes `[city-validate]` lines to the server log.

### Unit-style checks (no world generated)

Run with a temporary harness against `build/classes/java/main` and the runtime classpath:

- negative coordinate chunk/local mapping
- all 256 canonical positions in all four orientations are bijective and invertible
- inward facing resolves correctly in all four orientations
- stair geometry at mesa corners
- deterministic procedural GROUND sampling for street/mesa/stair columns
- fixed lamp scatter: eight deterministic requests
- random scatter: deterministic for seed, independent by salt
- all NBT structure files load through `StructureTemplate.load`
- NBT anchor stays fixed under all four template rotations

### In-game validation (real dev-server chunks)

Last run: `VALIDATION COMPLETE - ALL CHECKS PASSED` (see `/tmp/opencode/city-tests/runCityValidate-final.log`).

- [x] Terrain parity: street/sidewalk, intersection, mesa terrace and stair surfaces match `CityLayout` (0 mismatches across sampled chunks).
- [x] Both street axes: EAST-oriented X-streets and SOUTH-oriented Z-streets checked at positive and negative chunk coordinates.
- [x] Stairs: 45 procedural stair columns in the sampled mesa chunk, all matching layout surfaces.
- [x] Templates: eight unlit redstone lamps with `inverted=true` daylight detectors above them in every straight street chunk; exactly eight lamps per chunk (one decoration pass).
- [x] Other assets: both benches, bin and statue verified at their canonical anchors for EAST and SOUTH orientations.
- [x] Daylight detector behavior: detector block state is `inverted=true` after real chunk generation and after `/place template`.
- [x] `/place template trapicheocity:city/lamp <x> <y> <z>`: server reported `Loaded template "trapicheocity:city/lamp"`; lamp and detector blocks appeared.
- [x] Chunk seams: X and Z street seams continuous (0 mismatches); neighbor chunks decorated exactly once.
- [x] CITY/non-CITY boundaries: outside chunk excluded by the biome mask, not flattened, and contains zero city assets.
- [x] Once-per-chunk execution: per-chunk counters are `base=1 decoration=1` for each loaded chunk.
- [x] WEST/NORTH transforms: exercised by the standalone all-orientation bijection/inverse checks (the world uses EAST/SOUTH street orientations).

## Remaining (not automatable here)

- Manual visual inspection in a graphical client (`./gradlew runCity`) for aesthetics and lighting.
- Byte-for-byte comparison against a pre-refactor fixed-seed world: the original hardcoded terrain logic was never committed, so no baseline save exists in this repository. Parity is instead verified against `CityLayout`, which preserves the legacy predicates and constants.
