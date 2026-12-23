/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.model;

import java.util.List;

public record EnumType(String name, List<String> values, List<TypeEncoding> encodings) implements TypeDef {

    public EnumType {
        values = List.copyOf(values);
        encodings = List.copyOf(encodings);
    }
}
