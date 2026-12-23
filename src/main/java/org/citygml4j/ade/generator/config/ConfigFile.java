/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.config;

import com.fasterxml.jackson.annotation.JsonProperty;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

// the JSON configuration file: the identity of the generated module and the overrides for schema components
public record ConfigFile(ADESettings ade, Mapping mapping) {

    public ConfigFile {
        ade = ade != null ? ade : ADESettings.empty();
        mapping = mapping != null ? mapping : Mapping.empty();
    }

    // values given here are overridden by the GeneratorConfig, for example from the command line
    public record ADESettings(String name, String className, String version,
                              @JsonProperty("package") String packageName) {

        public static ADESettings empty() {
            return new ADESettings(null, null, null, null);
        }
    }

    public static ConfigFile empty() {
        return new ConfigFile(null, null);
    }

    public static ConfigFile read(Path file) throws IOException {
        JsonMapper mapper = JsonMapper.builder()
                .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .build();

        try {
            return mapper.readValue(Files.readString(file), ConfigFile.class);
        } catch (JacksonException e) {
            throw new IOException("Failed to read the configuration file " + file + ": " + e.getOriginalMessage(), e);
        }
    }
}
