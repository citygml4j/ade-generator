/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.codegen;

import org.citygml4j.ade.generator.ADEGenerator;
import org.citygml4j.ade.generator.config.GeneratorConfig;
import org.junit.jupiter.api.Assumptions;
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
import java.io.File;
import java.io.StringReader;
import java.net.URL;
import java.net.URLClassLoader;
import java.net.URLConnection;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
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
    private static final String BASE_PACKAGE = "generated.testade";
    private static final String TEST_ADE_NAMESPACE = "http://www.citygml.org/ade/TestADE/2.0";
    private static final String VALUES_NAMESPACE = "http://example.org/ade/values";
    private static final String TEST_ADE_2_NAMESPACE = "http://www.citygml.org/ade/TestADE/1.0";
    private static final Path TEST_ADE_2_DATASETS = Path.of("C:/devel/java/extension-test-ade/resources/datasets");

    private static Path testADESchema() {
        return samplesDir().resolve("src/main/resources/org/citygml4j/ade/testade/schemas/testADE.xsd");
    }

    private static Path testADEDataset() {
        return samplesDir().resolve("input/datasets/test_ade_objects_v3.gml");
    }

    // uses every element of the TestADE schema
    private static Path allElementsDataset() throws Exception {
        return Path.of(RoundTripTest.class.getResource("test_ade_all_v3.gml").toURI());
    }

    private static GeneratedModule testADE(Path tmp) throws Exception {
        return GeneratedModule.generate(testADESchema(), resource("testADE-config.json"), "TestADE", BASE_PACKAGE,
                tmp);
    }

    private static GeneratedModule testADE2(Path tmp) throws Exception {
        return GeneratedModule.generate(resource("testADE_v2.xsd"), resource("testADE_v2-config.json"), "TestADE",
                BASE_PACKAGE, tmp);
    }

    private static Path resource(String name) throws Exception {
        return Path.of(RoundTripTest.class.getResource(name).toURI());
    }

    private static Path samplesDir() {
        String samplesDir = System.getProperty("citygml4j.samples.dir");
        assertNotNull(samplesDir, "System property citygml4j.samples.dir is not set.");
        return Path.of(samplesDir);
    }

    @Test
    void generatedTestADEWritesWhatTheSampleWrites(@TempDir Path tmp) throws Exception {
        Path classes = testADE(tmp).classes();
        Path input = testADEDataset();
        String expected = roundTrip(null, "implementing_ades.TestADE", input);
        String actual = roundTrip(classes, BASE_PACKAGE + ".TestADE", input);
        assertTrue(actual.contains("<test:BuildingUnderground"), actual);
        assertEquals(expected, actual);
        assertEquals(adeElements(Files.readString(input), "test"), adeElements(actual, "test"));
    }

    @Test
    void generatedTestADEWritesWhatTheSampleWritesForEveryElement(@TempDir Path tmp) throws Exception {
        Path classes = testADE(tmp).classes();
        Path input = allElementsDataset();
        Map<String, Integer> inputElements = adeElements(Files.readString(input), "test");
        assertEquals(schemaElements(Files.readString(testADESchema())), inputElements.keySet());

        String expected = roundTrip(null, "implementing_ades.TestADE", input);
        String actual = roundTrip(classes, BASE_PACKAGE + ".TestADE", input);
        assertEquals(expected, actual);
        assertTrue(actual.contains("ID_underground_1_wall\""), actual);
        assertEquals(inputElements, adeElements(actual, "test"));
        assertEquals(adeContent(Files.readString(input), TEST_ADE_NAMESPACE),
                adeContent(actual, TEST_ADE_NAMESPACE), actual);
        assertEquals(List.of(), validate(null, "implementing_ades.TestADE", Files.readString(input)));
        assertEquals(List.of(), validate(classes, BASE_PACKAGE + ".TestADE", actual));

        String invalid = actual.replace("<test:certificationId>ID_4711</test:certificationId>", "");
        assertNotEquals(actual, invalid);
        assertEquals(1, validate(classes, BASE_PACKAGE + ".TestADE", invalid).size());
    }

    // the datasets of the citygml4j 2.x TestADE module, if available locally
    @ParameterizedTest
    @ValueSource(strings = {"TestLod2OtherConstructions.gml", "TestLod4IndustrialBuildings.gml"})
    void generatedTestADE2ReadsAndWritesTheDatasets(String dataset, @TempDir Path tmp) throws Exception {
        Path input = TEST_ADE_2_DATASETS.resolve(dataset);
        Assumptions.assumeTrue(Files.exists(input), "Dataset not available locally: " + input);

        Path classes = testADE2(tmp).classes();
        String actual = roundTrip(classes, BASE_PACKAGE + ".TestADE", input, "v2_0");
        List<String> expected = adeContent(Files.readString(input), TEST_ADE_2_NAMESPACE);
        assertFalse(expected.isEmpty());
        assertEquals(expected, adeContent(actual, TEST_ADE_2_NAMESPACE));
        assertEquals(List.of(), validate(classes, BASE_PACKAGE + ".TestADE", Files.readString(input)));
        assertEquals(List.of(), validate(classes, BASE_PACKAGE + ".TestADE", actual));

        Map<String, Object> parents = checkParents(classes, BASE_PACKAGE + ".TestADE", input, BASE_PACKAGE);
        assertEquals(List.of(), parents.get("violations"));
        assertTrue((int) parents.get("checks") > 0);
    }

    @Test
    void generatedTestADE2ReadsAndWritesEveryElement(@TempDir Path tmp) throws Exception {
        Path classes = testADE2(tmp).classes();
        Path input = resource("test_ade_all_v2.gml");
        Map<String, Integer> inputElements = adeElements(Files.readString(input), "test");
        assertEquals(schemaElements(Files.readString(resource("testADE_v2.xsd"))), inputElements.keySet());

        String actual = roundTrip(classes, BASE_PACKAGE + ".TestADE", input, "v2_0");
        // written with the prefix the schema declares
        assertEquals(inputElements, adeElements(actual, "TestADE"));
        assertEquals(adeContent(Files.readString(input), TEST_ADE_2_NAMESPACE),
                adeContent(actual, TEST_ADE_2_NAMESPACE), actual);
        // written through the 2.0 building property adapter, not as a bridge or tunnel surface
        assertTrue(actual.contains("<bldg:WallSurface gml:id=\"ID_wall\">"), actual);
        assertEquals(List.of(), validate(classes, BASE_PACKAGE + ".TestADE", Files.readString(input)));
        assertEquals(List.of(), validate(classes, BASE_PACKAGE + ".TestADE", actual));

        Map<String, Object> parents = checkParents(classes, BASE_PACKAGE + ".TestADE", input, BASE_PACKAGE);
        assertEquals(List.of(), parents.get("violations"));
        assertTrue((int) parents.get("checks") > 0);
    }

    @Test
    void generatedCodeReadsAndWritesEveryKindOfValue(@TempDir Path tmp) throws Exception {
        Path classes = GeneratedModule.generate(Path.of(getClass().getResource("values.xsd").toURI()), "Values",
                BASE_PACKAGE, tmp).classes();
        Path input = Path.of(getClass().getResource("values.gml").toURI());
        String actual = roundTrip(classes, BASE_PACKAGE + ".Values", input);
        assertEquals(adeContent(Files.readString(input), VALUES_NAMESPACE), adeContent(actual, VALUES_NAMESPACE),
                actual);
    }

    @Test
    void childrenReadByTheGeneratedTestADEHaveTheirParents(@TempDir Path tmp) throws Exception {
        Path classes = testADE(tmp).classes();
        Map<String, Object> generated = checkParents(classes, BASE_PACKAGE + ".TestADE", testADEDataset(),
                BASE_PACKAGE);
        Map<String, Object> sample = checkParents(null, "implementing_ades.TestADE", testADEDataset(),
                "implementing_ades");

        assertEquals(List.of(), generated.get("violations"));
        assertEquals(List.of(), sample.get("violations"));
        assertTrue((int) generated.get("checks") > 0);
        assertEquals(sample.get("checks"), generated.get("checks"));
    }

    @Test
    void childrenOfEveryTestADEElementHaveTheirParents(@TempDir Path tmp) throws Exception {
        Path classes = testADE(tmp).classes();
        Map<String, Object> generated = checkParents(classes, BASE_PACKAGE + ".TestADE", allElementsDataset(),
                BASE_PACKAGE);
        Map<String, Object> sample = checkParents(null, "implementing_ades.TestADE", allElementsDataset(),
                "implementing_ades");

        assertEquals(List.of(), generated.get("violations"));
        assertEquals(List.of(), sample.get("violations"));
        assertEquals(sample.get("checks"), generated.get("checks"));
        assertTrue((int) generated.get("checks") > 0);
    }

    @Test
    void childrenReadByTheGeneratedValuesHaveTheirParents(@TempDir Path tmp) throws Exception {
        Path classes = GeneratedModule.generate(Path.of(getClass().getResource("values.xsd").toURI()), "Values",
                BASE_PACKAGE, tmp).classes();
        Map<String, Object> result = checkParents(classes, BASE_PACKAGE + ".Values",
                Path.of(getClass().getResource("values.gml").toURI()), BASE_PACKAGE);

        assertEquals(List.of(), result.get("violations"));
        assertTrue((int) result.get("checks") > 0);
    }

    @Test
    void parentCheckFindsASetterWithoutAsChild(@TempDir Path tmp) throws Exception {
        Path classes = GeneratedModule.generate(testADESchema(), "TestADE", BASE_PACKAGE, tmp,
                (name, source) -> name.equals("BuildingProperties") ?
                        source.replace("this.floorArea = asChild(floorArea);", "this.floorArea = floorArea;") :
                        source).classes();
        Map<String, Object> result = checkParents(classes, BASE_PACKAGE + ".TestADE", testADEDataset(),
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
    private List<String> validate(Path classes, String adeClassName, String document) throws Exception {
        return (List<String>) run(classes, "validate", adeClassName, document);
    }

    private String roundTrip(Path classes, String adeClassName, Path input) throws Exception {
        return (String) run(classes, "roundTrip", adeClassName, input.toString());
    }

    private String roundTrip(Path classes, String adeClassName, Path input, String version) throws Exception {
        return (String) run(classes, "roundTrip", adeClassName, input.toString(), version);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> checkParents(Path classes, String adeClassName, Path input, String adePackage)
            throws Exception {
        return (Map<String, Object>) run(classes, "checkParents", adeClassName, input.toString(), adePackage);
    }

    @Test
    void jarFileWorksOnTheClasspath(@TempDir Path dir) throws Exception {
        // a cached connection would keep the JAR file open
        URLConnection.setDefaultUseCaches("jar", false);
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

        assertEquals(List.of("org.example.testade.TestADE"), run(jar, "loadADEs"));
        String adeClass = "org.example.testade.TestADE";
        String output = (String) run(jar, "roundTrip", adeClass, allElementsDataset().toString());
        assertTrue(output.contains("http://www.citygml.org/ade/TestADE/2.0"), output);
        assertEquals(List.of(), run(jar, "validate", adeClass, output));

        byte[] first = Files.readAllBytes(jar);
        generator.run();
        assertArrayEquals(first, Files.readAllBytes(jar));
    }

    @Test
    void jarFileHasTheReferencedSchemaFiles(@TempDir Path dir) throws Exception {
        URLConnection.setDefaultUseCaches("jar", false);
        Path jar = dir.resolve("split.jar");
        ADEGenerator.Result result = new ADEGenerator(new GeneratorConfig(
                Path.of(getClass().getResource("split/ade/split.xsd").toURI()), dir.resolve("out"),
                "org.example.split", "Split", null, null, null, jar)).run();
        assertFalse(result.report().hasErrors(), () -> result.report().getEntries().toString());

        try (JarFile file = new JarFile(jar.toFile())) {
            assertEquals(List.of("org/example/split/schema/ade/parts/types.xsd",
                            "org/example/split/schema/ade/split.xsd", "org/example/split/schema/common/helper.xsd"),
                    file.stream().map(Object::toString).filter(name -> name.endsWith(".xsd")).sorted().toList());
        }

        String adeClass = "org.example.split.Split";
        String output = (String) run(jar, "roundTrip", adeClass,
                Path.of(getClass().getResource("split/split.gml").toURI()).toString());
        assertTrue(output.contains(">oil<") && output.contains(">north<"), output);
        assertEquals(List.of(), run(jar, "validate", adeClass, output));

        // the restriction of the helper schema applies
        assertNotEquals(List.of(), run(jar, "validate", adeClass, output.replace(">north<", ">much too long<")));
    }

    // the generated classes replace the samples, each run gets a class loader of its own
    private Object run(Path classes, String method, String... arguments) throws Exception {
        List<URL> urls = new ArrayList<>();
        if (classes != null) {
            urls.add(classes.toUri().toURL());
        }

        for (String entry : System.getProperty("java.class.path").split(File.pathSeparator)) {
            if (classes == null || !entry.contains("citygml4j-samples")) {
                urls.add(Path.of(entry).toUri().toURL());
            }
        }

        Class<?>[] types = new Class<?>[arguments.length];
        Arrays.fill(types, String.class);
        try (URLClassLoader loader = new URLClassLoader(urls.toArray(URL[]::new),
                ClassLoader.getPlatformClassLoader())) {
            return loader.loadClass(RoundTripRunner.class.getName())
                    .getMethod(method, types)
                    .invoke(null, (Object[]) arguments);
        }
    }
}
