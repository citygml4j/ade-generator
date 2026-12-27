/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.model;

import org.citygml4j.ade.generator.binding.JavaNames;
import org.citygml4j.core.model.CityGMLVersion;

import java.net.URI;
import java.util.List;

public record ADEModel(String name, String className, String version, CityGMLVersion cityGMLVersion,
                       List<ADENamespace> namespaces, List<URI> schemaFiles) {

    public ADEModel {
        namespaces = List.copyOf(namespaces);
        schemaFiles = List.copyOf(schemaFiles);
    }

    public ADEModel(String name, String version, CityGMLVersion cityGMLVersion, List<ADENamespace> namespaces) {
        this(name, JavaNames.className(name), version, cityGMLVersion, namespaces, List.of());
    }
}
