/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.codegen;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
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
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

class RoundTripTest {
    private static final String BASE_PACKAGE = "generated.testade";

    private static Path samplesDir() {
        String samplesDir = System.getProperty("citygml4j.samples.dir");
        assertNotNull(samplesDir, "System property citygml4j.samples.dir is not set.");
        return Path.of(samplesDir);
    }

    @Test
    void generatedTestADEWritesWhatTheSampleWrites(@TempDir Path tmp) throws Exception {
        Path classes = GeneratedModule.generate(samplesDir().resolve(
                "src/main/resources/org/citygml4j/ade/testade/schemas/testADE.xsd"), "TestADE", BASE_PACKAGE, tmp)
                .classes();

        Path input = samplesDir().resolve("input/datasets/test_ade_objects_v3.gml");
        String expected = roundTrip(null, "implementing_ades.TestADE", input);
        String actual = roundTrip(classes, BASE_PACKAGE + ".TestADE", input);
        assertTrue(actual.contains("<test:BuildingUnderground"), actual);
        assertEquals(expected, actual);
        assertEquals(adeElements(Files.readString(input), "test"), adeElements(actual, "test"));
    }

    @Test
    void generatedCodeReadsAndWritesEveryKindOfValue(@TempDir Path tmp) throws Exception {
        Path classes = GeneratedModule.generate(Path.of(getClass().getResource("values.xsd").toURI()), "Values",
                BASE_PACKAGE, tmp).classes();
        Path input = Path.of(getClass().getResource("values.gml").toURI());
        String actual = roundTrip(classes, BASE_PACKAGE + ".Values", input);
        assertEquals(adeContent(Files.readString(input)), adeContent(actual), actual);
    }

    // the ADE elements in document order, with their attributes and text
    private List<String> adeContent(String document) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        Document dom = factory.newDocumentBuilder().parse(new InputSource(new StringReader(document)));
        List<String> content = new ArrayList<>();
        NodeList elements = dom.getElementsByTagNameNS("http://example.org/ade/values", "*");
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

    private Map<String, Integer> adeElements(String document, String prefix) {
        Map<String, Integer> elements = new TreeMap<>();
        Matcher matcher = Pattern.compile("<" + prefix + ":(\\w+)").matcher(document);
        while (matcher.find()) {
            elements.merge(matcher.group(1), 1, Integer::sum);
        }

        return elements;
    }

    // the generated classes replace the samples, each run gets a class loader of its own
    private String roundTrip(Path classes, String adeClassName, Path input) throws Exception {
        List<URL> urls = new ArrayList<>();
        if (classes != null) {
            urls.add(classes.toUri().toURL());
        }

        for (String entry : System.getProperty("java.class.path").split(File.pathSeparator)) {
            if (classes == null || !entry.contains("citygml4j-samples")) {
                urls.add(Path.of(entry).toUri().toURL());
            }
        }

        try (URLClassLoader loader = new URLClassLoader(urls.toArray(URL[]::new),
                ClassLoader.getPlatformClassLoader())) {
            return (String) loader.loadClass(RoundTripRunner.class.getName())
                    .getMethod("roundTrip", String.class, String.class)
                    .invoke(null, adeClassName, input.toString());
        }
    }
}
