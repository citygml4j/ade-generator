/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.binding;

import com.palantir.javapoet.ClassName;
import org.citygml4j.ade.generator.model.TypeDef;

public sealed interface BoundType permits BoundClass, BoundEnum {
    TypeDef def();

    ClassName className();
}
