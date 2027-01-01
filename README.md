# Trapicheo City

A Fabric world generation mod for **Minecraft 26.3** (Java 25).

This repository is initialized from the official Fabric example mod structure for 26.3 and configured for the `trapicheocity` mod ID.

## Requirements

- **Java 25 (JDK 25)** for Minecraft 26.3 development
- A Java-capable IDE (IntelliJ IDEA recommended)
- Git

> Fabric's 26.3 setup uses the unobfuscated (Mojang-mapped) Loom plugin (`net.fabricmc.fabric-loom`).

## Project layout

```
.
├── build.gradle
├── gradle.properties
├── settings.gradle
├── src/
│   ├── main/
│   │   ├── java/com/trapicheocity/        # Common/server-side mod code
│   │   └── resources/
│   │       ├── fabric.mod.json             # Mod metadata
│   │       ├── trapicheocity.mixins.json   # Common mixins
│   │       └── assets/trapicheocity/       # Mod assets (icon, textures, etc.)
│   └── client/
│       ├── java/com/trapicheocity/client/  # Client-only entrypoint
│       ├── java/com/trapicheocity/mixin/client/ # Client mixins
│       └── resources/
│           └── trapicheocity.client.mixins.json
└── docs/
    └── DEVELOPMENT.md
```

## Quick start

```bash
# Build the mod
./gradlew build

# Run a development client
./gradlew runClient

# Run a dedicated development server
./gradlew runServer
```

The built jar will be in `build/libs/` (use the jar without `-sources` for running).

## Mod details

- **Mod ID:** `trapicheocity`
- **Package:** `com.trapicheocity`
- **Entrypoints:** `com.trapicheocity.TrapicheoCity` (main), `com.trapicheocity.client.TrapicheoCityClient` (client)
- **Minecraft:** `26.3`
- **Fabric Loader:** `>=0.20.1`
- **Fabric API:** `0.169.0+26.3`

## World generation

This mod is intended for world generation work. See [`docs/DEVELOPMENT.md`](docs/DEVELOPMENT.md) for the recommended workflow and Fabric worldgen reference points.

### Tamaño de las zonas de ciudad (`config/trapicheocity.json`)

Se crea solo al primer arranque (también en servidor dedicado). Se lee antes de registrar el bioma, así que hay que reiniciar para cambiarlo.

| Clave | Rango | Por defecto | Efecto |
|---|---|---|---|
| `biome_extent` | 1..5 | 3 | Ensancha los rangos de clima del bioma `trapicheocity:city`. 1 = el estrecho de antes; 2 = erosión 1..3; 3 = + `NEAR_INLAND` y más variantes de weirdness; 4 = erosión 1..4; 5 = weirdness casi completa. A más nivel, zonas de ciudad más grandes y más frecuentes. |
| `region_weight` | 1..10 | 4 | Peso de la región en TerraBlender (frecuencia general). |

Valores fuera de rango se acotan; un JSON roto usa los valores por defecto. Un archivo antiguo (sin `settings_version`) con 1 / 2 se pasa solo a los nuevos valores por defecto 3 / 4.
**Solo afecta a chunks nuevos**: lo ya generado no cambia. Además, cambiar el ajuste cambia el mapa de biomas, así que la misma semilla no da el mismo mundo con ajustes distintos (el servidor y los jugadores que se conecten deben usar los mismos).

**Ciudad grande y continua.** El núcleo de cada celda se reconstruye entero (se aplana lo que haya), así que dentro de una zona de ciudad el relieve ya no descarta celdas: una celda es ciudad si su núcleo cae en la región city y no está bajo el mar o un lago (el agua se queda). Las celdas del borde exterior de la zona sí necesitan un margen razonable (talud de hasta 60 bloques, poca agua). Con los valores por defecto, el ~89 % de las celdas de tierra firme dentro de la región son ciudad (antes ~6 %), en manchas de unos 500-700 bloques de ancho, como un bioma normal.
Para medirlo: `tools/city_map/analyze.py` (ver su cabecera; el volcado lo hace la prueba `mapSites`).

## License

Template/configuration files are based on the Fabric example mod (CC0-1.0). See `LICENSE`.
