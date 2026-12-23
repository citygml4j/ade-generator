/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.model;

import javax.xml.namespace.QName;

public sealed interface PropertyEncoding permits PropertyEncoding.XML {
    record XML(QName element, QName type) implements PropertyEncoding {
    }
}
