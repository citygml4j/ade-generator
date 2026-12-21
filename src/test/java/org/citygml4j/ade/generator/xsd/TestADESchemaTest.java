/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.xsd;

import com.sun.xml.xsom.XSComplexType;
import com.sun.xml.xsom.XSElementDecl;
import com.sun.xml.xsom.XSSchema;
import com.sun.xml.xsom.XSSchemaSet;
import org.citygml4j.xml.schema.CityGMLSchemaHandler;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class TestADESchemaTest {
    static final String TESTADE_NAMESPACE = "http://www.citygml.org/ade/TestADE/2.0";

    static Path testADESchema() {
        String samplesDir = System.getProperty("citygml4j.samples.dir");
        assertNotNull(samplesDir, "System property citygml4j.samples.dir is not set.");
        return Path.of(samplesDir, "src/main/resources/org/citygml4j/ade/testade/schemas/testADE.xsd");
    }

    @Test
    void loadsTestADESchemaOffline() throws Exception {
        CityGMLSchemaHandler handler = CityGMLSchemaHandler.newInstance();
        handler.parseSchema(testADESchema());

        XSSchemaSet schemaSet = handler.getSchemaSet(TESTADE_NAMESPACE);
        assertNotNull(schemaSet, "No schema set for the TestADE namespace.");

        XSSchema schema = schemaSet.getSchema(TESTADE_NAMESPACE);
        assertNotNull(schema);
        assertEquals(12, schema.getElementDecls().size());

        XSElementDecl building = schema.getElementDecl("IndustrialBuilding");
        assertEquals("Building", building.getSubstAffiliation().getName());
        assertEquals("http://www.opengis.net/citygml/building/3.0",
                building.getSubstAffiliation().getTargetNamespace());

        // the import with the broken location "ttp://..." must still resolve
        XSComplexType roofSurface = schema.getComplexType("SolarRoofSurfaceType");
        assertEquals("RoofSurfaceType", roofSurface.getBaseType().getName());
        assertEquals("http://www.opengis.net/citygml/construction/3.0",
                roofSurface.getBaseType().getTargetNamespace());
    }
}
