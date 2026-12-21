/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.model;

import java.util.List;

public sealed interface TypeDef permits ObjectType, HookType, EnumType {
    String name();

    List<TypeEncoding> encodings();
}
