/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.binding;

import com.palantir.javapoet.ClassName;
import com.palantir.javapoet.ParameterizedTypeName;
import com.palantir.javapoet.TypeName;
import org.citygml4j.ade.generator.model.PropertyDef;

import java.util.List;

public record BoundField(PropertyDef def, String name, TypeName type, boolean list, boolean child, Integer lod,
                         boolean overrides) {

    public TypeName fieldType() {
        return list ? ParameterizedTypeName.get(ClassName.get(List.class), type) : type;
    }

    public String getter() {
        return "get" + JavaNames.capitalize(name);
    }

    public String setter() {
        return "set" + JavaNames.capitalize(name);
    }

    public String isSet() {
        return "isSet" + JavaNames.capitalize(name);
    }
}
