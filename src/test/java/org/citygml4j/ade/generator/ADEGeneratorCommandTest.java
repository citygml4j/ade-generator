/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import picocli.CommandLine;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class ADEGeneratorCommandTest {

    @Test
    void helpAndVersionSucceed() {
        assertEquals(CommandLine.ExitCode.OK, ADEGeneratorCommand.execute(new String[]{"--help"}));
        assertEquals(CommandLine.ExitCode.OK, ADEGeneratorCommand.execute(new String[]{"--version"}));
    }

    @Test
    void missingOptionsAreUsageErrors() {
        assertEquals(CommandLine.ExitCode.USAGE, ADEGeneratorCommand.execute(new String[]{"--schema", "ade.xsd"}));
    }

    @Test
    void executionErrorsAreReportedWithoutStackTrace() {
        assertEquals(CommandLine.ExitCode.SOFTWARE, ADEGeneratorCommand.execute(new String[]{
                "--schema", "ade.xsd", "--output", "out", "--package", "org.example", "--name", "Example"}));
    }

    @Test
    void generatesTestADE(@TempDir Path output) throws Exception {
        Path schema = Path.of(System.getProperty("citygml4j.samples.dir"))
                .resolve("src/main/resources/org/citygml4j/ade/testade/schemas/testADE.xsd");
        assertEquals(CommandLine.ExitCode.OK, ADEGeneratorCommand.execute(new String[]{
                "--schema", schema.toString(), "--output", output.toString(), "--package", "org.example.testade",
                "--name", "TestADE"}));

        Path java = output.resolve("java/org/example/testade");
        assertTrue(Files.isRegularFile(java.resolve("TestADE.java")));
        assertTrue(Files.isRegularFile(java.resolve("model/BuildingUnderground.java")));
        assertTrue(Files.isRegularFile(java.resolve("adapter/BuildingUndergroundAdapter.java")));
        assertTrue(Files.isRegularFile(java.resolve("module/TestADEModule.java")));
        assertTrue(Files.isRegularFile(java.resolve("walker/TestADEWalker.java")));
        assertEquals(Files.readString(schema), Files.readString(
                output.resolve("resources/org/example/testade/schema/testADE.xsd")));
    }

    @Test
    void mappingFileErrorsStopTheGeneration(@TempDir Path output) throws Exception {
        Path schema = Path.of(System.getProperty("citygml4j.samples.dir"))
                .resolve("src/main/resources/org/citygml4j/ade/testade/schemas/testADE.xsd");
        Path config = Files.writeString(output.resolve("config.json"),
                "{\"mapping\": {\"properties\": {\"test:NoSuchType/x\": {\"lod\": 1}}}}");
        assertEquals(CommandLine.ExitCode.SOFTWARE, ADEGeneratorCommand.execute(new String[]{
                "--schema", schema.toString(), "--output", output.toString(), "--package", "org.example.testade",
                "--name", "TestADE", "--config", config.toString()}));
        assertFalse(Files.exists(output.resolve("java")));
    }
}
