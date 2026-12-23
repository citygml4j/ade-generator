/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator;

import com.palantir.javapoet.JavaFile;
import org.citygml4j.ade.generator.binding.Binder;
import org.citygml4j.ade.generator.binding.Binding;
import org.citygml4j.ade.generator.binding.JavaNames;
import org.citygml4j.ade.generator.codegen.SourceFormatter;
import org.citygml4j.ade.generator.codegen.model.ModelGenerator;
import org.citygml4j.ade.generator.codegen.xml.XMLGenerator;
import org.citygml4j.ade.generator.config.GeneratorConfig;
import org.citygml4j.ade.generator.config.ConfigFile;
import org.citygml4j.ade.generator.model.ADEModel;
import org.citygml4j.ade.generator.report.Report;
import org.citygml4j.ade.generator.resolve.XMLObjectsSupertypeResolver;
import org.citygml4j.ade.generator.xsd.XSDFrontEnd;

import javax.lang.model.SourceVersion;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.*;
import java.util.Objects;

/**
 * Generates a citygml4j ADE module from the XML schema of a CityGML 2.0 or 3.0 ADE.
 *
 * <p>The generated module consists of the model classes, the XML adapters, the {@code ADEModule} and
 * {@code CityGMLADE} classes, an {@code ADEWalker} and a copy of the ADE schema files. The Java sources are written
 * below {@value #JAVA_FOLDER} and the schema files below {@value #RESOURCES_FOLDER} in the output directory of the
 * {@link GeneratorConfig}. Existing files with the same names are overwritten. {@link #generate()} returns the same
 * files in memory instead, for example to compile them directly.
 *
 * <pre>{@code
 * GeneratorConfig config = new GeneratorConfig(schema, outputDir, "org.example.noise", "Noise ADE", configFile);
 * ADEGenerator.Result result = new ADEGenerator(config).run();
 * if (result.report().hasErrors()) {
 *     result.report().getEntries().forEach(System.out::println);
 * }
 * }</pre>
 *
 * <p>The generated code is a starting point: it is meant to be added to a project and maintained there like
 * hand-written code.
 */
public class ADEGenerator {
    /**
     * The folder of the output directory that receives the generated Java sources.
     */
    public static final String JAVA_FOLDER = "java";

    /**
     * The folder of the output directory that receives the copied schema files.
     */
    public static final String RESOURCES_FOLDER = "resources";

    private final GeneratorConfig config;

    /**
     * The result of a generator run.
     *
     * @param report the notes, warnings and errors found while reading the schema and the configuration and while
     *               generating the code
     * @param files  the written files, Java sources and schema files; empty if the report has errors
     */
    public record Result(Report report, List<Path> files) {
    }

    /**
     * The generated module in memory.
     *
     * <p>The keys of both maps are paths relative to the source or resource folder, with {@code /} as separator,
     * such as {@code org/example/noise/model/Facility.java} or {@code org/example/noise/schema/noise.xsd}. They keep
     * the order in which the files were generated.
     *
     * @param report      the notes, warnings and errors found while reading the schema and the configuration and
     *                    while generating the code
     * @param sources     the Java source code by relative path; empty if the report has errors
     * @param schemaFiles the schema files of the ADE by the relative resource path the generated module loads them
     *                    from; empty if the report has errors
     */
    public record Output(Report report, Map<String, String> sources, Map<String, Path> schemaFiles) {

        /**
         * Creates the output and copies the maps.
         */
        public Output {
            sources = Collections.unmodifiableMap(new LinkedHashMap<>(sources));
            schemaFiles = Collections.unmodifiableMap(new LinkedHashMap<>(schemaFiles));
        }
    }

    /**
     * Creates a generator for the given configuration.
     *
     * @param config the generator configuration
     */
    public ADEGenerator(GeneratorConfig config) {
        this.config = Objects.requireNonNull(config, "The generator configuration must not be null.");
    }

    /**
     * Returns the generator configuration.
     *
     * @return the generator configuration
     */
    public GeneratorConfig getConfig() {
        return config;
    }

