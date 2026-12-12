# Afterburner

A performance mod for Minecraft: chunk rendering, lighting, world generation, server ticks and memory.

This branch is Afterburner 0.3.13+1.21.11 for Minecraft 1.21.11 on Fabric. Each Minecraft version and loader has its own branch; see *Versions* below.

Download: [Modrinth](https://modrinth.com/mod/afterburner-optimized)

## Building

Needs JDK 21.

```
./gradlew assemble
```

The mod jar ends up in `build/libs/`.

`./gradlew build` also runs the mixin check in `src/test`, which loads the class each mixin targets. On this branch it fails on `PurescalePacingMixin`, because Purescale is not on the test classpath.

## Where things are

- `src/main`: code that runs on both client and server.
- `src/client`: client-only code.
- `src/labs`: the experimental parts.
- `src/bench`: benchmark and check commands used during development, a separate dev-only mod.
- `src/test`: tests.
- `src/main/java/com/afterburner/Features.java` lists every optimization.

## Versions

| Minecraft | Fabric | Forge | NeoForge |
| --- | --- | --- | --- |
| 26.3 | [fabric-26.3](https://github.com/HamdanProfessional/afterburner-optimization/tree/fabric-26.3) | [forge-26.3](https://github.com/HamdanProfessional/afterburner-optimization/tree/forge-26.3) | [neoforge-26.3](https://github.com/HamdanProfessional/afterburner-optimization/tree/neoforge-26.3) |
| 26.2 | [fabric-26.2](https://github.com/HamdanProfessional/afterburner-optimization/tree/fabric-26.2) | [forge-26.2](https://github.com/HamdanProfessional/afterburner-optimization/tree/forge-26.2) | [neoforge-26.2](https://github.com/HamdanProfessional/afterburner-optimization/tree/neoforge-26.2) |
| 26.1.2 | [fabric-26.1.2](https://github.com/HamdanProfessional/afterburner-optimization/tree/fabric-26.1.2) | [forge-26.1.2](https://github.com/HamdanProfessional/afterburner-optimization/tree/forge-26.1.2) | [neoforge-26.1.2](https://github.com/HamdanProfessional/afterburner-optimization/tree/neoforge-26.1.2) |
| 1.21.11 | **fabric-1.21.11** (this one) | [forge-1.21.11](https://github.com/HamdanProfessional/afterburner-optimization/tree/forge-1.21.11) | [neoforge-1.21.11](https://github.com/HamdanProfessional/afterburner-optimization/tree/neoforge-1.21.11) |
| 1.21.10 | [fabric-1.21.10](https://github.com/HamdanProfessional/afterburner-optimization/tree/fabric-1.21.10) | [forge-1.21.10](https://github.com/HamdanProfessional/afterburner-optimization/tree/forge-1.21.10) | [neoforge-1.21.10](https://github.com/HamdanProfessional/afterburner-optimization/tree/neoforge-1.21.10) |
| 1.21.8 | [fabric-1.21.8](https://github.com/HamdanProfessional/afterburner-optimization/tree/fabric-1.21.8) | [forge-1.21.8](https://github.com/HamdanProfessional/afterburner-optimization/tree/forge-1.21.8) | [neoforge-1.21.8](https://github.com/HamdanProfessional/afterburner-optimization/tree/neoforge-1.21.8) |
| 1.21.5 | [fabric-1.21.5](https://github.com/HamdanProfessional/afterburner-optimization/tree/fabric-1.21.5) | [forge-1.21.5](https://github.com/HamdanProfessional/afterburner-optimization/tree/forge-1.21.5) | [neoforge-1.21.5](https://github.com/HamdanProfessional/afterburner-optimization/tree/neoforge-1.21.5) |
| 1.21.4 | [fabric-1.21.4](https://github.com/HamdanProfessional/afterburner-optimization/tree/fabric-1.21.4) | [forge-1.21.4](https://github.com/HamdanProfessional/afterburner-optimization/tree/forge-1.21.4) | [neoforge-1.21.4](https://github.com/HamdanProfessional/afterburner-optimization/tree/neoforge-1.21.4) |
| 1.21.3 | [fabric-1.21.3](https://github.com/HamdanProfessional/afterburner-optimization/tree/fabric-1.21.3) | [forge-1.21.3](https://github.com/HamdanProfessional/afterburner-optimization/tree/forge-1.21.3) | [neoforge-1.21.3](https://github.com/HamdanProfessional/afterburner-optimization/tree/neoforge-1.21.3) |
| 1.21.1 | [fabric-1.21.1](https://github.com/HamdanProfessional/afterburner-optimization/tree/fabric-1.21.1) | [forge-1.21.1](https://github.com/HamdanProfessional/afterburner-optimization/tree/forge-1.21.1) | [neoforge-1.21.1](https://github.com/HamdanProfessional/afterburner-optimization/tree/neoforge-1.21.1) |
| 1.12.2 |  | [forge-1.12.2](https://github.com/HamdanProfessional/afterburner-optimization/tree/forge-1.12.2) |  |

## Credits

- [Sodium](https://github.com/CaffeineMC/sodium): the rendering optimizations (region batching, the compact vertex
  format, face culling, animating only visible textures) follow Sodium's design, rebuilt on Minecraft's own renderer. No
  Sodium code is used, and Afterburner turns these off when Sodium is installed.
- [Lithium](https://github.com/CaffeineMC/lithium) and [FerriteCore](https://github.com/malte0811/FerriteCore): sleeping
  idle furnaces and campfires, the explosion block cache, fewer redstone dust reads and shared block shapes follow their
  ideas, written anew. No code from either is used, and these turn off when the mod they come from is installed.
- [Iris](https://github.com/IrisShaders/Iris) and OptiFine: the shader pack loader reads the shader pack format they made
  known, written from its public documentation. No code of theirs is used, and it turns off when Iris is installed.
- AMD FidelityFX Super Resolution 1 (MIT licensed): the upscaling is written after AMD's published algorithm. AMD's notice
  is in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md), which also lists the libraries inside the jar.
- Octahedral normals: Cigolle et al. (2014) and K. Narkowicz (2014). Tangents: E. Lengyel (2001).

## License

MIT, see [LICENSE](LICENSE). Not affiliated with Mojang or Microsoft.
