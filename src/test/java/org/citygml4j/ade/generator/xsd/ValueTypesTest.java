/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.xsd;

import org.junit.jupiter.api.Test;
import org.xmlobjects.builder.ObjectBuilder;
import org.xmlobjects.serializer.ObjectSerializer;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ValueTypesTest {

    @Test
    void libraryClassesAndAdaptersExist() throws Exception {
        assertFalse(ValueTypes.libraryTypes().isEmpty());
        for (var entry : ValueTypes.libraryTypes().entrySet()) {
            ValueTypes.LibraryType type = entry.getValue();
            Class<?> modelClass = Class.forName(type.className());

            switch (type.encoding()) {
                case ADAPTER -> {
                    Class<?> adapterClass = Class.forName(type.adapterClassName());
                    assertTrue(ObjectBuilder.class.isAssignableFrom(adapterClass), entry.getKey() + " builder");
                    assertTrue(ObjectSerializer.class.isAssignableFrom(adapterClass), entry.getKey() + " serializer");
                }
                case ENUM -> {
                    assertTrue(modelClass.isEnum(), entry.getKey() + " enum");
                    assertEquals(modelClass, modelClass.getMethod("fromValue", String.class).getReturnType(),
                            entry.getKey() + " fromValue");
                    assertEquals(String.class, modelClass.getMethod("toValue").getReturnType(),
                            entry.getKey() + " toValue");
                }
                case DOUBLE_LIST -> {
                    Method fromList = modelClass.getMethod("fromList", List.class);
                    assertTrue(Modifier.isStatic(fromList.getModifiers()), entry.getKey() + " fromList");
                    assertEquals(modelClass, fromList.getReturnType(), entry.getKey() + " fromList");
                    assertEquals(List.class, modelClass.getMethod("toList").getReturnType(),
                            entry.getKey() + " toList");
                }
            }
        }
    }
}
