/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator;

import org.citygml4j.ade.generator.config.GeneratorConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ADEGeneratorTest {

    private static Path testADESchema() {
        return Path.of(System.getProperty("citygml4j.samples.dir"))
                .resolve("src/main/resources/org/citygml4j/ade/testade/schemas/testADE.xsd");
    }

    @Test
    void generateReturnsWhatRunWrites(@TempDir Path output) throws Exception {
        ADEGenerator.Output generated = new ADEGenerator(new GeneratorConfig(testADESchema(), null,
                "org.example.testade", "TestADE", null)).generate();
        assertFalse(generated.report().hasErrors(), () -> generated.report().getEntries().toString());
        assertEquals(List.of(), listFiles(output));

        assertTrue(generated.sources().containsKey("org/example/testade/model/BuildingUnderground.java"));
        assertTrue(generated.sources().containsKey("org/example/testade/walker/TestADEWalker.java"));
        assertEquals(Map.of("org/example/testade/schema/testADE.xsd", testADESchema()), generated.schemaFiles());

        ADEGenerator.Result result = new ADEGenerator(new GeneratorConfig(testADESchema(), output,
                "org.example.testade", "TestADE", null)).run();
        assertEquals(generated.report().getEntries(), result.report().getEntries());
        assertEquals(generated.sources().size() + generated.schemaFiles().size(), result.files().size());
        for (Map.Entry<String, String> entry : generated.sources().entrySet()) {
            assertEquals(entry.getValue(), Files.readString(output.resolve(ADEGenerator.JAVA_FOLDER)
                    .resolve(entry.getKey())), entry.getKey());
        }

        assertEquals(Files.readString(testADESchema()), Files.readString(output.resolve(ADEGenerator.RESOURCES_FOLDER)
                .resolve("org/example/testade/schema/testADE.xsd")));
    }

    @Test
    void generateReturnsNoFilesOnErrors(@TempDir Path dir) throws Exception {
        Path mapping = Files.writeString(dir.resolve("mapping.json"),
                "{\"properties\": {\"test:NoSuchType/x\": {\"lod\": 1}}}");
        ADEGenerator.Output generated = new ADEGenerator(new GeneratorConfig(testADESchema(), null,
                "org.example.testade", "TestADE", mapping)).generate();
        assertTrue(generated.report().hasErrors());
        assertEquals(Map.of(), generated.sources());
        assertEquals(Map.of(), generated.schemaFiles());
    }

    @Test
    void runNeedsAnOutputDirectory() {
        ADEGenerator generator = new ADEGenerator(new GeneratorConfig(testADESchema(), null, "org.example.testade",
                "TestADE", null));
        assertThrows(IllegalStateException.class, generator::run);
    }

    private static List<Path> listFiles(Path dir) throws Exception {
        List<Path> files = new ArrayList<>();
        try (var stream = Files.walk(dir)) {
            stream.filter(Files::isRegularFile).forEach(files::add);
        }

        return files;
    }
}
