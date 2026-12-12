# Afterburner

A performance mod for Minecraft 26.3 on NeoForge: chunk rendering, lighting, world generation, server ticks and memory.

Every optimization can be switched off in Options > Video Settings > Afterburner or in `config/afterburner.properties`.
The parts that overlap with another mod (Sodium, Embeddium, Lithium, FerriteCore, C2ME and others) step aside when that
mod is installed.

Download: [Modrinth](https://modrinth.com/mod/afterburner-optimized)

## Building

Needs JDK 25.

```
./gradlew build
```

The mod is `build/libs/afterburner-<version>.jar`.

## Where things are

- `src/main/java/com/afterburner`: the mod. `Features.java` lists every optimization.
- `src/main/java/com/afterburner/labs`: the experimental parts (shader pack loader, upscaling, far terrain).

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
