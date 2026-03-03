WariumTactics - Camera Revamp (MINIMAL PROJECT PACKAGE)

This zip is intentionally small and does NOT include your other large local dependency jars
(e.g., Valkyrien Skies, Warium, etc.) that already exist in your project.

What it includes:
- src/ (with old camera system removed, new RS Camera + Camera Control Card added)
- build.gradle, gradle.properties, settings.gradle
- gradle wrapper scripts (gradlew/gradlew.bat + gradle/wrapper)
- libs/freecameraapi-forge-1.20.1-2.1.1.jar (required at compile time)

What you MUST do when applying to your full project:
1) Copy/merge the included files into your existing WariumTactics project root.
   - Replace your existing src/ with this src/ (or merge carefully).
   - Replace build.gradle and mods.toml changes will already be inside src/resources.
2) Keep your existing libs/ jars (VS, Warium, etc.).
   - This zip only ships freecameraapi to keep size low.

Old camera system is removed:
- com/grenadeMod/compat/camera/** (deleted)
- ClientRenderers.java (deleted; previously referenced CAMERA_ENTITY / CAMERA_SEAT_ENTITY)

Sanity check commands:
- Search for lingering old camera symbols:
  - CAMERA_ENTITY, CAMERA_SEAT_ENTITY, sendCameraViewTo, compat.camera, RemoteSightCamera
