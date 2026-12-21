/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.binding;

import org.citygml4j.ade.generator.model.AdeModel;

import java.util.List;

public record Binding(AdeModel model, List<BoundNamespace> namespaces) {

    public Binding {
        namespaces = List.copyOf(namespaces);
    }
}
