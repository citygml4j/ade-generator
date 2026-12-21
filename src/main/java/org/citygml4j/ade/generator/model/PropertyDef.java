/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.model;

import java.util.List;

public record PropertyDef(String name, Multiplicity multiplicity, ValueRef value, Association association,
                          ChoiceGroup choice, Integer lod, List<PropertyEncoding> encodings) {

    public PropertyDef {
        encodings = List.copyOf(encodings);
    }
}
