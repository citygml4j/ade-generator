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

// properties are keyed by <prefix>:<TypeName>/<element>, or by <prefix>:<element> for a CityGML 2.0 hook element;
// namespaces by their URI
public record Mapping(Map<String, NamespaceMapping> namespaces, Map<String, PropertyMapping> properties) {

    public Mapping {
        namespaces = namespaces != null ? Map.copyOf(namespaces) : Map.of();
        properties = properties != null ? Map.copyOf(properties) : Map.of();
    }

    public record NamespaceMapping(String prefix) {
    }

    // name: the Java field name, for example to avoid a clash with an inherited method
    // maxOccurs: the upper bound of a hook property, which the schema cannot declare
    public record PropertyMapping(Integer lod, String name, Integer maxOccurs) {
    }

    public static Mapping empty() {
        return new Mapping(Map.of(), Map.of());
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
