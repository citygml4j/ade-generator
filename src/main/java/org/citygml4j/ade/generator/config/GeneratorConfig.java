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
 * <p>The configuration file is an optional JSON file with two objects. {@code ade} describes the generated module:
 * the name, the class name and the version of the ADE and the base package. The values of this configuration
 * override those of the file. {@code mapping} holds overrides that the schema cannot express, such as namespace
 * prefixes, Java field names, the LoD of geometry properties, the upper bound of CityGML 2.0 hook properties, the
 * names of choice groups and the boundaries of spaces. Its entries refer to schema components in the form the report
 * uses for its subjects, so that a reported problem can be copied into the file:
 *
 * <pre>{@code
 * {
 *   "ade": {
 *     "name": "Energy ADE",
 *     "className": "EnergyADE",
 *     "version": "2.0",
 *     "package": "org.example.energy"
 *   },
 *   "mapping": {
 *     "namespaces": {
 *       "http://example.org/ade/energy": { "prefix": "energy", "package": "org.example.energy.objects" }
 *     },
 *     "types": {
 *       "energy:FacilityType": { "boundaries": ["con:AbstractConstructionSurfaceType"] }
 *     },
 *     "properties": {
 *       "energy:FacilityType/description": { "name": "facilityDescription" },
 *       "energy:FacilityType/lod2Geometry": { "lod": 2 },
 *       "energy:FacilityType/textValue": { "group": "value" },
 *       "energy:constructionWeight": { "maxOccurs": 1 }
 *     }
 *   }
 * }
 * }</pre>
 *
 * <p>The classes of a namespace are generated below its {@code package}. It defaults to the base package if the ADE
 * has a single namespace, and to the base package followed by the namespace prefix otherwise. The main ADE class, the
 * walker and the schema files always belong to the base package.
 *
 * <p>The name and the base package must be given, here or in the configuration file. The class name defaults to the
 * name turned into a Java class name, and the version to the {@code version} attribute of the schema.
 *
 * @param schema      the XML schema file of the ADE
 * @param outputDir   the directory {@link org.citygml4j.ade.generator.ADEGenerator#run()} writes the generated
 *                    files to, or {@code null} if the files are only generated in memory with
 *                    {@link org.citygml4j.ade.generator.ADEGenerator#generate()}
 * @param basePackage the Java package of the generated module, for example {@code org.example.energy}, or
 *                    {@code null} to take it from the configuration file
 * @param adeName     the descriptive name of the ADE, which may contain spaces, or {@code null} to take it from the
 *                    configuration file
 * @param className   the simple name of the main ADE class, which also starts the names of the generated module
 *                    and walker classes, or {@code null} to take it from the configuration file or derive it from
 *                    the name
 * @param version     the version of the ADE, or {@code null} to take it from the configuration file or the schema
 * @param configFile  the configuration file, or {@code null} if there is none
 * @param jarFile     the JAR file {@link org.citygml4j.ade.generator.ADEGenerator#run()} writes the compiled module to
 *                    in addition to the sources, or {@code null} for no JAR file; compiling needs a JDK
 */
public record GeneratorConfig(Path schema, Path outputDir, String basePackage, String adeName, String className,
                              String version, Path configFile, Path jarFile) {

    /**
     * Creates a configuration and checks that the schema is given.
     */
    public GeneratorConfig {
        Objects.requireNonNull(schema, "The schema must not be null.");
    }

    /**
     * Creates a configuration without class name and version, which are then derived, and without JAR file.
     *
     * @param schema      the XML schema file of the ADE
     * @param outputDir   the output directory, or {@code null}
     * @param basePackage the base package, or {@code null}
     * @param adeName     the name of the ADE, or {@code null}
     * @param configFile  the configuration file, or {@code null}
     */
    public GeneratorConfig(Path schema, Path outputDir, String basePackage, String adeName, Path configFile) {
        this(schema, outputDir, basePackage, adeName, null, null, configFile, null);
    }
}
