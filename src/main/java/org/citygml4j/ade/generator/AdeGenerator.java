/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator;

import org.citygml4j.ade.generator.config.GeneratorConfig;

public class AdeGenerator {
    private final GeneratorConfig config;

    public AdeGenerator(GeneratorConfig config) {
        this.config = config;
    }

    public GeneratorConfig getConfig() {
        return config;
    }

    public void run() {
        throw new UnsupportedOperationException("Code generation is not implemented yet.");
    }
}
