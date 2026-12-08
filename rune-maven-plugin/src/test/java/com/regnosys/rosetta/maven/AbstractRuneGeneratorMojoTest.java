/*
 * Copyright 2024 REGnosys
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.regnosys.rosetta.maven;

import org.apache.maven.artifact.Artifact;
import org.apache.maven.artifact.DefaultArtifact;
import org.apache.maven.artifact.handler.DefaultArtifactHandler;
import org.apache.maven.plugin.MojoExecutionException;
import com.regnosys.rosetta.generator.license.SpdxLicense;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AbstractRuneGeneratorMojoTest {

    @Test
    void findConventionalConfigFile_returnsRuneConfigWhenPresent(@TempDir File basedir) throws IOException {
        File resources = createResourcesDir(basedir);
        File runeConfig = new File(resources, "rune-config.yml");
        Files.createFile(runeConfig.toPath());

        File found = AbstractRuneGeneratorMojo.findConventionalConfigFile(basedir);

        assertEquals(runeConfig.getAbsolutePath(), found.getAbsolutePath());
    }

    @Test
    void findConventionalConfigFile_fallsBackToLegacyName(@TempDir File basedir) throws IOException {
        File resources = createResourcesDir(basedir);
        File legacyConfig = new File(resources, "rosetta-config.yml");
        Files.createFile(legacyConfig.toPath());

        File found = AbstractRuneGeneratorMojo.findConventionalConfigFile(basedir);

        assertEquals(legacyConfig.getAbsolutePath(), found.getAbsolutePath());
    }

    @Test
    void findConventionalConfigFile_prefersRuneConfigOverLegacy(@TempDir File basedir) throws IOException {
        File resources = createResourcesDir(basedir);
        File runeConfig = new File(resources, "rune-config.yml");
        Files.createFile(runeConfig.toPath());
        Files.createFile(new File(resources, "rosetta-config.yml").toPath());

        File found = AbstractRuneGeneratorMojo.findConventionalConfigFile(basedir);

        assertEquals(runeConfig.getAbsolutePath(), found.getAbsolutePath());
    }

    @Test
    void findConventionalConfigFile_returnsNullWhenAbsent(@TempDir File basedir) {
        assertNull(AbstractRuneGeneratorMojo.findConventionalConfigFile(basedir));
    }

    @Test
    void resolveConfig_returnsConventionalRuneConfigWhenNoParameterSet(@TempDir File basedir) throws IOException {
        File resources = createResourcesDir(basedir);
        File runeConfig = new File(resources, "rune-config.yml");
        Files.createFile(runeConfig.toPath());
        List<String> warnings = new ArrayList<>();

        String resolved = AbstractRuneGeneratorMojo.resolveConfig(null, null, basedir, warnings::add);

        assertEquals(runeConfig.getAbsolutePath(), resolved);
        assertTrue(warnings.isEmpty());
    }

    @Test
    void resolveConfig_fallsBackToLegacyConventionalName(@TempDir File basedir) throws IOException {
        File resources = createResourcesDir(basedir);
        File legacyConfig = new File(resources, "rosetta-config.yml");
        Files.createFile(legacyConfig.toPath());
        List<String> warnings = new ArrayList<>();

        String resolved = AbstractRuneGeneratorMojo.resolveConfig(null, null, basedir, warnings::add);

        assertEquals(legacyConfig.getAbsolutePath(), resolved);
        assertTrue(warnings.isEmpty());
    }

    @Test
    void resolveConfig_returnsNullWhenNeitherParameterNorConventionalFileExist(@TempDir File basedir) {
        List<String> warnings = new ArrayList<>();

        String resolved = AbstractRuneGeneratorMojo.resolveConfig(null, null, basedir, warnings::add);

        assertNull(resolved);
        assertTrue(warnings.isEmpty());
    }

    @Test
    void resolveConfig_honoursRuneConfigParameterAndWarns(@TempDir File basedir) {
        List<String> warnings = new ArrayList<>();

        String resolved = AbstractRuneGeneratorMojo.resolveConfig("/explicit/rune-config.yml", null, basedir, warnings::add);

        assertEquals("/explicit/rune-config.yml", resolved);
        assertEquals(1, warnings.size());
    }

    @Test
    void resolveConfig_honoursRosettaConfigParameterAndWarns(@TempDir File basedir) {
        List<String> warnings = new ArrayList<>();

        String resolved = AbstractRuneGeneratorMojo.resolveConfig(null, "/explicit/rosetta-config.yml", basedir, warnings::add);

        assertEquals("/explicit/rosetta-config.yml", resolved);
        assertEquals(1, warnings.size());
    }

    @Test
    void resolveConfig_runeConfigParameterWinsWhenBothSet(@TempDir File basedir) {
        List<String> warnings = new ArrayList<>();

        String resolved = AbstractRuneGeneratorMojo.resolveConfig("/explicit/rune-config.yml", "/explicit/rosetta-config.yml", basedir, warnings::add);

        assertEquals("/explicit/rune-config.yml", resolved);
        assertEquals(1, warnings.size());
    }

    @Test
    void warnIfLegacyConfigFileName_warnsForLegacyName(@TempDir File basedir) throws IOException {
        File resources = createResourcesDir(basedir);
        File legacyConfig = new File(resources, "rosetta-config.yml");
        Files.createFile(legacyConfig.toPath());
        List<String> warnings = new ArrayList<>();

        AbstractRuneGeneratorMojo.warnIfLegacyConfigFileName(legacyConfig, warnings::add);

        assertEquals(1, warnings.size());
    }

    @Test
    void warnIfLegacyConfigFileName_doesNotWarnForCurrentName(@TempDir File basedir) throws IOException {
        File resources = createResourcesDir(basedir);
        File runeConfig = new File(resources, "rune-config.yml");
        Files.createFile(runeConfig.toPath());
        List<String> warnings = new ArrayList<>();

        AbstractRuneGeneratorMojo.warnIfLegacyConfigFileName(runeConfig, warnings::add);

        assertTrue(warnings.isEmpty());
    }

    @Test
    void warnIfLegacyConfigFileName_doesNotWarnWhenAbsent() {
        List<String> warnings = new ArrayList<>();

        AbstractRuneGeneratorMojo.warnIfLegacyConfigFileName(null, warnings::add);

        assertTrue(warnings.isEmpty());
    }

    @Test
    void classpathJars_keepsCompileProvidedAndSystemScopes(@TempDir File dir) {
        Artifact compile = artifact("org.example", "compile-model", "1.0.0", Artifact.SCOPE_COMPILE, dir);
        Artifact provided = artifact("org.example", "provided-model", "1.0.0", Artifact.SCOPE_PROVIDED, dir);
        Artifact system = artifact("org.example", "system-model", "1.0.0", Artifact.SCOPE_SYSTEM, dir);

        List<ModelAncestry.ClasspathJar> jars = AbstractRuneGeneratorMojo.classpathJars(List.of(compile, provided, system));

        assertEquals(3, jars.size());
    }

    @Test
    void classpathJars_excludesTestAndRuntimeScopes(@TempDir File dir) {
        Artifact test = artifact("org.example", "test-model", "1.0.0", Artifact.SCOPE_TEST, dir);
        Artifact runtime = artifact("org.example", "runtime-model", "1.0.0", Artifact.SCOPE_RUNTIME, dir);

        List<ModelAncestry.ClasspathJar> jars = AbstractRuneGeneratorMojo.classpathJars(List.of(test, runtime));

        assertTrue(jars.isEmpty());
    }

    @Test
    void classpathJars_excludesArtifactsWithoutAFile() {
        Artifact unresolved = new DefaultArtifact("org.example", "unresolved-model", "1.0.0",
                Artifact.SCOPE_COMPILE, "jar", null, new DefaultArtifactHandler("jar"));

        List<ModelAncestry.ClasspathJar> jars = AbstractRuneGeneratorMojo.classpathJars(List.of(unresolved));

        assertTrue(jars.isEmpty());
    }

    private static Artifact artifact(String groupId, String artifactId, String version, String scope, File dir) {
        Artifact artifact = new DefaultArtifact(groupId, artifactId, version, scope, "jar", null,
                new DefaultArtifactHandler("jar"));
        artifact.setFile(new File(dir, artifactId + ".jar"));
        return artifact;
    }

    private static File createResourcesDir(File basedir) throws IOException {
        File resources = new File(basedir, "src/main/resources");
        Files.createDirectories(resources.toPath());
        return resources;
    }

    @Test
    void readLicense_readsTheGivenFile(@TempDir File dir) throws Exception {
        File licenseFile = new File(dir, "LICENSE.spdx");
        Files.writeString(licenseFile.toPath(), "PackageLicenseDeclared: Apache-2.0\nPackageCopyrightText: Copyright 2021 FINOS\n");

        assertEquals(new SpdxLicense("Apache-2.0", "Copyright 2021 FINOS"), AbstractRuneGeneratorMojo.readLicense(licenseFile));
    }

    @Test
    void readLicense_namesTheFileWhenItIsUnusable(@TempDir File dir) throws Exception {
        File licenseFile = new File(dir, "LICENSE.spdx");
        Files.writeString(licenseFile.toPath(), "PackageLicenseDeclared: Apache-2.0\n");

        MojoExecutionException e = assertThrows(MojoExecutionException.class, () -> AbstractRuneGeneratorMojo.readLicense(licenseFile));
        assertTrue(e.getMessage().startsWith("Cannot use the licence file " + licenseFile), e.getMessage());
    }

    @Test
    void readLicense_isNullWithoutAFile() throws Exception {
        assertNull(AbstractRuneGeneratorMojo.readLicense(null));
    }

    @Test
    void isLicenseChangedSinceLastBuild_tracksTheRecordedLicence(@TempDir File tempDir) throws Exception {
        SpdxLicense apache = new SpdxLicense("Apache-2.0", "Copyright 2021 FINOS");

        assertFalse(AbstractRuneGeneratorMojo.isLicenseChangedSinceLastBuild(tempDir, null));
        assertTrue(AbstractRuneGeneratorMojo.isLicenseChangedSinceLastBuild(tempDir, apache));
        AbstractRuneGeneratorMojo.recordLicense(tempDir, apache);
        assertFalse(AbstractRuneGeneratorMojo.isLicenseChangedSinceLastBuild(tempDir, apache));
        assertTrue(AbstractRuneGeneratorMojo.isLicenseChangedSinceLastBuild(tempDir, new SpdxLicense("Apache-2.0", "Copyright 2022 FINOS")));
        assertTrue(AbstractRuneGeneratorMojo.isLicenseChangedSinceLastBuild(tempDir, null));
    }
}
