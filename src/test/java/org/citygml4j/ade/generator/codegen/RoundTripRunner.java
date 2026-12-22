/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.codegen;

import org.citygml4j.core.ade.ADE;
import org.citygml4j.core.ade.ADERegistry;
import org.citygml4j.core.model.CityGMLVersion;
import org.citygml4j.core.model.core.AbstractFeature;
import org.citygml4j.xml.CityGMLContext;
import org.citygml4j.xml.module.citygml.CoreModule;
import org.citygml4j.xml.reader.CityGMLReader;
import org.citygml4j.xml.writer.CityGMLWriter;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

// runs in a class loader of its own, so that each ADE gets its own citygml4j registries
public class RoundTripRunner {

    public static String roundTrip(String adeClassName, String input) throws Exception {
        ClassLoader loader = RoundTripRunner.class.getClassLoader();
        ADE ade = (ADE) loader.loadClass(adeClassName).getDeclaredConstructor().newInstance();
        ADERegistry.getInstance().loadADE(ade);

        CityGMLContext context = CityGMLContext.newInstance(loader);
        AbstractFeature feature;
        try (CityGMLReader reader = context.createCityGMLInputFactory().createCityGMLReader(Path.of(input))) {
            feature = reader.next();
        }

        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (CityGMLWriter writer = context.createCityGMLOutputFactory(CityGMLVersion.v3_0)
                .createCityGMLWriter(output, StandardCharsets.UTF_8.name())) {
            writer.withIndent("  ")
                    .withDefaultPrefixes()
                    .withDefaultNamespace(CoreModule.of(CityGMLVersion.v3_0).getNamespaceURI())
                    .write(feature);
        }

        return output.toString(StandardCharsets.UTF_8);
    }
}
