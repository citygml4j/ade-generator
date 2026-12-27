/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.cli;

import org.citygml4j.ade.generator.TestResources;
import org.citygml4j.ade.generator.cli.logging.LoggerManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.event.Level;
import picocli.CommandLine;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class LauncherTest {
    private static final Path TESTADE = TestResources.path("schemas/testADE.xsd");

    @TempDir
    Path dir;

    // closes the log file, which could not be deleted otherwise
    @AfterEach
    void resetLogging() {
        LoggerManager.configure(Level.INFO, true, null);
    }

    private static int run(String... args) {
        return new Launcher().run(args);
    }

    private int generate(Path schema, String... options) {
        List<String> args = new ArrayList<>(List.of("generate", "--schema", schema.toString(), "--output",
                dir.resolve("out").toString(), "--package", "org.example.testade", "--name", "TestADE", "--quiet",
                "--log-file", dir.resolve("run.log").toString()));
        args.addAll(List.of(options));
        return run(args.toArray(String[]::new));
    }

    private String log() throws Exception {
        return Files.readString(dir.resolve("run.log"));
    }

    @Test
    void helpAndVersionSucceed() {
        assertEquals(CommandLine.ExitCode.OK, run("--help"));
        assertEquals(CommandLine.ExitCode.OK, run("help", "generate"));
        assertEquals(CommandLine.ExitCode.OK, run("generate", "--help"));
        assertEquals(CommandLine.ExitCode.OK, run("--version"));
        assertEquals(CommandLine.ExitCode.OK, run("-V"));
    }

    @Test
    void versionShowsNameAndCopyright() {
        String[] version = new Launcher().getVersion();
        assertEquals(2, version.length);
        assertTrue(version[0].matches("ade-generator \\d+\\.\\d+\\.\\d+.*"), version[0]);
        assertTrue(version[1].matches("Copyright \\(C\\) 2026(-\\d{4})? Claus Nagel <claus.nagel@gmail.com>\n"),
                version[1]);
    }

    @Test
    void missingOptionsAndCommandsAreUsageErrors() {
        assertEquals(CommandLine.ExitCode.USAGE, run());
        assertEquals(CommandLine.ExitCode.USAGE, run("generate", "--schema", "ade.xsd"));
    }

    @Test
    void executionErrorsAreLoggedWithTheirCauses() throws Exception {
        assertEquals(CommandLine.ExitCode.SOFTWARE, generate(Path.of("no-such-schema.xsd")));
        assertTrue(log().contains("ERROR] Failed to generate the ADE module."), log());
        assertTrue(log().contains("no-such-schema.xsd"), log());
        assertTrue(log().contains("WARN] ade-generator execution failed."), log());
    }

    @Test
    void generatesTestADE() throws Exception {
        assertEquals(CommandLine.ExitCode.OK, generate(TESTADE));

        Path java = dir.resolve("out/java/org/example/testade");
        assertTrue(Files.isRegularFile(java.resolve("TestADE.java")));
        assertTrue(Files.isRegularFile(java.resolve("model/BuildingUnderground.java")));
        assertTrue(Files.isRegularFile(java.resolve("adapter/BuildingUndergroundAdapter.java")));
        assertTrue(Files.isRegularFile(java.resolve("module/TestADEModule.java")));
        assertTrue(Files.isRegularFile(java.resolve("walker/TestADEWalker.java")));
        assertEquals(Files.readString(TESTADE), Files.readString(
                dir.resolve("out/resources/org/example/testade/schema/testADE.xsd")));

        assertTrue(log().contains("INFO] Reading ADE schema " + TESTADE.toAbsolutePath().normalize()), log());
        assertTrue(log().contains("INFO] Found CityGML 3.0 ADE with 1 namespace(s)."), log());
        assertTrue(log().contains("INFO] Generation summary:"), log());
        assertTrue(log().contains("INFO] ade-generator successfully completed."), log());
        assertFalse(log().contains("DEBUG]"), log());
    }

    @Test
    void debugLogsTypesAndFiles() throws Exception {
        assertEquals(CommandLine.ExitCode.OK, generate(TESTADE, "--log-level", "debug"));
        assertTrue(log().contains("class org.example.testade.model.BuildingUnderground extends "), log());
        assertTrue(log().contains("DEBUG] Writing "), log());
    }

    @Test
    void writesAJarFile() throws Exception {
        Path jar = dir.resolve("testade.jar");
        assertEquals(CommandLine.ExitCode.OK, generate(TESTADE, "--jar", jar.toString()));
        assertTrue(Files.isRegularFile(jar));
        assertTrue(Files.exists(dir.resolve("out/java")));
        assertTrue(log().contains("INFO] Output JAR file: " + jar.toAbsolutePath().normalize()), log());
        assertTrue(log().contains("INFO] Using citygml4j version "), log());
    }

    @Test
    void previewWritesNoFiles() throws Exception {
        Path jar = dir.resolve("testade.jar");
        assertEquals(CommandLine.ExitCode.OK, generate(TESTADE, "--preview", "--jar", jar.toString()));
        assertFalse(Files.exists(jar));
        assertFalse(Files.exists(dir.resolve("out")));
        assertTrue(log().contains("INFO] Files to be written: "), log());
        assertTrue(log().contains("INFO] Output folder for Java sources: " + dir.resolve("out").resolve("java")
                .toAbsolutePath().normalize()), log());
    }

    @Test
    void configFileErrorsStopTheGeneration() throws Exception {
        Path config = Files.writeString(dir.resolve("config.json"),
                "{\"mapping\": {\"properties\": {\"test:NoSuchType/x\": {\"lod\": 1}}}}");
        assertEquals(CommandLine.ExitCode.SOFTWARE, generate(TESTADE, "--config-file", config.toString()));
        assertFalse(Files.exists(dir.resolve("out")));
        assertTrue(log().contains("ERROR] test:NoSuchType/x: The configuration file entry matches no property"), log());
        assertTrue(log().contains("WARN] No files were written due to 1 error(s)."), log());
    }
}
