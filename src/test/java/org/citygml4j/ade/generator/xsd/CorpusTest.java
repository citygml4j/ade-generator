/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.xsd;

import org.citygml4j.ade.generator.model.AdeModel;
import org.citygml4j.ade.generator.report.Report;
import org.citygml4j.ade.generator.resolve.XmlObjectsSupertypeResolver;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CorpusTest {
    private static final String UNIT_OF_MEASURE =
            "The type gml:UnitOfMeasureType is not supported: gml-objects has no adapter for it.";

    static Stream<Arguments> corpus() {
        return Stream.of(
                Arguments.of("TestADE 3.0", Path.of(System.getProperty("citygml4j.samples.dir"),
                        "src/main/resources/org/citygml4j/ade/testade/schemas/testADE.xsd"), 1, List.of()),
                Arguments.of("TestADE 2.0",
                        Path.of("C:/devel/java/extension-test-ade/resources/schema/CityGML-TestADE.xsd"), 1,
                        List.of()),
                Arguments.of("Energy ADE 3.0", Path.of("C:/devel/vcs/Energy_ADE/xsd/Energy_ADE_3.0_beta7.xsd"), 1,
                        List.of("nrg3:RegularTimeSeriesFileType/uom: " + UNIT_OF_MEASURE,
                                "nrg3:TypicalValuesTimeSeriesFileType/uom: " + UNIT_OF_MEASURE,
                                "nrg3:SensorConnectionType/uom: " + UNIT_OF_MEASURE)),
                Arguments.of("Noise ADE", Path.of("C:/devel/java/noise-ade-citygml4j/src/main/resources/" +
                                "org/citygml/ade/noise/schema/xml/CityGML-NoiseADE.xsd"), 1,
                        List.of()),
                Arguments.of("3CIM", Path.of("C:/devel/java/citygml-ade-3cim/resources/schema/CityGML-3CIM.xsd"), 1,
                        List.of()),
                Arguments.of("i-UR 1.4",
                        Path.of("C:/devel/java/iur-ade-citygml4j/resources/ade-xjc/UrbanRevitalizationADE.xsd"), 5,
                        List.of("urg:StatisticalGridType/value: Properties of type anyType are not supported.")));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("corpus")
    void mapsAllValueTypes(String name, Path schema, int namespaces, List<String> expectedErrors) throws Exception {
        Assumptions.assumeTrue(Files.exists(schema), "Schema not available locally: " + schema);

        Report report = new Report();
        AdeModel model = new XsdFrontEnd(XmlObjectsSupertypeResolver.newInstance(), report).read(schema, name);

        List<String> errors = report.getEntries().stream()
                .filter(entry -> entry.level() == Report.Level.ERROR)
                .map(entry -> entry.subject() + ": " + entry.message())
                .toList();
        assertEquals(expectedErrors, errors);
        assertEquals(namespaces, model.namespaces().size());
    }
}
