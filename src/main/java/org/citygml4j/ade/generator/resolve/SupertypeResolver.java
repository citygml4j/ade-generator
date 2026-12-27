/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.resolve;

import org.citygml4j.ade.generator.model.CoreRef;

import java.util.Optional;

public interface SupertypeResolver<K> {
    Optional<CoreRef> resolve(K name);

    default Optional<CoreRef> resolveHook(K head) {
        return Optional.empty();
    }
}
