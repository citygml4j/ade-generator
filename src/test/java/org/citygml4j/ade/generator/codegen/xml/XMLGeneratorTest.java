/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.codegen.xml;

import org.citygml4j.ade.generator.TestResources;
import org.citygml4j.ade.generator.binding.Binder;
import org.citygml4j.ade.generator.binding.Binding;
import org.citygml4j.ade.generator.codegen.SourceFormatter;
import org.citygml4j.ade.generator.config.Mapping;
import org.citygml4j.ade.generator.model.ADEModel;
import org.citygml4j.ade.generator.report.Report;
import org.citygml4j.ade.generator.resolve.XMLObjectsSupertypeResolver;
import org.citygml4j.ade.generator.xsd.XSDFrontEnd;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class XMLGeneratorTest {
    private static final Map<String, String> SOURCES = new HashMap<>();

    @BeforeAll
    static void generateTestADE() throws Exception {
        Report report = new Report();
        ADEModel model = new XSDFrontEnd(XMLObjectsSupertypeResolver.newInstance(), report)
                .read(TestResources.path("schemas/testADE.xsd"), "TestADE");
        ClassLoader loader = XMLGeneratorTest.class.getClassLoader();
        Binding binding = new Binder("org.example", Mapping.empty(), loader, report).bind(model);
        new XMLGenerator("org.example", loader, report).generate(binding).forEach(file ->
                SOURCES.put(file.typeSpec().name(), SourceFormatter.format(file)));
        assertFalse(report.hasErrors(), () -> report.getEntries().toString());
    }

    @Test
    void adapterCallsTheSuperclassOnlyForOtherElements() {
        String adapter = SOURCES.get("BuildingUndergroundAdapter");
        assertTrue(adapter.contains("""
                            object.getConsistsOf().add(reader.getObjectUsingBuilder(BuildingUndergroundPartPropertyAdapter.class));
                        } else {
                            super.buildChildObject(object, name, attributes, reader);
                        }
                """), adapter);
    }

    @Test
    void moduleUsesTheSchemaBelowTheBasePackage() {
        String module = SOURCES.get("TestADEModule");
        assertTrue(module.contains("\"/org/example/schema/testADE.xsd\""), module);
    }

    @Test
    void walkerVisitsAllPropertiesThatHoldObjects() {
        String walker = SOURCES.get("TestADEWalker");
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
    }
}
