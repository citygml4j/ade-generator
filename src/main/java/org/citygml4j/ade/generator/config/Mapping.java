/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.config;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;
import java.util.Map;

// keys: <prefix>:<TypeName> for types, <prefix>:<TypeName>/<element> for properties, or <prefix>:<element> for
// CityGML 2.0 hook elements, and the URI for namespaces
public record Mapping(Map<String, NamespaceMapping> namespaces, Map<String, TypeMapping> types,
                      Map<String, PropertyMapping> properties) {

    public Mapping {
        namespaces = namespaces != null ? Map.copyOf(namespaces) : Map.of();
        types = types != null ? Map.copyOf(types) : Map.of();
        properties = properties != null ? Map.copyOf(properties) : Map.of();
    }

    public Mapping(Map<String, NamespaceMapping> namespaces, Map<String, PropertyMapping> properties) {
        this(namespaces, Map.of(), properties);
    }

    public record NamespaceMapping(String prefix, @JsonProperty("package") String packageName) {
    }

    public record TypeMapping(List<String> boundaries, Boolean topLevel) {

        public TypeMapping {
            boundaries = boundaries != null ? List.copyOf(boundaries) : null;
        }

        public TypeMapping(List<String> boundaries) {
            this(boundaries, null);
        }
    }

    // lod and maxOccurs: override the tagged values of the schema
    // maxOccurs: only for hook properties, whose multiplicity the schema cannot declare
    // group: the name of the choice the property belongs to, used in isSet<group> and unset<group>
    public record PropertyMapping(Integer lod, String name, Integer maxOccurs, String group) {

        public PropertyMapping(Integer lod, String name, Integer maxOccurs) {
            this(lod, name, maxOccurs, null);
        }
    }

    public static Mapping empty() {
        return new Mapping(Map.of(), Map.of(), Map.of());
    }
}
