/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.roundtrip;

import org.citygml4j.ade.generator.ADEGenerator;
import org.citygml4j.ade.generator.config.GeneratorConfig;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.w3c.dom.Document;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.jar.JarFile;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

class RoundTripTest {
    // the runners by JAR file; null for the samples
    private static final Map<Path, IsolatedRunner> RUNNERS = new HashMap<>();
    private static final Map<String, Path> JARS = new HashMap<>();
    private static final String BASE_PACKAGE = "generated.testade";
    private static final String TEST_ADE_NAMESPACE = "http://www.citygml.org/ade/TestADE/2.0";
    private static final String VALUES_NAMESPACE = "http://example.org/ade/values";
    private static final String TEST_ADE_2_NAMESPACE = "http://www.citygml.org/ade/TestADE/1.0";

    @TempDir
    static Path modules;

    private static Path testADESchema() {
        return samplesDir().resolve("src/main/resources/org/citygml4j/ade/testade/schemas/testADE.xsd");
    }

    private static Path testADEDataset() {
        return samplesDir().resolve("input/datasets/test_ade_objects_v3.gml");
    }

    // uses every element of the TestADE schema
    private static Path allElementsDataset() throws Exception {
        return resource("schemas/test_ade_all_v3.gml");
    }

    private static Path testADE() throws Exception {
        return module("testADE", testADESchema(), "schemas/testADE-config.json", "TestADE");
    }

    private static Path testADE2() throws Exception {
        return module("testADE2", resource("corpus/testade/schema/CityGML-TestADE.xsd"), "corpus/testade/config.json",
                "TestADE");
    }

    private static Path values() throws Exception {
        return module("values", resource("schemas/values.xsd"), null, "Values");
    }

    // generates and compiles each module once
    private static Path module(String key, Path schema, String config, String adeName) throws Exception {
        Path module = JARS.get(key);
        if (module == null) {
            module = GeneratedModule.generate(schema, config != null ? resource(config) : null, adeName, BASE_PACKAGE,
                    modules.resolve(key)).jar();
            JARS.put(key, module);
        }

        return module;
    }

    private static Path resource(String name) throws Exception {
        return Path.of(RoundTripTest.class.getResource("/org/citygml4j/ade/generator/" + name).toURI());
    }

    private static Path samplesDir() {
        String samplesDir = System.getProperty("citygml4j.samples.dir");
        assertNotNull(samplesDir, "System property citygml4j.samples.dir is not set.");
        return Path.of(samplesDir);
    }

    @Test
    void generatedTestADEWritesWhatTheSampleWrites() throws Exception {
        Path module = testADE();
        Path input = testADEDataset();
        String expected = roundTrip(null, "implementing_ades.TestADE", input);
        String actual = roundTrip(module, BASE_PACKAGE + ".TestADE", input);
        assertTrue(actual.contains("<test:BuildingUnderground"), actual);
        assertEquals(expected, actual);
        assertEquals(adeElements(Files.readString(input), "test"), adeElements(actual, "test"));
    }

    @Test
    void generatedTestADEWritesWhatTheSampleWritesForEveryElement() throws Exception {
        Path module = testADE();
        Path input = allElementsDataset();
        Map<String, Integer> inputElements = adeElements(Files.readString(input), "test");
        assertEquals(schemaElements(Files.readString(testADESchema())), inputElements.keySet());

        String expected = roundTrip(null, "implementing_ades.TestADE", input);
        String actual = roundTrip(module, BASE_PACKAGE + ".TestADE", input);
        assertEquals(expected, actual);
        assertTrue(actual.contains("ID_underground_1_wall\""), actual);
        assertEquals(inputElements, adeElements(actual, "test"));
        assertEquals(adeContent(Files.readString(input), TEST_ADE_NAMESPACE),
                adeContent(actual, TEST_ADE_NAMESPACE), actual);
        assertEquals(List.of(), validate(null, "implementing_ades.TestADE", Files.readString(input)));
        assertEquals(List.of(), validate(module, BASE_PACKAGE + ".TestADE", actual));

        String invalid = actual.replace("<test:certificationId>ID_4711</test:certificationId>", "");
        assertNotEquals(actual, invalid);
        assertEquals(1, validate(module, BASE_PACKAGE + ".TestADE", invalid).size());
    }

