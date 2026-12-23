/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator;

import org.citygml4j.ade.generator.config.GeneratorConfig;
import org.citygml4j.ade.generator.report.Report;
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
    void statisticsMatchTheGeneratedFiles() throws Exception {
        ADEGenerator.Output generated = new ADEGenerator(new GeneratorConfig(testADESchema(), null,
                "org.example.testade", "TestADE", null)).generate();
        ADEGenerator.Statistics statistics = generated.statistics();
        assertEquals(1, statistics.namespaces());
        assertTrue(statistics.objectTypes() > 0 && statistics.hooks() > 0 && statistics.properties() > 0);
        assertEquals(count(generated, "/model/"), statistics.modelClasses());
        assertEquals(count(generated, "/adapter/"), statistics.adapters());
        assertEquals(count(generated, "/module/"), statistics.modules());
        assertEquals(generated.schemaFiles().size(), statistics.schemaFiles());
    }

    private static int count(ADEGenerator.Output output, String folder) {
        return (int) output.sources().keySet().stream().filter(path -> path.contains(folder)).count();
    }

    @Test
    void warnsAboutExistingOutput(@TempDir Path output) throws Exception {
        ADEGenerator generator = new ADEGenerator(new GeneratorConfig(testADESchema(), output,
                "org.example.testade", "TestADE", null));
        assertEquals(List.of(), problems(generator.run().report()));

        // the same files again, also with other line endings, are no problem
        Path model = output.resolve("java/org/example/testade/model");
        Path edited = model.resolve("BuildingUnderground.java");
        Files.writeString(edited, Files.readString(edited).replace("\n", "\r\n"));
        assertEquals(List.of(), problems(generator.generate().report()));

        Files.writeString(edited, Files.readString(edited) + "// edited");
        Path old = Files.writeString(model.resolve("Old.java"), "class Old {}");
        assertEquals(List.of(
                new Report.Entry(Report.Level.WARNING, "output", "1 existing file(s) in the output directory differ " +
                        "from the generated ones. Writing the module overwrites them."),
                new Report.Entry(Report.Level.WARNING, "output", "1 existing Java file(s) in the generated packages " +
                        "are not part of the generated module. They are kept; check whether they are left over from " +
                        "an earlier run.")), problems(generator.generate().report()));
        assertTrue(Files.readString(edited).endsWith("// edited"));

        generator.run();
        assertFalse(Files.readString(edited).endsWith("// edited"));
        assertTrue(Files.exists(old));
    }

    @Test
    void generateReturnsNoFilesOnErrors(@TempDir Path dir) throws Exception {
        Path mapping = Files.writeString(dir.resolve("config.json"),
                "{\"mapping\": {\"properties\": {\"test:NoSuchType/x\": {\"lod\": 1}}}}");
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

    private static Path configFile(Path dir) throws Exception {
        return Files.writeString(dir.resolve("config.json"), """
                {
                  "ade": {
                    "name": "Test ADE from the file",
                    "className": "FileADE",
                    "version": "9.9",
                    "package": "org.example.file"
                  }
                }""");
    }

    @Test
    void configFileSetsTheADESettings(@TempDir Path dir) throws Exception {
        ADEGenerator.Output generated = new ADEGenerator(new GeneratorConfig(testADESchema(), null, null, null,
                configFile(dir))).generate();
        assertEquals(List.of(), problems(generated.report()));

        String adeClass = generated.sources().get("org/example/file/FileADE.java");
        assertNotNull(adeClass, () -> generated.sources().keySet().toString());
        assertTrue(adeClass.contains("return \"Test ADE from the file\";"), adeClass);
        assertTrue(adeClass.contains("return \"9.9\";"), adeClass);
        assertTrue(generated.sources().containsKey("org/example/file/module/FileADEModule.java"));
        assertTrue(generated.sources().containsKey("org/example/file/walker/FileADEWalker.java"));
    }

    @Test
    void configOverridesTheConfigFile(@TempDir Path dir) throws Exception {
        ADEGenerator.Output generated = new ADEGenerator(new GeneratorConfig(testADESchema(), null,
                "org.example.cli", "Test ADE from the command line", "CommandLineADE", "1.1", configFile(dir), null))
                .generate();
        assertEquals(List.of(), problems(generated.report()));

        String adeClass = generated.sources().get("org/example/cli/CommandLineADE.java");
        assertNotNull(adeClass, () -> generated.sources().keySet().toString());
        assertTrue(adeClass.contains("return \"Test ADE from the command line\";"), adeClass);
        assertTrue(adeClass.contains("return \"1.1\";"), adeClass);
    }

    @Test
    void classNameAndVersionAreDerived() throws Exception {
        ADEGenerator.Output generated = new ADEGenerator(new GeneratorConfig(testADESchema(), null,
                "org.example.testade", "Test ADE", null)).generate();
        assertEquals(List.of(), problems(generated.report()));

        String adeClass = generated.sources().get("org/example/testade/TestADE.java");
        assertNotNull(adeClass, () -> generated.sources().keySet().toString());
        assertTrue(adeClass.contains("return \"Test ADE\";"), adeClass);
        assertTrue(adeClass.contains("return \"2.0\";"), adeClass);
    }

    @Test
    void missingOrInvalidSettingsAreErrors() throws Exception {
        ADEGenerator.Output missing = new ADEGenerator(new GeneratorConfig(testADESchema(), null, null, null, null))
                .generate();
        assertEquals(List.of("ade.name", "ade.package"), missing.report().getEntries().stream()
                .filter(entry -> entry.level() == Report.Level.ERROR)
                .map(Report.Entry::subject)
                .toList());
        assertEquals(Map.of(), missing.sources());

        ADEGenerator.Output invalid = new ADEGenerator(new GeneratorConfig(testADESchema(), null, "org.1example",
                "Test ADE", "class", null, null, null)).generate();
        assertEquals(List.of(
                new Report.Entry(Report.Level.ERROR, "ade.package", "The base package org.1example is not a valid " +
                        "Java package name."),
                new Report.Entry(Report.Level.ERROR, "ade.className", "The class name class is not a valid Java " +
                        "class name.")), invalid.report().getEntries());
    }

    @Test
    void missingVersionIsAWarning(@TempDir Path dir) throws Exception {
        Path values = Path.of(getClass().getResource("codegen/values.xsd").toURI());
        String schema = Files.readString(values);
        Path withoutVersion = Files.writeString(dir.resolve("values.xsd"),
                schema.replaceFirst("(targetNamespace=\"[^\"]*\") version=\"1.0\"", "$1"));
        assertNotEquals(schema, Files.readString(withoutVersion));

        ADEGenerator.Output generated = new ADEGenerator(new GeneratorConfig(withoutVersion, null, "org.example.values",
                "Values", null)).generate();
        assertFalse(generated.report().hasErrors(), () -> generated.report().getEntries().toString());
        assertTrue(generated.report().getEntries().stream().anyMatch(entry -> entry.level() == Report.Level.WARNING
                && entry.subject().equals("ade.version")), () -> generated.report().getEntries().toString());
        assertTrue(generated.sources().get("org/example/values/Values.java").contains("return null;"));

        ADEGenerator.Output given = new ADEGenerator(new GeneratorConfig(withoutVersion, null, "org.example.values",
                "Values", null, "3.1", null, null)).generate();
        assertTrue(given.report().getEntries().stream().noneMatch(entry -> entry.subject().equals("ade.version")));
    }

    // warnings and errors, without the note on the generated isValidBoundary
    private static List<Report.Entry> problems(Report report) {
        return report.getEntries().stream().filter(entry -> entry.level() != Report.Level.NOTE).toList();
    }

    private static List<Path> listFiles(Path dir) throws Exception {
        List<Path> files = new ArrayList<>();
        try (var stream = Files.walk(dir)) {
            stream.filter(Files::isRegularFile).forEach(files::add);
        }

        return files;
    }
}
