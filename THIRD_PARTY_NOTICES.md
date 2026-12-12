# Third-party notices

Afterburner is MIT licensed (see `LICENSE`). It is not affiliated with Mojang, Microsoft, AMD or any mod named below.

## Code and libraries inside the released jars

### XZ for Java (`org.tukaani:xz` 1.10), in the jars that have the chunk link
Licensed under the BSD Zero Clause License (0BSD), https://tukaani.org/xz/java.html. Used to pack chunks with LZMA2 for players
on slow connections. It is carried inside the jar (Fabric `META-INF/jars`, Forge `META-INF/jarjar`).

### MixinExtras (`io.github.llamalad7:mixinextras`), in the Forge builds for Minecraft 1.21.3 to 1.21.8
MIT License, Copyright (c) LlamaLad7, https://github.com/LlamaLad7/MixinExtras. Those Forge versions do not ship it, so the
jar carries it inside (`META-INF/jarjar`). The other builds use the copy their loader provides.

### AMD FidelityFX Super Resolution 1 (FSR 1), the upscaling in the labs part
Afterburner's upscaler (`labs/render/Upscaler.java`, `labs/shaderpack/UpscaleShaders.java`) is written after AMD's published
FSR 1 algorithm (edge-adaptive spatial upscaling, "EASU", and robust contrast-adaptive sharpening, "RCAS"). AMD publishes
FSR 1 under the MIT License, whose notice is reproduced here:

```
FidelityFX Super Resolution
Copyright (c) 2021 Advanced Micro Devices, Inc. All rights reserved.

Permission is hereby granted, free of charge, to any person obtaining a copy of this software and associated documentation
files (the "Software"), to deal in the Software without restriction, including without limitation the rights to use, copy,
modify, merge, publish, distribute, sublicense, and/or sell copies of the Software, and to permit persons to whom the Software
is furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE
WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR
COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE,
ARISING FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.
```

## Designs followed, with no code taken

These projects' ideas are credited in the README. No source of them is in Afterburner, and Afterburner turns the matching part
off when they are installed.

- Sodium (CaffeineMC): region batching, compact vertices, face culling, animating only visible textures.
- Lithium (CaffeineMC) and FerriteCore: sleeping and cached game logic, shared block shapes.
- Iris and OptiFine: the shader pack format the labs' pack loader reads (uniform names, program names, option files).
