/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.codegen.xml;

import com.palantir.javapoet.JavaFile;
import org.citygml4j.ade.generator.binding.Binder;
import org.citygml4j.ade.generator.binding.Binding;
import org.citygml4j.ade.generator.codegen.SourceFormatter;
import org.citygml4j.ade.generator.config.Mapping;
import org.citygml4j.ade.generator.model.ADEModel;
import org.citygml4j.ade.generator.report.Report;
import org.citygml4j.ade.generator.resolve.XMLObjectsSupertypeResolver;
import org.citygml4j.ade.generator.xsd.XSDFrontEnd;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class XMLGeneratorTest {

    private static Path samplesDir() {
        String samplesDir = System.getProperty("citygml4j.samples.dir");
        assertNotNull(samplesDir, "System property citygml4j.samples.dir is not set.");
        return Path.of(samplesDir);
    }

    @Test
    void generatesTestADEAdaptersLikeTheSample() throws Exception {
        Report report = new Report();
        ADEModel model = new XSDFrontEnd(XMLObjectsSupertypeResolver.newInstance(), report).read(samplesDir()
                .resolve("src/main/resources/org/citygml4j/ade/testade/schemas/testADE.xsd"), "TestADE");
        Binding binding = new Binder("implementing_ades", Mapping.empty(), getClass().getClassLoader(), report)
                .bind(model);
        Map<String, String> differences = new TreeMap<>();
        Map<String, String> samples = new TreeMap<>();
        Set<String> generated = new TreeSet<>();
        Path sampleDir = samplesDir().resolve("src/main/java");
        for (JavaFile file : new XMLGenerator("implementing_ades", getClass().getClassLoader(), report)
                .generate(binding)) {
            String name = file.packageName().replace('.', '/') + "/" + file.typeSpec().name() + ".java";
            generated.add(name);
            String actual = SourceFormatter.format(file);
            Path sample = sampleDir.resolve(name);
            String expected = Files.exists(sample) ? withoutHeader(Files.readString(sample)) : "";
            if (!expected.equals(actual)) {
                differences.put(name, actual);
                samples.put(name, expected);
            }
        }

        assertFalse(report.hasErrors(), () -> report.getEntries().toString());

        Set<String> sampleFiles = new TreeSet<>();
        try (var stream = Files.walk(sampleDir.resolve("implementing_ades"))) {
            stream.filter(path -> !path.startsWith(sampleDir.resolve("implementing_ades/model")))
                    .filter(Files::isRegularFile)
                    .forEach(path -> sampleFiles.add(sampleDir.relativize(path).toString().replace('\\', '/')));
        }

        assertEquals(sampleFiles, generated);

        // expected difference: the switch cases are in schema order, the sample does not always follow it
        for (String name : List.of("implementing_ades/adapter/AbstractBuildingUndergroundAdapter.java",
                "implementing_ades/adapter/BuildingPropertiesAdapter.java")) {
            String actual = differences.remove(name);
            assertNotNull(actual, name);
            assertEquals(sortCases(samples.get(name)), sortCases(actual), name);
        }

        // expected difference: the sample calls the superclass also after reading consistsOf
        String buildingUnderground = differences.remove("implementing_ades/adapter/BuildingUndergroundAdapter.java");
        assertNotNull(buildingUnderground);
        assertTrue(buildingUnderground.contains("""
                            object.getConsistsOf().add(reader.getObjectUsingBuilder(BuildingUndergroundPartPropertyAdapter.class));
                        } else {
                            super.buildChildObject(object, name, attributes, reader);
                        }
                """), buildingUnderground);

        // expected difference: the schema is copied to a resource folder below the base package
        String module = differences.remove("implementing_ades/module/TestADEModule.java");
        assertNotNull(module);
        assertEquals(samples.get("implementing_ades/module/TestADEModule.java").replace(
                "/org/citygml4j/ade/testade/schemas/testADE.xsd", "/implementing_ades/schema/testADE.xsd"), module);

        // expected difference: the walker walks all properties that hold objects, always over a copy of a list
        String walker = differences.remove("implementing_ades/walker/TestADEWalker.java");
        assertNotNull(walker);
        assertTrue(walker.contains("""
                        if (buildingUnderground.isSetEnergyPerformanceCertifications()) {
                            for (EnergyPerformanceCertificationProperty property : new ArrayList<>(buildingUnderground.getEnergyPerformanceCertifications())) {
                                walker.visit((AbstractInlineProperty<?>) property);
                            }
                        }

                        if (buildingUnderground.getLod0GenericGeometry() != null) {
                            walker.visit(buildingUnderground.getLod0GenericGeometry());
                        }
                """), walker);
        assertTrue(walker.contains("""
                        if (buildingUnderground.isSetConsistsOf()) {
                            for (BuildingUndergroundPartProperty property : new ArrayList<>(buildingUnderground.getConsistsOf())) {
                                walker.visit((FeatureProperty<?>) property);
                            }
                        }
                """), walker);

        assertEquals(Map.of(), differences);
    }

    // sorts the case blocks of each switch statement
    private static String sortCases(String source) {
        List<String> lines = source.lines().toList();
        List<String> result = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {
            if (!lines.get(i).strip().startsWith("case ")) {
                result.add(lines.get(i));
                continue;
            }

            int indent = lines.get(i).indexOf("case ");
            List<String> blocks = new ArrayList<>();
            while (i < lines.size() && lines.get(i).strip().startsWith("case ")) {
                StringBuilder block = new StringBuilder(lines.get(i++)).append('\n');
                while (i < lines.size() && lines.get(i).indexOf(lines.get(i).strip()) > indent) {
                    block.append(lines.get(i++)).append('\n');
                }

                blocks.add(block.toString());
            }

            Collections.sort(blocks);
            blocks.forEach(block -> result.addAll(block.lines().toList()));
            i--;
        }

        return String.join("\n", result);
    }

    private static String withoutHeader(String source) throws IOException {
        source = source.replace("\r\n", "\n");
        return source.startsWith("/*") ? source.substring(source.indexOf("*/") + 2).stripLeading() : source;
    }
}
