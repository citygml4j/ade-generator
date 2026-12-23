/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator;

import java.net.URISyntaxException;
import java.nio.file.Path;

public class TestResources {

    // name: relative to the resource folder of this package
    public static Path path(String name) {
        try {
            return Path.of(TestResources.class.getResource(name).toURI());
        } catch (URISyntaxException e) {
            throw new IllegalStateException("Invalid test resource " + name, e);
        }
    }
}
