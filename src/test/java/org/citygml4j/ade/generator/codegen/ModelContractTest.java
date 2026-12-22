/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.codegen;

import org.citygml4j.ade.generator.binding.Binding;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ModelContractTest {
    private static final String BASE_PACKAGE = "generated.contract";

    private static Path testADESchema() {
        String samplesDir = System.getProperty("citygml4j.samples.dir");
        assertNotNull(samplesDir, "System property citygml4j.samples.dir is not set.");
        return Path.of(samplesDir).resolve("src/main/resources/org/citygml4j/ade/testade/schemas/testADE.xsd");
    }

    @Test
    void generatedTestADEKeepsTheContract(@TempDir Path tmp) throws Exception {
        assertContract(GeneratedModule.generate(testADESchema(), "TestADE", BASE_PACKAGE, tmp));
    }

    @Test
    void generatedValuesKeepTheContract(@TempDir Path tmp) throws Exception {
        assertContract(GeneratedModule.generate(Path.of(getClass().getResource("values.xsd").toURI()), "Values",
                BASE_PACKAGE, tmp));
    }

    @Test
    void generatedTestADE2KeepsTheContract(@TempDir Path tmp) throws Exception {
        assertContract(GeneratedModule.generate(Path.of(getClass().getResource("testADE_v2.xsd").toURI()),
                Path.of(getClass().getResource("testADE_v2-mapping.json").toURI()), "TestADE", BASE_PACKAGE, tmp));
    }

    @Test
    void handWrittenSampleKeepsTheContract() throws Exception {
        Binding binding = GeneratedModule.bind(testADESchema(), "TestADE", "implementing_ades");
        ModelContract contract = new ModelContract(binding, getClass().getClassLoader());
        assertEquals(List.of(), contract.check());
        assertTrue(contract.checks() > 0);
    }

    @Test
    void findsTheFormerConsistsOfBugOfTheSample(@TempDir Path tmp) throws Exception {
        // the sample's getter created a ChildList without assigning it to the field
        GeneratedModule module = GeneratedModule.generate(testADESchema(), "TestADE", BASE_PACKAGE, tmp,
                (name, source) -> name.equals("BuildingUnderground") ?
                        source.replace("consistsOf = new ChildList<>(this);", "return new ChildList<>(this);") :
                        source);

        try (URLClassLoader loader = loader(module)) {
            assertEquals(List.of(
                    "BuildingUnderground.consistsOf: the getter returns a new list on each call",
                    "BuildingUnderground.consistsOf: an element added through the getter is lost",
                    "BuildingUnderground.consistsOf: isSet is false after adding"),
                    new ModelContract(module.binding(), loader).check());
        }
    }

    private void assertContract(GeneratedModule module) throws Exception {
        try (URLClassLoader loader = loader(module)) {
            ModelContract contract = new ModelContract(module.binding(), loader);
            assertEquals(List.of(), contract.check());
            assertTrue(contract.checks() > 0);
        }
    }

    private URLClassLoader loader(GeneratedModule module) throws Exception {
        return new URLClassLoader(new URL[]{module.classes().toUri().toURL()}, getClass().getClassLoader());
    }
}
