# Development Notes (Minecraft 26.3 / Fabric)

## Environment

- Target: **Minecraft 26.3**
- Java: **25** (`tasks.withType(JavaCompile).configureEach { it.options.release = 25 }`)
- Mod loader: **Fabric Loader 0.20.1+**
- API: **Fabric API 0.169.0+26.3**
- Loom: **net.fabricmc.fabric-loom 1.19-SNAPSHOT** (unobfuscated/official names for 26.x)

Check latest versions at https://fabricmc.net/develop/.

## Common commands

```bash
./gradlew build          # Compile and package
./gradlew runClient      # Launch dev client
./gradlew runServer      # Launch dev server
./gradlew genSources     # Generate Minecraft sources for IDE navigation
./gradlew --refresh-dependencies
```

## World generation workflow (Fabric)

World generation changes are primarily data-driven (JSON/data packs) plus Java registration for custom pieces. Typical areas:

- **Biomes / biome modification**: use Fabric Biome Modification API to add features, structures, carvers, or spawn settings to existing biomes.
- **Density functions / noise / terrain**: data pack/worldgen resources under `data/<namespace>/worldgen/`.
- **Features / structures**: register custom `Feature`/`Structure` types in Java, then reference via worldgen JSON and biome modifiers.
- **Data generation**: consider Fabric Data Generation API for reproducible worldgen JSON (not enabled in this template yet).

Useful docs:
- https://docs.fabricmc.net/develop/
- https://docs.fabricmc.net/develop/world-generation/
- https://fabricmc.net/develop/ (version/dependency reference)

## Project conventions

- Mod ID: `trapicheocity` (keep stable; used in resource paths and identifiers).
- Use `TrapicheoCity.id("name")` for identifiers.
- Common code goes in `src/main/java`; client-only code in `src/client/java`.
- Keep mixins minimal and scoped; prefer Fabric API hooks where available.

## Adding a new worldgen feature (checklist)

1. Implement/register the feature or placement logic in Java (common source set).
2. Add worldgen JSON (configured/placed feature, etc.) under `src/main/resources/data/trapicheocity/worldgen/`.
3. Wire it into biomes via a biome modifier (data or Fabric API).
4. Run `./gradlew runClient` and create a new test world / use `/locate` or `/place` for validation.
5. Verify server-side behavior with `./gradlew runServer`.