    // the datasets of the citygml4j 2.x TestADE module
    @ParameterizedTest
    @ValueSource(strings = {"TestLod2OtherConstructions.gml", "TestLod4IndustrialBuildings.gml"})
    void generatedTestADE2ReadsAndWritesTheDatasets(String dataset) throws Exception {
        Path input = resource("corpus/testade/datasets/" + dataset);
        Path module = testADE2();
        String actual = roundTrip(module, BASE_PACKAGE + ".TestADE", input, "v2_0");
        List<String> expected = adeContent(Files.readString(input), TEST_ADE_2_NAMESPACE);
        assertFalse(expected.isEmpty());
        assertEquals(expected, adeContent(actual, TEST_ADE_2_NAMESPACE));
        assertEquals(List.of(), validate(module, BASE_PACKAGE + ".TestADE", Files.readString(input)));
        assertEquals(List.of(), validate(module, BASE_PACKAGE + ".TestADE", actual));

        Map<String, Object> parents = checkParents(module, BASE_PACKAGE + ".TestADE", input, BASE_PACKAGE);
        assertEquals(List.of(), parents.get("violations"));
        assertTrue((int) parents.get("checks") > 0);
    }

    @Test
    void generatedTestADE2ReadsAndWritesEveryElement() throws Exception {
        Path module = testADE2();
        Path input = resource("schemas/test_ade_all_v2.gml");
        Map<String, Integer> inputElements = adeElements(Files.readString(input), "test");
        assertEquals(schemaElements(Files.readString(resource("corpus/testade/schema/CityGML-TestADE.xsd"))),
                inputElements.keySet());

        String actual = roundTrip(module, BASE_PACKAGE + ".TestADE", input, "v2_0");
        // written with the prefix the schema declares
        assertEquals(inputElements, adeElements(actual, "TestADE"));
        assertEquals(adeContent(Files.readString(input), TEST_ADE_2_NAMESPACE),
                adeContent(actual, TEST_ADE_2_NAMESPACE), actual);
        // written through the 2.0 building property adapter, not as a bridge or tunnel surface
        assertTrue(actual.contains("<bldg:WallSurface gml:id=\"ID_wall\">"), actual);
        assertEquals(List.of(), validate(module, BASE_PACKAGE + ".TestADE", Files.readString(input)));
        assertEquals(List.of(), validate(module, BASE_PACKAGE + ".TestADE", actual));

        Map<String, Object> parents = checkParents(module, BASE_PACKAGE + ".TestADE", input, BASE_PACKAGE);
        assertEquals(List.of(), parents.get("violations"));
        assertTrue((int) parents.get("checks") > 0);
    }

    @Test
    void generatedCodeReadsAndWritesEveryKindOfValue() throws Exception {
        Path module = values();
        Path input = resource("schemas/values.gml");
        String actual = roundTrip(module, BASE_PACKAGE + ".Values", input);
        assertEquals(adeContent(Files.readString(input), VALUES_NAMESPACE), adeContent(actual, VALUES_NAMESPACE),
                actual);
    }

    @Test
    void childrenReadByTheGeneratedTestADEHaveTheirParents() throws Exception {
        Path module = testADE();
        Map<String, Object> generated = checkParents(module, BASE_PACKAGE + ".TestADE", testADEDataset(),
                BASE_PACKAGE);
        Map<String, Object> sample = checkParents(null, "implementing_ades.TestADE", testADEDataset(),
                "implementing_ades");

        assertEquals(List.of(), generated.get("violations"));
        assertEquals(List.of(), sample.get("violations"));
        assertTrue((int) generated.get("checks") > 0);
        assertEquals(sample.get("checks"), generated.get("checks"));
    }

