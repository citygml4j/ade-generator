/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.binding;

import com.palantir.javapoet.ClassName;
import org.citygml4j.ade.generator.model.TypeDef;

import java.lang.reflect.Method;
import java.util.List;

public record BoundClass(TypeDef def, ClassName className, ClassName superclass, boolean adeSuperclass,
                         boolean isAbstract, List<ClassName> interfaces, List<BoundField> fields,
                         boolean overridesAccept, List<Method> stubs) implements BoundType {

    public BoundClass {
        interfaces = List.copyOf(interfaces);
        fields = List.copyOf(fields);
        stubs = List.copyOf(stubs);
    }
}
