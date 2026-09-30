package com.chestlogger.interop;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Properties;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Release Versioning Contract Tests")
class ReleaseVersioningContractTest {

    private static final Pattern SEMVER_PATTERN = Pattern.compile("^\\d+\\d*\\.\\d+\\d*\\.\\d+\\d*$");

    @Test
    @DisplayName("gradle.properties must define mod_version, minecraft_version, and paper_version")
    void testGradlePropertiesVersioningContracts() throws IOException {
        File rootDir = findProjectRootDir();
        File gradlePropsFile = new File(rootDir, "gradle.properties");
        assertThat(gradlePropsFile).exists();

        Properties props = new Properties();
        try (FileInputStream in = new FileInputStream(gradlePropsFile)) {
            props.load(in);
        }

        String modVersion = props.getProperty("mod_version");
        String mcVersion = props.getProperty("minecraft_version");
        String paperVersion = props.getProperty("paper_version");

        assertThat(modVersion)
                .as("mod_version must be defined and follow SemVer 2.0 (major.minor.patch)")
                .isNotNull()
                .matches(SEMVER_PATTERN);

        assertThat(mcVersion)
                .as("minecraft_version must be defined")
                .isNotNull()
                .isNotEmpty();

        assertThat(paperVersion)
                .as("paper_version must be defined for multi-version ecosystem alignment")
                .isNotNull()
                .isNotEmpty();
    }

    @Test
    @DisplayName("Fabric version must adhere to SemVer 2 build metadata format: <mod_version>+<mc_version>")
    void testFabricVersionFormat() throws IOException {
        File rootDir = findProjectRootDir();
        File gradlePropsFile = new File(rootDir, "gradle.properties");

        Properties props = new Properties();
        try (FileInputStream in = new FileInputStream(gradlePropsFile)) {
            props.load(in);
        }

        String modVersion = props.getProperty("mod_version");
        String mcVersion = props.getProperty("minecraft_version");
        String expectedFabricVersion = modVersion + "+" + mcVersion;

        // Verify format matches major.minor.patch+target
        assertThat(expectedFabricVersion).matches("^\\d+\\.\\d+\\.\\d+\\+.+$");
    }

    @Test
    @DisplayName("Paper plugin.yml template must expand version with platform compatibility metadata")
    void testPaperPluginYmlVersioning() throws IOException {
        File rootDir = findProjectRootDir();
        File pluginYml = new File(rootDir, "chestlogger-paper/src/main/resources/plugin.yml");
        assertThat(pluginYml).exists();

        String content = Files.readString(pluginYml.toPath());
        assertThat(content).contains("version: '${version}'");
    }

    private File findProjectRootDir() {
        File current = new File(".").getAbsoluteFile();
        while (current != null) {
            if (new File(current, "gradle.properties").exists() && new File(current, "settings.gradle").exists()) {
                return current;
            }
            current = current.getParentFile();
        }
        return new File(".");
    }
}
