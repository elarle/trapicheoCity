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

## Ciudades enteras y empalme con el terreno (`worldgen/city/site`)

El bioma city ya no sale recortado de la climática (cortaba mesetas, patios y calles por la mitad y dejaba muros de tierra):

* `CitySites` decide por celda (80 x 80, núcleo de 96 x 96 con las calles este y sur) si es ciudad: al menos 6 de 9 muestras del
  núcleo en la región city de TerraBlender, y terreno parejo y a su nivel (profundidad climática, umbrales calibrados con mundos
  reales: `calibrateSites` en `CityNaturalTests`). Todo o nada.
* `CityBiomeSnap` + `CityBiomeSnapMixin` (sobre `MultiNoiseBiomeSource`): núcleo y margen de 32 bloques = bioma city; las regiones
  city que no son ciudad se rellenan con llanura.
* `SkirtGenerator`: en el margen (etapa de terreno) la altura baja o sube con una curva suave desde la acera (y = 65) al terreno
  natural; la capa de superficie del motor pone hierba. `SkirtCleanup` quita hojas, troncos y lianas de árboles de vanilla que caen
  del chunk vecino (al decorar cualquier chunk contiguo, sin depender del orden de generación).
* Pruebas sin ventana ni EULA: `./gradlew runGameTest` crea un overworld natural (`NaturalWorld`, preset normal + TerraBlender +
  mixins) por semilla y `CityAudit` cuenta farolas partidas, vegetación de vanilla, agua cortada, tierra cruda en calles, mesetas
  cortadas por el bioma y escalones del margen. Más semillas y ciudades:
  `JAVA_TOOL_OPTIONS="-Dfabric-api.gametest.filter=*:*natural_cities* -Dtrapicheo.seeds=1,2,3 -Dtrapicheo.cells=4 -Dtrapicheo.radius=6000" ./gradlew runGameTest`.
