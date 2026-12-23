/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.resolve;

import org.citygml4j.ade.generator.model.CoreRef;

import java.util.Optional;

public interface SupertypeResolver<K> {
    Optional<CoreRef> resolve(K name);

    // the ADEOf class for the head of CityGML 2.0 hook elements
    default Optional<CoreRef> resolveHook(K head) {
        return Optional.empty();
    }
}
