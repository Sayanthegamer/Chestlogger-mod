package com.chestlogger.client.modmenu;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.net.URL;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Fabric Mod Menu Packaging Guard Tests")
class FabricModMenuPackagingGuardTest {

    @Test
    @DisplayName("Main classes must NOT bundle com.terraformersmc.* stub classes")
    void testNoBundledModMenuStubClasses() {
        URL mainClassesUrl = getClass().getClassLoader().getResource("com/chestlogger/ChestLoggerMod.class");
        assertThat(mainClassesUrl).as("ChestLoggerMod.class must exist in test/main classpath").isNotNull();

        URL stubClassUrl = getClass().getClassLoader().getResource("com/terraformersmc/modmenu/api/ModMenuApi.class");
        if (stubClassUrl != null) {
            String path = stubClassUrl.toString().replace('/', '\\');
            assertThat(path)
                    .as("ModMenuApi.class must NOT be compiled into chestlogger-fabric main classes: " + path)
                    .doesNotContain("chestlogger-fabric\\build\\classes\\java\\main");
        }
    }

    @Test
    @DisplayName("Build output directory must NOT contain com/terraformersmc package directory")
    void testBuildDirectoryHasNoTerraformersmcPackage() {
        URL resource = getClass().getClassLoader().getResource("com/chestlogger");
        if (resource != null && "file".equals(resource.getProtocol())) {
            java.io.File file = new java.io.File(resource.getFile());
            java.io.File comDir = file.getParentFile();
            if (comDir != null && comDir.exists()) {
                java.io.File terraformersDir = new java.io.File(comDir, "terraformersmc");
                assertThat(terraformersDir)
                        .as("com/terraformersmc directory must NOT exist in build output")
                        .doesNotExist();
            }
        }
    }
}
