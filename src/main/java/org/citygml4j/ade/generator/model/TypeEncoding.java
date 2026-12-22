/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.model;

import javax.xml.namespace.QName;

public sealed interface TypeEncoding permits TypeEncoding.Xml {
    // baseElement: the global element of a non-ADE base type, which identifies the citygml4j adapter to extend
    record Xml(QName element, QName type, QName substitutionGroup, QName baseElement) implements TypeEncoding {
    }
}
