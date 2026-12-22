/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.model;

public sealed interface ValueRef permits ValueRef.Simple, ValueRef.Library, ValueRef.ADE, ValueRef.Core {
    record Simple(SimpleType type, boolean list) implements ValueRef {

        public Simple(SimpleType type) {
            this(type, false);
        }
    }

    record Library(String className) implements ValueRef {
    }

    record ADE(ADERef type) implements ValueRef {
    }

    record Core(CoreRef type) implements ValueRef {
    }
}
