# Afterburner

A performance mod for Minecraft: chunk rendering, lighting, world generation, server ticks and memory.

This branch is Afterburner 0.1.0 for Minecraft 1.12.2 on Forge. Each Minecraft version and loader has its own branch; see *Versions* below.

This port is still in progress and has not been released.

## Building

Gradle runs on JDK 25 (RetroFuturaGradle needs it). The mod is compiled for Java 8, so a JDK 8 must be installed where Gradle finds it, or named with `-Porg.gradle.java.installations.paths=<JDK 8 folder>`.

```
./gradlew build
```

The mod jar ends up in `build/libs/`.

## Where things are

- `src/main/java`: the mod.
- `src/dev`: test hooks for development runs. They never go into the release jar.
- `src/test`: tests.
- `src/main/java/com/afterburner/Features.java` lists every optimization.

## Versions

| Minecraft | Fabric | Forge | NeoForge |
| --- | --- | --- | --- |
| 26.3 | [fabric-26.3](https://github.com/HamdanProfessional/afterburner-optimization/tree/fabric-26.3) | [forge-26.3](https://github.com/HamdanProfessional/afterburner-optimization/tree/forge-26.3) | [neoforge-26.3](https://github.com/HamdanProfessional/afterburner-optimization/tree/neoforge-26.3) |
| 26.2 | [fabric-26.2](https://github.com/HamdanProfessional/afterburner-optimization/tree/fabric-26.2) | [forge-26.2](https://github.com/HamdanProfessional/afterburner-optimization/tree/forge-26.2) | [neoforge-26.2](https://github.com/HamdanProfessional/afterburner-optimization/tree/neoforge-26.2) |
| 26.1.2 | [fabric-26.1.2](https://github.com/HamdanProfessional/afterburner-optimization/tree/fabric-26.1.2) | [forge-26.1.2](https://github.com/HamdanProfessional/afterburner-optimization/tree/forge-26.1.2) | [neoforge-26.1.2](https://github.com/HamdanProfessional/afterburner-optimization/tree/neoforge-26.1.2) |
| 1.21.11 | [fabric-1.21.11](https://github.com/HamdanProfessional/afterburner-optimization/tree/fabric-1.21.11) | [forge-1.21.11](https://github.com/HamdanProfessional/afterburner-optimization/tree/forge-1.21.11) | [neoforge-1.21.11](https://github.com/HamdanProfessional/afterburner-optimization/tree/neoforge-1.21.11) |
| 1.21.10 | [fabric-1.21.10](https://github.com/HamdanProfessional/afterburner-optimization/tree/fabric-1.21.10) | [forge-1.21.10](https://github.com/HamdanProfessional/afterburner-optimization/tree/forge-1.21.10) | [neoforge-1.21.10](https://github.com/HamdanProfessional/afterburner-optimization/tree/neoforge-1.21.10) |
| 1.21.8 | [fabric-1.21.8](https://github.com/HamdanProfessional/afterburner-optimization/tree/fabric-1.21.8) | [forge-1.21.8](https://github.com/HamdanProfessional/afterburner-optimization/tree/forge-1.21.8) | [neoforge-1.21.8](https://github.com/HamdanProfessional/afterburner-optimization/tree/neoforge-1.21.8) |
| 1.21.5 | [fabric-1.21.5](https://github.com/HamdanProfessional/afterburner-optimization/tree/fabric-1.21.5) | [forge-1.21.5](https://github.com/HamdanProfessional/afterburner-optimization/tree/forge-1.21.5) | [neoforge-1.21.5](https://github.com/HamdanProfessional/afterburner-optimization/tree/neoforge-1.21.5) |
| 1.21.4 | [fabric-1.21.4](https://github.com/HamdanProfessional/afterburner-optimization/tree/fabric-1.21.4) | [forge-1.21.4](https://github.com/HamdanProfessional/afterburner-optimization/tree/forge-1.21.4) | [neoforge-1.21.4](https://github.com/HamdanProfessional/afterburner-optimization/tree/neoforge-1.21.4) |
| 1.21.3 | [fabric-1.21.3](https://github.com/HamdanProfessional/afterburner-optimization/tree/fabric-1.21.3) | [forge-1.21.3](https://github.com/HamdanProfessional/afterburner-optimization/tree/forge-1.21.3) | [neoforge-1.21.3](https://github.com/HamdanProfessional/afterburner-optimization/tree/neoforge-1.21.3) |
| 1.21.1 | [fabric-1.21.1](https://github.com/HamdanProfessional/afterburner-optimization/tree/fabric-1.21.1) | [forge-1.21.1](https://github.com/HamdanProfessional/afterburner-optimization/tree/forge-1.21.1) | [neoforge-1.21.1](https://github.com/HamdanProfessional/afterburner-optimization/tree/neoforge-1.21.1) |
| 1.12.2 |  | **forge-1.12.2** (this one) |  |

## License

MIT, see [LICENSE](LICENSE). Not affiliated with Mojang or Microsoft.