    @Test
    void childrenOfEveryTestADEElementHaveTheirParents() throws Exception {
        Path module = testADE();
        Map<String, Object> generated = checkParents(module, BASE_PACKAGE + ".TestADE", allElementsDataset(),
                BASE_PACKAGE);
        Map<String, Object> sample = checkParents(null, "implementing_ades.TestADE", allElementsDataset(),
                "implementing_ades");

        assertEquals(List.of(), generated.get("violations"));
        assertEquals(List.of(), sample.get("violations"));
        assertEquals(sample.get("checks"), generated.get("checks"));
        assertTrue((int) generated.get("checks") > 0);
    }

    @Test
    void childrenReadByTheGeneratedValuesHaveTheirParents() throws Exception {
        Path module = values();
        Map<String, Object> result = checkParents(module, BASE_PACKAGE + ".Values",
                resource("schemas/values.gml"), BASE_PACKAGE);

        assertEquals(List.of(), result.get("violations"));
        assertTrue((int) result.get("checks") > 0);
    }

    @Test
    void parentCheckFindsASetterWithoutAsChild() throws Exception {
        Path module = GeneratedModule.generate(testADESchema(), "TestADE", BASE_PACKAGE,
                modules.resolve("withoutAsChild"),
                (name, source) -> name.equals("BuildingProperties") ?
                        source.replace("this.floorArea = asChild(floorArea);", "this.floorArea = floorArea;") :
                        source).jar();
        Map<String, Object> result = checkParents(module, BASE_PACKAGE + ".TestADE", testADEDataset(),
                BASE_PACKAGE);

        assertEquals(List.of("BuildingProperties.floorArea: the parent is not the object holding it"),
                result.get("violations"));
    }

    // the ADE elements in document order, with their attributes and text
    private List<String> adeContent(String document, String namespace) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        Document dom = factory.newDocumentBuilder().parse(new InputSource(new StringReader(document)));
        List<String> content = new ArrayList<>();
        NodeList elements = dom.getElementsByTagNameNS(namespace, "*");
        for (int i = 0; i < elements.getLength(); i++) {
            org.w3c.dom.Element element = (org.w3c.dom.Element) elements.item(i);
            StringBuilder entry = new StringBuilder(element.getLocalName());
            NamedNodeMap attributes = element.getAttributes();
            List<String> values = new ArrayList<>();
            for (int j = 0; j < attributes.getLength(); j++) {
                Node attribute = attributes.item(j);
                if (!"http://www.w3.org/2000/xmlns/".equals(attribute.getNamespaceURI())) {
                    values.add(attribute.getLocalName() + "=" + attribute.getNodeValue());
                }
            }

            Collections.sort(values);
            entry.append(values);
            if (element.getElementsByTagName("*").getLength() == 0) {
                entry.append(" ").append(element.getTextContent().strip());
            }

            content.add(entry.toString());
        }