    /**
     * Reads the schema and the configuration file, generates the module and writes its files to the output
     * directory.
     *
     * <p>Problems in the schema or the configuration do not throw an exception but are reported in
     * {@link Result#report()}. If the report contains an error, no file is written.
     *
     * @return the report and the written files
     * @throws IllegalStateException if the configuration has no output directory
     * @throws Exception             if the schema or the configuration file cannot be read, or a file cannot be
     *                               written
     */
    public Result run() throws Exception {
        if (config.outputDir() == null) {
            throw new IllegalStateException("The configuration has no output directory.");
        }

        Output output = generate();
        if (output.report().hasErrors()) {
            return new Result(output.report(), List.of());
        }

        List<Path> files = new ArrayList<>();
        Path javaDir = config.outputDir().resolve(JAVA_FOLDER);
        for (Map.Entry<String, String> entry : output.sources().entrySet()) {
            Path target = javaDir.resolve(entry.getKey());
            Files.createDirectories(target.getParent());
            files.add(Files.writeString(target, entry.getValue(), StandardCharsets.UTF_8));
        }

        Path resourcesDir = config.outputDir().resolve(RESOURCES_FOLDER);
        for (Map.Entry<String, Path> entry : output.schemaFiles().entrySet()) {
            Path target = resourcesDir.resolve(entry.getKey());
            Files.createDirectories(target.getParent());
            files.add(Files.copy(entry.getValue(), target, StandardCopyOption.REPLACE_EXISTING));
        }

        return new Result(output.report(), files);
    }

    /**
     * Reads the schema and the configuration file and generates the module in memory, without writing any file.
     *
     * <p>Problems in the schema or the configuration do not throw an exception but are reported in
     * {@link Output#report()}. If the report contains an error, the output has no files.
     *
     * @return the report, the Java sources and the schema files
     * @throws Exception if the schema or the configuration file cannot be read
     */
    public Output generate() throws Exception {
        Report report = new Report();
        ClassLoader classLoader = ADEGenerator.class.getClassLoader();
        ConfigFile configFile = config.configFile() != null ? ConfigFile.read(config.configFile()) : ConfigFile.empty();

        String name = first(config.adeName(), configFile.ade().name());
        String basePackage = first(config.basePackage(), configFile.ade().packageName());
        String className = first(config.className(), configFile.ade().className());
        String version = first(config.version(), configFile.ade().version());
        if (name == null || name.isBlank()) {
            report.error("ade.name", "No ADE name is given. Set it with --name or \"name\" in the \"ade\" object " +
                    "of the configuration file.");
        } else if (className == null) {
            className = JavaNames.className(name);
        }

        if (basePackage == null) {
            report.error("ade.package", "No base package is given. Set it with --package or \"package\" in the " +
                    "\"ade\" object of the configuration file.");
        } else if (!SourceVersion.isName(basePackage)) {
            report.error("ade.package", "The base package " + basePackage + " is not a valid Java package name.");
        }

        if (className != null && (!SourceVersion.isIdentifier(className) || SourceVersion.isKeyword(className))) {
            report.error("ade.className", "The class name " + className + " is not a valid Java class name.");
        }

        if (report.hasErrors()) {
            return new Output(report, Map.of(), Map.of());
        }

        ADEModel model = new XSDFrontEnd(XMLObjectsSupertypeResolver.newInstance(), report)
                .read(config.schema(), name);
        model = new ADEModel(name, className, version != null ? version : model.version(), model.cityGMLVersion(),
                model.namespaces());
        if (model.version() == null) {
            report.warning("ade.version", "The schema declares no version, and none is given. The generated " +
                    "getVersion() returns null; set the version with --ade-version or \"version\" in the \"ade\" " +
                    "object of the configuration file.");
        }

        Binding binding = new Binder(basePackage, configFile.mapping(), classLoader, report).bind(model);
        if (report.hasErrors()) {
            return new Output(report, Map.of(), Map.of());
        }

        XMLGenerator xmlGenerator = new XMLGenerator(basePackage, classLoader, report);
        List<JavaFile> javaFiles = new ArrayList<>(new ModelGenerator().generate(binding));
        javaFiles.addAll(xmlGenerator.generate(binding));
        if (report.hasErrors()) {
            return new Output(report, Map.of(), Map.of());
        }

        Map<String, String> sources = new LinkedHashMap<>();
        for (JavaFile javaFile : javaFiles) {
            sources.put(SourceFormatter.path(javaFile), SourceFormatter.format(javaFile));
        }

        // the resource paths of the module start with /
        Map<String, Path> schemaFiles = new LinkedHashMap<>();
        xmlGenerator.schemaFiles(binding).forEach((resource, file) -> schemaFiles.put(resource.substring(1), file));
        return new Output(report, sources, schemaFiles);
    }

    private static String first(String value, String fallback) {
        return value != null ? value : fallback;
    }
}
