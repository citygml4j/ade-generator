/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.model;

import javax.xml.namespace.QName;

public sealed interface TypeEncoding permits TypeEncoding.Xml {
    record Xml(QName element, QName type, QName substitutionGroup) implements TypeEncoding {
    }
}
