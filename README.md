[![Sponsor GoyDevv](https://img.shields.io/badge/Sponsor-GoyDevv-%23EA4AAA?style=for-the-badge&logo=githubsponsors&logoColor=white)](https://github.com/sponsors/GoyDevv)

# RoModel

**RoModel** (`com.logosforgestudios.romodel`) is a landscape-first Android 3D modeling, rigging, lighting, and Google Filament PBR studio built with Material You (Material 3) Jetpack Compose. Powered by a native C++17 NDK mesh engine, it brings real-time physically based rendering, skeletal animation, and multi-format export directly to Android devices.

- **Package:** `com.logosforgestudios.romodel`
- **Orientation:** Landscape (`sensorLandscape`)

## Features

- **Google Filament Vulkan/GLES PBR + Studio IBL Reflections:** Real-time physically based shading with Vulkan and OpenGL ES backends and studio image-based lighting reflections.
- **Manageable Post-Processing:** Per-scene toggles and controls for Tone Mapping (ACES, AgX, Filmic, Linear), Bloom, SSAO, Vignette, Fog, and FXAA.
- **Recursive Hierarchy Explorer:** Nested scene tree with inline visibility checkboxes for organizing complex models, rigs, and lights.
- **Unified Collapsible Properties:** Streamlined inspector with collapsible sections and unlimited numeric transform inputs for position, rotation, and scale.
- **Custom Parts & Procedural Primitives:** Create and edit custom parts alongside procedural primitives, a Sculpt Sphere preset, mesh operations (extrude, inset, subdivide, bevel, Taubin smooth, decimate, symmetrize, center pivot), and BVH-accelerated sculpting.
- **14-Brush Sculpt Studio (C++17 BVH):** Persistent zero-allocation sculpting session (`Draw`, `Clay`, `Clay Strips`, `Grab`, `Inflate`, `Pinch`, `Smooth`, `Crease`, `Flatten`, `Scrape`, `Layer`, `Twist`, `Snake Hook`, `Mask`) with 6 falloff curves, mirror + radial symmetry (1x–8x), masking tools, interpolated dab spacing, front-faces-only, auto-smooth, orbit lock, and a live 3D brush cursor overlay.
- **All 5 Light Types:** Full scene lighting support for Directional, Sun, Point, Spot, and Focused Spot lights.
- **R6/R15 Skeletal Rigging & Keyframe Timeline:** Built-in R6 and R15 character rig templates, bone hierarchies, auto-bound skinning, frame stepping, loop toggling, and a keyframe animation timeline.
- **Full-Screen Video/Memory Settings:** Dedicated full-screen configuration for rendering backend, quality scaling, undo limits, snapping, autosave, and memory budgets.
- **Multi-Format Export:** Native `.romodel` project format (with post-processing & sculpt mask persistence) plus `.obj`, `.stl`, `.glb`, `.rbxmx`, and live Filament `PixelCopy` PNG render export (with automatic GLES3 fallback).

## Screenshots

_Screenshots coming soon._

## Architecture

| Layer | Technology |
| :--- | :--- |
| **UI & App Framework** | Kotlin + Jetpack Compose (Material 3 / Material You) |
| **3D Renderer** | Google Filament `1.69.5` (Vulkan / OpenGL ES + GLES3 fallback) |
| **Native Mesh Engine** | C++17 Android NDK (`libromodel_native.so`) |
| **Packaging** | Universal 32-bit + 64-bit APK (`armeabi-v7a`, `arm64-v8a`, `x86_64`) |

## Building from Source

### Prerequisites

- **JDK 17**
- **Android SDK 35** (`platforms;android-35`, `build-tools;35.0.0`)
- **Android NDK** (`26.3.11579264`) and **CMake** (`3.22.1`)

### Build Release APK

```bash
git clone https://github.com/GoyDevv/RoModel.git
cd RoModel
./gradlew assembleRelease
```

The universal release APK is output to `app/build/outputs/apk/release/`.
