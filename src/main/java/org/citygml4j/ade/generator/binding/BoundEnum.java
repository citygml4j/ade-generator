/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.binding;

import com.palantir.javapoet.ClassName;
import org.citygml4j.ade.generator.model.EnumType;

import java.util.List;

public record BoundEnum(EnumType def, ClassName className, List<Constant> constants) implements BoundType {

    public BoundEnum {
        constants = List.copyOf(constants);
    }

    public record Constant(String name, String value) {
    }
}
