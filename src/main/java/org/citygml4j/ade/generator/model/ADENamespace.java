/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.model;

import java.net.URI;
import java.util.List;

public record ADENamespace(String uri, String prefix, URI source, List<TypeDef> types) {

    public ADENamespace {
        types = List.copyOf(types);
    }
}
