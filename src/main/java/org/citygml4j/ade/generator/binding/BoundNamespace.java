/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.binding;

import org.citygml4j.ade.generator.model.AdeNamespace;

import java.util.List;

public record BoundNamespace(AdeNamespace namespace, String basePackage, List<BoundType> types,
                             List<PropertyClass> propertyClasses) {

    public BoundNamespace {
        types = List.copyOf(types);
        propertyClasses = List.copyOf(propertyClasses);
    }

    public String modelPackage() {
        return basePackage + ".model";
    }
}
