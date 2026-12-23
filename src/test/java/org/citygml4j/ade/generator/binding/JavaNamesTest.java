/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.binding;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class JavaNamesTest {

    @Test
    void fieldNames() {
        assertEquals("classifier", JavaNames.fieldName("class", false));
        assertEquals("usages", JavaNames.fieldName("usage", true));
        assertEquals("addresses", JavaNames.fieldName("address", true));
        assertEquals("energyPerformanceCertifications", JavaNames.fieldName("energyPerformanceCertification", true));
        assertEquals("facilities", JavaNames.fieldName("facility", true));
        assertEquals("keys", JavaNames.fieldName("key", true));
        assertEquals("equippedWith", JavaNames.fieldName("equippedWith", true));
        assertEquals("consistsOf", JavaNames.fieldName("consistsOf", true));
        assertEquals("function", JavaNames.fieldName("function", false));
        assertEquals("defaultValue", JavaNames.fieldName("default", false));
        assertEquals("lod0GenericGeometry", JavaNames.fieldName("lod0GenericGeometry", false));
        assertEquals("lodMinus1MultiSurface", JavaNames.fieldName("lod-1MultiSurface", false));
        assertEquals("lengthInM", JavaNames.fieldName("length-in-m", false));
    }

    @Test
    void classNames() {
        assertEquals("BuildingUnderground", JavaNames.className("BuildingUnderground"));
        assertEquals("Bas006", JavaNames.className("bas-006"));
        assertEquals("AbstractBuildingUnit", JavaNames.className("_AbstractBuildingUnit"));
        assertEquals("AbstractFacility", JavaNames.className("_Facility"));
    }

    @Test
    void enumConstants() {
        assertEquals("IS_ONLY_HEATED", JavaNames.enumConstant("isOnlyHeated"));
        assertEquals("UNKNOWN", JavaNames.enumConstant("unknown"));
        assertEquals("SOLAR", JavaNames.enumConstant("solar"));
        assertEquals("VALUE_1ST_FLOOR", JavaNames.enumConstant("1st floor"));
        assertEquals("A_B", JavaNames.enumConstant("a-b"));
    }
}
