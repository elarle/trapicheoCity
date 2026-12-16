# City in-game configuration plan

Goal: make Trapicheo City structures configurable in-game while keeping deterministic, server-authoritative world generation.

## User goals (from request)

- Register and save new structures.
- Configure structures in-game.
- "Set Structure" stick: right-click a block to open a menu to select a Trapicheo City structure and configure worldgen to generate it at those coordinates on that chunk, preview on all chunks of its type (taking facing into account).

## Current baseline

- Phase 1-5 engine exists (`worldgen/city/*`) with hardcoded defaults.
- `CityGenerator` uses `AssetCatalog` + `CityChunkTypes` + fixed scatters.
- `AssetPlacer` already validates template bounds, biome mask, rotation and anchor.
- No item/command/network/config persistence for editor.

## Phases

### Phase A - Config model + persistence (complete in this branch)
- Add versioned config model:
  - `StructureDef(id, templateId, anchor, authoredFacing, enabled)`
  - `PlacementRule(id, chunkType, structureId, u, v, heightRef, yOffset, facing, enabled)`
  - `CityEditorConfig(schemaVersion, structures, rules)`
- Store config in overworld `SavedData` (`CityWorldConfigSavedData`).
- Seed default config from current hardcoded placements so behavior is unchanged.
- Provide snapshot access for generation.

### Phase B - Config-driven generation (complete in this branch)
- Build `AssetCatalog` from configured structure defs.
- Build per-chunk-type scatters from enabled placement rules.
- `CityGenerator` reads config snapshot (defaults when no saved config).
- Keep validation/placement rules in `AssetPlacer`.
- Evidence: existing headless validator passes with same placements.

### Phase C - Commands / registration API (complete in this branch)
- Add `/trapicheocity` commands:
  - `config dump` / `config reset`
  - `structure list` / `structure add <id> <templateId> [facing]`
  - `rule list` / `rule add ...` / `rule remove <id>` / `rule setpos <id> <u> <v>`
- Commands mutate saved config (server-authoritative) and sync to clients.
- "Register and save new structures": structure definitions are persisted in saved config and can reference existing NBT templates (`trapicheocity:city/<name>`), including templates added to data pack/resources.

### Phase D - Set Structure item + editor menu (complete MVP)
- Add `Set Structure` stick item.
- Right-click block: server computes target chunk/type/local u/v and opens editor.
- Client screen lists structures/rules for the chunk type, edits selected rule, saves via C2S packet.
- S2C packets carry config snapshot and editor context.

### Phase E - Preview across chunk type (complete MVP)
- Client preview renderer shows selected rule's anchor/bounds in nearby loaded chunks of the same chunk type.
- Preview uses same orientation/facing/height resolution as generation.
- Server applies saved rules to newly generated chunks; command/button can re-apply to loaded chunks (best-effort).

### Phase F - Follow-ups (not fully automated here)
- In-world structure capture/export UI (structure-block-like) for creating new NBTs.
- Full visual ghost block preview (current MVP uses outline/marker preview).
- Permissions/UX polish and more automated tests.

## Acceptance checks

- `./gradlew build --offline` passes.
- `./gradlew runCityValidate --offline` still passes (default config parity).
- `/trapicheocity config dump` shows default rules.
- Giving/using Set Structure stick opens editor and saving a rule updates config.
- Preview renders for matching loaded chunk types.
