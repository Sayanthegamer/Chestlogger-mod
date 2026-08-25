# Implementation Plan: Fix ModMenuApi Classpath Conflict Crash on Game Launch

## Phase 1: Dependency Refactoring & Packaging Guard Test (TDD Red Phase) [checkpoint: 3792e7b]
- [x] Task: Create packaging guard test to detect bundled third-party classes in `chestlogger-fabric` [red-phase] cb96e8b
  - [x] Write a unit/integration test in `chestlogger-fabric` that inspects compiled classes / jar contents and asserts that no `com.terraformersmc.*` classes are packaged.
- [x] Task: Configure TerraformersMC repository and `modCompileOnly` dependency 3792e7b
  - [x] Add `https://maven.terraformersmc.com/releases/` repository in `chestlogger-fabric/build.gradle`.
  - [x] Add `modCompileOnly "com.terraformersmc:modmenu:20.0.1"` (or matching Minecraft 26.2 Mod Menu API) dependency.
- [x] Task: Phase Verification & Checkpoint (Refer to workflow.md) 3792e7b

## Phase 2: Stub Removal & Clean Compilation (Green Phase) [checkpoint: 8bb1c83]
- [x] Task: Remove stub ModMenu API source files from `chestlogger-fabric` a5640bb
  - [x] Delete `chestlogger-fabric/src/main/java/com/terraformersmc/modmenu/api/ModMenuApi.java`.
  - [x] Delete `chestlogger-fabric/src/main/java/com/terraformersmc/modmenu/api/ConfigScreenFactory.java`.
- [x] Task: Verify `ChestLoggerModMenu` and update `FabricModMenuApiTest` 8bb1c83
  - [x] Ensure `ChestLoggerModMenu` compiles cleanly against the official `ModMenuApi` dependency.
  - [x] Update `FabricModMenuApiTest` to validate `ChestLogConfigScreen` factory creation with official types.
- [x] Task: Phase Verification & Checkpoint (Refer to workflow.md) 8bb1c83

## Phase 3: Build Verification & Quality Gate [checkpoint: 8bb1c83]
- [x] Task: Comprehensive `./gradlew check` and Artifact Packaging Verification 8bb1c83
  - [x] Run full `./gradlew check` across all modules.
  - [x] Verify release jar artifact produces zero classpath conflicts on game launch.
- [x] Task: Phase Verification & Checkpoint (Refer to workflow.md) 8bb1c83
