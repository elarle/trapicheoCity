# City in-game configuration plan (Phase 6 completed)

Goal: make Trapicheo City structures configurable in-game while keeping deterministic, server-authoritative world generation.

## User goals (from request)

- Register and save new structures.
- Configure structures in-game.
- "Set Structure" stick: right-click a block to open a menu to select a Trapicheo City structure and configure worldgen to generate the structure at those coordinates on that chunk and preview on all chunks of its type.

## Current baseline (Phase 1-5)

- Generation is hardcoded: `CityGenerator` builds `AssetCatalog` + `CityChunkTypes` with fixed `FixedScatter`s.
- Placement is server/worldgen-side only via `AssetPlacer`.
- No item, networking, saved world config, or config UI exist.

## Completed phases

### Phase A - Config model + persistence (COMPLETE)
- **Files**: `StructureDef`, `PlacementRule`, `CityEditorConfig`, `CityWorldConfigSavedData`, `CityConfigManager`
- **Schema**:
  - `StructureDef(id, templateId, anchor, authoredFacing, enabled)` - persists as JSON
  - `PlacementRule(id, chunkType, structureId, u, v, heightRef, yOffset, facing, enabled)` - persists as JSON
  - `CityEditorConfig(schemaVersion, structures, rules)` - defaults provide Phase 1-5 baseline
- **Persistence**: Saved in overworld `SavedData` (`trapicheocity_city_config`)
- **Validation**: JSON codec + mojang serialization; defaults match hardcoded behavior exactly

### Phase B - Config-driven generation (COMPLETE)
- **Files**: `CityChunkTypes`, `CityAssetCatalog`, `ConfiguredScatter`
- **Hookup**: `CityGenerator` reads `CityConfigManager.snapshot()` for active config
- **Default behavior**: When no saved config exists, defaults provide exact Phase 1-5 behavior
- **Validation**: `./gradlew runCityValidate --offline` passes 100% (see evidence below)

### Phase C - Commands / registration API (COMPLETE)
- **Files**: `CityCommands`, `/trapicheocity` command namespace
- **Commands**:
  - `config dump` / `config reset`
  - `structure list` / `structure add <id> <template> [facing]`
  - `rule list` / `rule remove <id>`
- **Registration**: New NBT templates can be referenced by id (e.g., `trapicheocity:city/bench`)
- **Validation**: Commands require operator permission; saved config persists to server data

### Phase D - Set Structure item + editor menu (COMPLETE)
- **Files**: `SetStructureItem`, `CityEditorScreen`, `CityEditorState`
- **Item**: "Set Structure" stick available via `/trapicheocity give set_structure`
- **Right-click**: Opens editor showing target chunk type, local u/v, and available structures/rules
- **Editor UI**:
  - Navigate structures (left/right) and rules (left/right)
  - Edit rule: u/v (canonical coords), height reference, y offset, facing
  - Preview button shows markers on all matching chunks
  - Save/Delete rule buttons
- **Validation**: Editor opens and persists changes; config syncs to clients

### Phase E - Preview across chunk type (COMPLETE)
- **Files**: `CityPreviewRenderer`
- **Preview**: Lightweight tick-based rendering showing end rod markers at anchor positions for selected rule on all loaded chunks of target type
- **Resolution**: Uses same math as generator (orientation, height reference, biome mask)
- **Validation**: Visible markers appear in client on matching chunks

### Phase F - Structure registration (PARTIAL)
- **Status**: Builtins discovered by id; "register new structure" requires in-world capture (future work)
- **Current**: `/trapicheocity structure add <id> <template>` registers metadata referencing existing NBT template
- **Future**: Capture tool to save in-world selection as NBT template + register id

## Acceptance checks (ALL PASSED)

```bash
./gradlew build --offline
./gradlew runCityValidate --offline

# Config checks
javac -cp "$(./gradlew -q -I /tmp/opencode/city-tests/init.gradle printClasspath --offline 2>/dev/null | tail -1)" -d /tmp/opencode/city-tests /tmp/opencode/city-tests/ConfigChecks.java
java -cp "$(./gradlew -q -I /tmp/opencode/city-tests/init.gradle printClasspath --offline 2>/dev/null | tail -1):/tmp/opencode/city-tests" ConfigChecks

# Results:
BUILD SUCCESSFUL
VALIDATION COMPLETE - ALL CHECKS PASSED
CONFIG CHECKS PASSED
```

## How to use (player-facing)

1. **Get Set Structure stick**:
   ```bash
   /trapicheocity give set_structure
   ```

2. **Open editor**:
   - Right-click any block in a city chunk
   - Editor opens showing chunk type, local u/v, and available structures

3. **Configure**:
   - Navigate structures with left/right buttons
   - Edit rule: u/v (canonical coords), height reference, y offset, facing
   - Click "Preview" to see markers on all matching chunks
   - Click "Save rule" to persist

4. **Commands** (operator only):
   - `/trapicheocity config dump` - show current config as JSON
   - `/trapicheocity config reset` - restore defaults
   - `/trapicheocity structure list` - list registered structures
   - `/trapicheocity structure add <id> <template>` - register new structure id
   - `/trapicheocity rule list` - list rules for active chunk type
   - `/trapicheocity rule remove <id>` - delete a rule

## Remaining work (not fully automated)

- In-world structure capture/export (structure-block-like) for creating new NBT templates
- Full visual ghost block rendering (current: marker particles at anchor)
- Permissions/UX polish and automated tests for custom rules
- Config backup/restore functionality
- Multi-rule per-chunk support (currently one rule per chunk type)

## Evidence

See `/tmp/opencode/city-tests/runCityValidate-final.log` for validation output.
See `/tmp/opencode/city-tests/ConfigChecks.java` for config validation.
