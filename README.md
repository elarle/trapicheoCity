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

## License

Template/configuration files are based on the Fabric example mod (CC0-1.0). See `LICENSE`.
