/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.config;

import java.nio.file.Path;
import java.util.Objects;

/**
 * The configuration of an {@link org.citygml4j.ade.generator.ADEGenerator} run.
 *
 * <p>The mapping file is an optional JSON file with overrides that the schema cannot express, such as namespace
 * prefixes, Java field names, the LoD of geometry properties, the upper bound of CityGML 2.0 hook properties, the
 * names of choice groups and the boundaries of spaces. Its entries refer to schema components in the form the report
 * uses for its subjects, so that a reported problem can be copied into the file:
 *
 * <pre>{@code
 * {
 *   "namespaces": { "http://example.org/ade/noise": { "prefix": "noise" } },
 *   "types": {
 *     "noise:FacilityType": { "boundaries": ["con:AbstractConstructionSurfaceType"] }
 *   },
 *   "properties": {
 *     "noise:FacilityType/description": { "name": "facilityDescription" },
 *     "noise:FacilityType/lod2Geometry": { "lod": 2 },
 *     "noise:FacilityType/textValue": { "group": "value" },
 *     "noise:immissionPoints": { "maxOccurs": 1 }
 *   }
 * }
 * }</pre>
 *
 * @param schema      the XML schema file of the ADE
 * @param outputDir   the directory {@link org.citygml4j.ade.generator.ADEGenerator#run()} writes the generated
 *                    files to, or {@code null} if the files are only generated in memory with
 *                    {@link org.citygml4j.ade.generator.ADEGenerator#generate()}
 * @param basePackage the Java package of the generated module, for example {@code org.example.noise}
 * @param adeName     the name of the ADE, used for the generated classes such as {@code <adeName>Module}
 * @param mappingFile the mapping file, or {@code null} if there is none
 */
public record GeneratorConfig(Path schema, Path outputDir, String basePackage, String adeName, Path mappingFile) {

    public GeneratorConfig {
        Objects.requireNonNull(schema, "The schema must not be null.");
        Objects.requireNonNull(basePackage, "The base package must not be null.");
        Objects.requireNonNull(adeName, "The ADE name must not be null.");
    }
}
