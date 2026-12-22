/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.model;

import org.citygml4j.core.model.CityGMLVersion;

import java.util.List;

public record ADEModel(String name, String version, CityGMLVersion cityGMLVersion, List<ADENamespace> namespaces) {

    public ADEModel {
        namespaces = List.copyOf(namespaces);
    }
}
