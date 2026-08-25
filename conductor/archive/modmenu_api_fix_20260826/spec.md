# Specification: Fix ModMenuApi Classpath Conflict Crash on Game Launch

## Overview
Minecraft 26.2 client crashes on TitleScreen initialization (`NoSuchMethodError: 'net.minecraft.network.chat.Component com.terraformersmc.modmenu.api.ModMenuApi.createModsButtonText()'`) when Mod Menu is present. This crash occurs because `chestlogger-fabric` contains stub source files for `com.terraformersmc.modmenu.api.ModMenuApi` and `ConfigScreenFactory` under its `src/main/java`, resulting in incomplete stub classes being compiled and bundled directly into `chestlogger-fabric.jar`. At runtime, the class loader resolves the incomplete stub class from ChestLogger rather than the official Mod Menu implementation.

This track eliminates the stub classes, configures `modCompileOnly` dependencies against the official TerraformersMC Maven repository, and adds build/test safeguards to ensure zero third-party API classes are packaged into release jars.

## Functional Requirements
1. **Remove Stub Source Files**:
   - Delete `chestlogger-fabric/src/main/java/com/terraformersmc/modmenu/api/ModMenuApi.java`.
   - Delete `chestlogger-fabric/src/main/java/com/terraformersmc/modmenu/api/ConfigScreenFactory.java`.
2. **Proper Maven Dependency Resolution**:
   - Add TerraformersMC repository (`https://maven.terraformersmc.com/releases/`) to `chestlogger-fabric/build.gradle`.
   - Add `modCompileOnly` dependency on official Mod Menu (`com.terraformersmc:modmenu:20.0.1` or matching 26.2 API) so `com.chestlogger.client.modmenu.ChestLoggerModMenu` compiles cleanly against the real API without bundling it into runtime jars.
3. **Automated Verification & Packaging Guard**:
   - Update `FabricModMenuApiTest` to verify that `ChestLoggerModMenu` successfully integrates with the official Mod Menu API and provides `ChestLogConfigScreen`.
   - Implement a test validating that compiled jar artifacts do not package any classes under `com.terraformersmc.*`.
   - Ensure `./gradlew check` passes 100% with no regressions.

## Acceptance Criteria
- [ ] No `com/terraformersmc/**` class files are present in the compiled `chestlogger-fabric` JAR.
- [ ] TitleScreen initializes without `NoSuchMethodError` when Mod Menu is loaded in Minecraft 26.2.
- [ ] Mod Menu integration cleanly opens `ChestLogConfigScreen` when the config button is clicked.
- [ ] All automated tests in `chestlogger-fabric` and `chestlogger-common` pass (`./gradlew check`).

## Out of Scope
- Modifying non-ModMenu config screens or altering core transaction logging functionality.
- Hard-requiring Mod Menu at runtime (it must remain an optional soft dependency).
