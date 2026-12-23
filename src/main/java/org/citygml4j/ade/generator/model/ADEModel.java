/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.model;

import org.citygml4j.ade.generator.binding.JavaNames;
import org.citygml4j.core.model.CityGMLVersion;

import java.util.List;

// name: the descriptive name of the ADE; className: the simple name of the main ADE class
public record ADEModel(String name, String className, String version, CityGMLVersion cityGMLVersion,
                       List<ADENamespace> namespaces) {

    public ADEModel {
        namespaces = List.copyOf(namespaces);
    }

    // derives the class name from the name
    public ADEModel(String name, String version, CityGMLVersion cityGMLVersion, List<ADENamespace> namespaces) {
        this(name, JavaNames.className(name), version, cityGMLVersion, namespaces);
    }
}
