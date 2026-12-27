/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.model;

import java.util.List;

public record ObjectType(String name, boolean isAbstract, SuperRef supertype, List<PropertyDef> properties,
                         List<TypeEncoding> encodings, boolean topLevel) implements TypeDef {

    public ObjectType {
        properties = List.copyOf(properties);
        encodings = List.copyOf(encodings);
    }

    public ObjectType(String name, boolean isAbstract, SuperRef supertype, List<PropertyDef> properties,
                      List<TypeEncoding> encodings) {
        this(name, isAbstract, supertype, properties, encodings, false);
    }
}
