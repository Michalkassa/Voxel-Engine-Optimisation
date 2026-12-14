# VoxelEngine

A voxel engine in **Java** with **LWJGL 3** and **OpenGL 3.3**: infinite biome terrain, multithreaded chunk streaming, level of detail out to 256 chunks by default (and up to 100 million), sunlight, shadows, ambient occlusion and wandering NPCs.

<img src="docs/screenshots/progress-7.jpg" alt="Snow-capped stone mountains rising from grassland, shaded by sunlight and ambient occlusion" width="100%">

## From the ground to 2 million blocks up

Level of detail makes even an absurd render distance affordable. Each ring further out is drawn with blocks twice the size of the ring inside it, so the number of meshes grows with the number of rings, not with the area they cover. The near plane moves out as the camera climbs, so the depth buffer stays precise however high you fly.

Taken on an Apple M4 at 3420 × 2090, with the FPS counter in the top left. The first shot uses the default settings (256 chunks, with fog). The rest use a render distance of **100,000,000 chunks**, 1.6 billion blocks, with the fog turned off.

<table>
  <tr>
    <td width="50%"><img src="docs/screenshots/altitude-ground.jpg" alt="Islands, beaches and snowy mountains seen from just above the ground" width="100%"></td>
    <td width="50%"><img src="docs/screenshots/altitude-2k.jpg" alt="Hundreds of islands and lakes reaching to the horizon, seen from 2,000 blocks up" width="100%"></td>
  </tr>
  <tr>
    <td align="center">Near the ground, default settings: <b>140 FPS</b></td>
    <td align="center">2,000 blocks up: <b>59 FPS</b></td>
  </tr>
  <tr>
    <td width="50%"><img src="docs/screenshots/altitude-20k.jpg" alt="Terrain shrunk to a fine texture all the way to a straight horizon, seen from 20,000 blocks up" width="100%"></td>
    <td width="50%"><img src="docs/screenshots/altitude-200k.jpg" alt="Terrain as fine noise with the level of detail rings faintly visible, seen from 200,000 blocks up" width="100%"></td>
  </tr>
  <tr>
    <td align="center">20,000 blocks up: <b>50 FPS</b></td>
    <td align="center">200,000 blocks up: <b>69 FPS</b></td>
  </tr>
</table>

<img src="docs/screenshots/altitude-2m.jpg" alt="Looking down from 2,000,000 blocks: nested squares of terrain, each coarser than the one inside it" width="100%">

<p align="center">2,000,000 blocks up: <b>40 FPS</b>. The nested squares are the level of detail rings, each drawn with blocks twice the size of the one inside it.</p>

## Optimisations

Every number below was measured on the current code: seed 2, the area around spawn, 32 chunks of full detail and 128 with level of detail.

<img src="docs/optimisations/overview.png" alt="Bar chart of memory and work with and without each optimisation. The largest saving is level of detail: 1.58 GB of block data drops to 102 MB" width="100%">

<img src="docs/optimisations/sections.png" alt="A column of 16 sections with only the bottom 5 allocated, and bar charts: 144 KB per column as nested arrays, 64 KB as one flat array, 22 KB as sections" width="100%">

<img src="docs/optimisations/faces.png" alt="Cross-section of two chunks showing the wall of hidden faces at their border, and bar charts: 116,910 possible faces, 5,878 without neighbours, 390 built" width="100%">

<img src="docs/optimisations/vertex.png" alt="The 32 bits of a packed vertex, and bar charts: 120 bytes per face as floats down to 16 bytes packed, 198 MB down to 31 MB" width="100%">

<img src="docs/optimisations/mesh-once.png" alt="A chunk waiting for its 8 neighbours, and bar charts: 22,045 mesh builds down to 4,225, and 9 chunks rebuilt per edit down to 1.27" width="100%">

<img src="docs/optimisations/frustum.png" alt="Top-down view cone over the loaded chunks, and bar charts: 1,393 of 4,225 chunks drawn" width="100%">

<img src="docs/optimisations/lod.png" alt="The real quadtree selection around spawn, and bar charts: 10,305 meshes instead of 69,696, 102 MB of block data instead of 1.58 GB" width="100%">

<img src="docs/optimisations/threads.png" alt="The main thread, the work queue, 9 workers and the finished queue, and bar charts: spawn generation 1,183 ms down to 285 ms, vertex data 1,314 ms down to 265 ms" width="100%">

<img src="docs/optimisations/extras.png" alt="Four panels: 0 bytes for normals, 2 bits for ambient occlusion, 1 texture atlas, 64 KB scratch buffer per thread" width="100%">

## Getting started

Needs **macOS on Apple Silicon** and **JDK 17+** (tested on 25). Gradle downloads itself.

```bash
git clone https://github.com/Michalkassa/Multithreaded-Voxel-Engine.git
cd Multithreaded-Voxel-Engine
./gradlew run     # play
./gradlew test    # run the tests
```

> **IntelliJ:** main class `Main`, working directory the project root, VM option `-XstartOnFirstThread` (`./gradlew run` adds it for you).

| Key | Action |
|---|---|
| Mouse | Look |
| `W` `A` `S` `D` | Move |
| `Space` | Jump, double-tap to fly in Creative |
| `Space` / `Left Shift` | Fly up / down |
| Left / right click | Break / place a block, hold to repeat |
| `G` | Survival or Creative |
| `⌘ Q` | Quit |

## World map preview

Renders a seed from above to `build/maps/` without opening the game.

```bash
./gradlew previewMap --args="<seed> [areaInBlocks=4096] [blocksPerPixel=4] [terrain|biomes] [centerX] [centerZ]"
```

<table>
  <tr>
    <td width="50%"><img src="docs/maps/seed-2-terrain.png" alt="Top-down terrain map of seed 2" width="100%"></td>
    <td width="50%"><img src="docs/maps/seed-2-biomes.png" alt="Biome map of seed 2" width="100%"></td>
  </tr>
</table>

## Tech stack

| | |
|---|---|
| Language | Java |
| Graphics | OpenGL 3.3 Core via [LWJGL 3.4](https://www.lwjgl.org/) (GLFW, STB, NanoVG) |
| Maths | [JOML](https://github.com/JOML-CI/JOML) |
| Build | Gradle, wrapper included |
| Testing | JUnit 5, GitHub Actions |

Perlin noise adapted from [PavlosMak/PerlinNoise](https://github.com/PavlosMak/PerlinNoise).
