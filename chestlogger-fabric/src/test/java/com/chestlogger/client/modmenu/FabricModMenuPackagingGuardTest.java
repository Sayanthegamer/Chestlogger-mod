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
}
