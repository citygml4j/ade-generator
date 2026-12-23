/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.binding;

import org.citygml4j.ade.generator.model.ADEModel;

import java.util.List;

public record Binding(ADEModel model, List<BoundNamespace> namespaces) {

    public Binding {
        namespaces = List.copyOf(namespaces);
    }
}