        return content;
    }

    // the concrete elements declared by the schema, global and local
    private Set<String> schemaElements(String schema) {
        Set<String> elements = new TreeSet<>();
        Matcher matcher = Pattern.compile("<element (abstract=\"true\" )?(maxOccurs=\"\\w+\" )?" +
                "(minOccurs=\"\\d+\" )?name=\"(\\w+)\"").matcher(schema);
        while (matcher.find()) {
            if (matcher.group(1) == null) {
                elements.add(matcher.group(4));
            }
        }

        return elements;
    }

    private Map<String, Integer> adeElements(String document, String prefix) {
        Map<String, Integer> elements = new TreeMap<>();
        Matcher matcher = Pattern.compile("<" + prefix + ":(\\w+)").matcher(document);
        while (matcher.find()) {
            elements.merge(matcher.group(1), 1, Integer::sum);
        }

        return elements;
    }

    @SuppressWarnings("unchecked")
    private List<String> validate(Path module, String adeClassName, String document) throws Exception {
        return (List<String>) run(module, "validate", adeClassName, document);
    }

    private String roundTrip(Path module, String adeClassName, Path input) throws Exception {
        return (String) run(module, "roundTrip", adeClassName, input.toString());
    }

    private String roundTrip(Path module, String adeClassName, Path input, String version) throws Exception {
        return (String) run(module, "roundTrip", adeClassName, input.toString(), version);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> checkParents(Path module, String adeClassName, Path input, String adePackage)
            throws Exception {
        return (Map<String, Object>) run(module, "checkParents", adeClassName, input.toString(), adePackage);
    }

    @Test
    void jarFileWorksOnTheClasspath(@TempDir Path dir) throws Exception {
        Path jar = dir.resolve("lib/testade.jar");
        ADEGenerator generator = new ADEGenerator(new GeneratorConfig(testADESchema(), dir.resolve("out"),
                "org.example.testade", "Test ADE", null, "1.2", null, jar));
        ADEGenerator.Result result = generator.run();
        assertFalse(result.report().hasErrors(), () -> result.report().getEntries().toString());
        assertTrue(result.files().contains(jar.toAbsolutePath()));
        assertTrue(Files.exists(dir.resolve("out/java/org/example/testade/TestADE.java")));

        try (JarFile file = new JarFile(jar.toFile())) {
            assertEquals("Test ADE", file.getManifest().getMainAttributes().getValue("Implementation-Title"));
            assertEquals("1.2", file.getManifest().getMainAttributes().getValue("Implementation-Version"));
            assertNotNull(file.getEntry("org/example/testade/schema/testADE.xsd"));
        }

        // the round trip uses the ADE that citygml4j has found by itself
        String adeClass = "org.example.testade.TestADE";
        try (IsolatedRunner runner = new IsolatedRunner(jar)) {
            assertEquals(List.of(adeClass), runner.run("loadADEs"));
            String output = (String) runner.run("roundTrip", adeClass, allElementsDataset().toString());
            assertTrue(output.contains("http://www.citygml.org/ade/TestADE/2.0"), output);
            assertEquals(List.of(), runner.run("validate", adeClass, output));
        }

        byte[] first = Files.readAllBytes(jar);
        generator.run();
        assertArrayEquals(first, Files.readAllBytes(jar));
    }

    @Test
    void jarFileHasTheReferencedSchemaFiles(@TempDir Path dir) throws Exception {
        Path jar = dir.resolve("split.jar");
        ADEGenerator.Result result = new ADEGenerator(new GeneratorConfig(
                resource("schemas/split/ade/split.xsd"), dir.resolve("out"),
                "org.example.split", "Split", null, null, null, jar)).run();
        assertFalse(result.report().hasErrors(), () -> result.report().getEntries().toString());

        try (JarFile file = new JarFile(jar.toFile())) {
            assertEquals(List.of("org/example/split/schema/ade/parts/types.xsd",
                            "org/example/split/schema/ade/split.xsd", "org/example/split/schema/common/helper.xsd"),
                    file.stream().map(Object::toString).filter(name -> name.endsWith(".xsd")).sorted().toList());
        }

        String adeClass = "org.example.split.Split";
        try (IsolatedRunner runner = new IsolatedRunner(jar)) {
            String output = (String) runner.run("roundTrip", adeClass, resource("schemas/split/split.gml").toString());
            assertTrue(output.contains(">oil<") && output.contains(">north<"), output);
            assertEquals(List.of(), runner.run("validate", adeClass, output));

            // the restriction of the helper schema applies
            assertNotEquals(List.of(), runner.run("validate", adeClass,
                    output.replace(">north<", ">much too long<")));
        }
    }

    private Object run(Path module, String method, String... arguments) throws Exception {
        IsolatedRunner runner = RUNNERS.get(module);
        if (runner == null) {
            runner = new IsolatedRunner(module);
            RUNNERS.put(module, runner);
        }

        return runner.run(method, arguments);
    }

    @AfterAll
    static void closeRunners() throws Exception {
        for (IsolatedRunner runner : RUNNERS.values()) {
            runner.close();
        }
    }
}
