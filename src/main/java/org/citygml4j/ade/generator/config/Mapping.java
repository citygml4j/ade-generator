/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.config;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

public record Mapping(Map<String, PropertyMapping> properties) {

    public Mapping {
        properties = properties != null ? Map.copyOf(properties) : Map.of();
    }

    // name: the Java field name, for example to avoid a clash with an inherited method
    public record PropertyMapping(Integer lod, String name) {
    }

    public static Mapping empty() {
        return new Mapping(Map.of());
    }

    public static Mapping read(Path file) throws IOException {
        JsonMapper mapper = JsonMapper.builder()
                .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .build();

        try {
            return mapper.readValue(Files.readString(file), Mapping.class);
        } catch (JacksonException e) {
            throw new IOException("Failed to read the mapping file " + file + ": " + e.getOriginalMessage(), e);
        }
    }
}
