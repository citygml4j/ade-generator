/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.config;

import java.nio.file.Path;
import java.util.Objects;

public record GeneratorConfig(Path schema, Path outputDir, String basePackage, String adeName, Path mappingFile) {

    public GeneratorConfig {
        Objects.requireNonNull(schema, "The schema must not be null.");
        Objects.requireNonNull(outputDir, "The output directory must not be null.");
        Objects.requireNonNull(basePackage, "The base package must not be null.");
        Objects.requireNonNull(adeName, "The ADE name must not be null.");
    }
}
