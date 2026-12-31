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

* `CitySites` decide por celda (80 x 80, núcleo de 96 x 96 con las calles este y sur) si es ciudad (apta: región city y nivel muy holgado; el interior de una zona de celdas aptas se acepta sin mirar el relieve, el borde pide margen). Antes: al menos 6 de 9 muestras del
  núcleo en la región city de TerraBlender, terreno parejo y a su nivel (profundidad climática), poca agua alrededor y ningún risco
  a más de 24 bloques sobre la calle en el borde del margen (densidad real del terreno). Todo o nada. Es función pura de la semilla y
  hay una por mundo (`RandomStateMixin`), compartida por los hilos de generación: no lee chunks.
* `CityBiomeSnap` + `CityBiomeSnapMixin` (sobre `MultiNoiseBiomeSource`): solo el núcleo y 4 bloques son bioma city. En el resto del
  margen, y donde la región city no es ciudad, sale el bioma que Minecraft pondría con ese clima: el bosque, la nieve o el desierto
  llegan hasta la acera.
* `SkirtGenerator` + `CitySkirtMixin`: en el margen (32 bloques, esquinas redondeadas) la altura va con una curva suave de la acera (y = 65)
  al terreno natural, y la columna se mueve con su propia capa de superficie. En la 26.3 `buildTerrain` hace terreno, superficie y cuevas de una vez:
  el margen se engancha al final de `buildSurface`, y las cuevas excavadas después no lo tocan.
* `CityStructuresMixin`: las estructuras de superficie (aldeas, campamentos, templos...) que pisarían una ciudad no salen.
* `StreetTrim`: raíces, ramas y hojas de los árboles del margen que asoman a la calle a la altura de paso se quitan; las copas pueden volar por encima.
* Pruebas sin ventana ni EULA: `./gradlew runGameTest` crea un overworld natural (`NaturalWorld`) por semilla y `CityAudit` cuenta
  farolas partidas, vegetación y estructuras en la ciudad, agua cortada, tierra cruda, roca pelada en el margen y mesetas cortadas; otra prueba
  genera la misma ciudad con los chunks en orden contrario. Más semillas y plano cenital (PNG) de cada ciudad:
  `JAVA_TOOL_OPTIONS="-Dfabric-api.gametest.filter=*:*natural_cities* -Dtrapicheo.seeds=1,2,3 -Dtrapicheo.cells=4 -Dtrapicheo.radius=6000 -Dtrapicheo.map=/tmp/planos" ./gradlew runGameTest`
  (con `*dump_sites*` escribe `cells.csv`, para ajustar umbrales).
* Con ventana: `./gradlew -Dtour=bordes -Dseed=5 runCity` recorre el borde de las cuatro ciudades más cercanas y guarda
  capturas en `run-city/screenshots` (`-Dtour=true`: edificios y patio).
