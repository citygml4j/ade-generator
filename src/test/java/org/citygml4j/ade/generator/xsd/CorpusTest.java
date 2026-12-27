/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.xsd;

import org.citygml4j.ade.generator.TestResources;
import org.citygml4j.ade.generator.model.ADEModel;
import org.citygml4j.ade.generator.report.Report;
import org.citygml4j.ade.generator.resolve.XMLObjectsSupertypeResolver;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CorpusTest {
    static Stream<Arguments> corpus() throws Exception {
        return Stream.of(
                Arguments.of("TestADE 3.0", resource("schemas/testADE.xsd"), 1, List.of()),
                Arguments.of("TestADE 2.0",
                        TestResources.sample("testade/schema/CityGML-TestADE.xsd"), 1,
                        List.of()),
                Arguments.of("Energy ADE 3.0", TestResources.sample("energy/schema/Energy_ADE_3.0_beta7.xsd"), 1,
                        List.of()),
                Arguments.of("Noise ADE", TestResources.sample("noise/schema/CityGML-NoiseADE.xsd"), 1,
                        List.of()),
                Arguments.of("3CIM", TestResources.sample("3cim/schema/CityGML-3CIM.xsd"), 1,
                        List.of()),
                Arguments.of("i-UR 1.4",
                        TestResources.sample("iur/1.4/schema/UrbanRevitalizationADE.xsd"), 5,
                        List.of()),
                Arguments.of("i-UR 3.2", TestResources.sample("iur/3.2/schema/iur-3.2.xsd"), 5,
                        List.of()),
                Arguments.of("i-UR 4.0", TestResources.sample("iur/4.0/schema/iur-4.0.xsd"), 6,
                        List.of()),
                Arguments.of("Utility Network ADE",
                        TestResources.sample("utility/citygml-3.0/schema/CityGML3.0_UtilityNetworkADE.xsd"), 1,
                        List.of()),
                Arguments.of("Utility Network ADE 2.0",
                        TestResources.sample("utility/citygml-2.0/schema/CityGML_UtilityNetworkADE.xsd"), 1,
                        List.of()));
    }

    private static Path resource(String name) throws Exception {
        return Path.of(CorpusTest.class.getResource("/org/citygml4j/ade/generator/" + name).toURI());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("corpus")
    void mapsAllValueTypes(String name, Path schema, int namespaces, List<String> expectedErrors) throws Exception {
        Report report = new Report();
        ADEModel model = new XSDFrontEnd(XMLObjectsSupertypeResolver.newInstance(), report).read(schema, name);

        List<String> errors = report.getEntries().stream()
                .filter(entry -> entry.level() == Report.Level.ERROR)
                .map(entry -> entry.subject() + ": " + entry.message())
                .toList();
        assertEquals(expectedErrors, errors);
        assertEquals(namespaces, model.namespaces().size());
    }
}
