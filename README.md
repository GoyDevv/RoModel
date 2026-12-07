# RuBlend

Native Android 3D modeling, sculpting, rigging, keyframe animation, and rendering studio built with **Material You (Material 3) Jetpack Compose**, **OpenGL ES 3.0**, and a **C++17 NDK mesh engine** (`armeabi-v7a` 32-bit + `arm64-v8a` / `x86_64` 64-bit universal APK).

- **Package:** `com.logosforgestudios.rublend`
- **Orientation:** Locked Landscape (`sensorLandscape`)

## Core Architecture
- **Native C++17 Engine (`app/src/main/cpp/`):** Möller–Trumbore ray-triangle picking, smooth area-weighted vertex normal computation, and multi-brush sculpt deformation compiled for 32-bit and 64-bit Android ABIs.
- **OpenGL ES 3.0 Viewport (`engine/render/`):** Real-time PBR/Solid/MatCap/Wireframe/X-Ray shading, infinite distance-faded floor grid, interactive 3D Move/Rotate/Scale gizmos, bone hierarchy overlay, and offscreen PNG rendering.
- **Mesh Modeling & Sculpting (`engine/mesh/`):** Procedural primitives (Cube, UV/Ico Sphere, Cylinder, Cone, Torus, Plane, Capsule, Pyramid, Terrain), Extrude, Inset, Subdivide, Bevel, Merge, Flip Normals, Mirror, Array, UV Projection, and Grab/Inflate/Smooth/Crease/Flatten sculpt brushes.
- **Rigging & Keyframe Animation (`engine/rig/`, `engine/anim/`):** Bone hierarchies, 1-click R6 & R15 character rig templates, automatic inverse-distance vertex weights, Linear Blend Skinning, 2-bone analytical IK, and a dope-sheet timeline with Linear/EaseIn/EaseOut/EaseInOut/Step interpolation.
- **Import / Export (`engine/io/`):** Native `.rublend` JSON project storage, `.obj`/`.mtl` import & export, `.stl` import & export, binary `.glb` (glTF 2.0) export, and `.rbxmx` XML model/animation export.

## GitHub Actions Universal Signed APK
Workflow: `.github/workflows/android-apk.yml`

Required repository secrets for release signing:
- `RUBLEND_KEYSTORE_B64` — Base64-encoded PKCS12 release keystore
- `RUBLEND_KEYSTORE_PASSWORD` — Keystore password
- `RUBLEND_KEY_ALIAS` — Signing key alias (`logosforgestudios`)
- `RUBLEND_KEY_PASSWORD` — Signing key password
