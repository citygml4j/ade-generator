/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator;

import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;

public class TestResources {

    public static Path path(String name) {
        try {
            return Path.of(TestResources.class.getResource(name).toURI());
        } catch (URISyntaxException e) {
            throw new IllegalStateException("Invalid test resource " + name, e);
        }
    }

    // relative to resources/samples, the tests run in the project directory
    public static Path sample(String name) {
        Path path = Path.of("resources", "samples").resolve(name).toAbsolutePath();
        if (!Files.exists(path)) {
            throw new IllegalStateException("Missing sample " + path);
        }

        return path;
    }
}
