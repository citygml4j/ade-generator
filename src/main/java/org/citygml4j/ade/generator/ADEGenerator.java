/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator;

import com.palantir.javapoet.JavaFile;
import org.citygml4j.ade.generator.binding.Binder;
import org.citygml4j.ade.generator.binding.Binding;
import org.citygml4j.ade.generator.codegen.SourceFormatter;
import org.citygml4j.ade.generator.codegen.model.ModelGenerator;
import org.citygml4j.ade.generator.codegen.xml.XMLGenerator;
import org.citygml4j.ade.generator.config.GeneratorConfig;
import org.citygml4j.ade.generator.config.Mapping;
import org.citygml4j.ade.generator.model.ADEModel;
import org.citygml4j.ade.generator.report.Report;
import org.citygml4j.ade.generator.resolve.XMLObjectsSupertypeResolver;
import org.citygml4j.ade.generator.xsd.XSDFrontEnd;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Generates a citygml4j ADE module from the XML schema of a CityGML 2.0 or 3.0 ADE.
 *
 * <p>The generated module consists of the model classes, the XML adapters, the {@code ADEModule} and
 * {@code CityGMLADE} classes, an {@code ADEWalker} and a copy of the ADE schema files. The Java sources are written
 * below {@value #JAVA_FOLDER} and the schema files below {@value #RESOURCES_FOLDER} in the output directory of the
 * {@link GeneratorConfig}. Existing files with the same names are overwritten.
 *
 * <pre>{@code
 * GeneratorConfig config = new GeneratorConfig(schema, outputDir, "org.example.noise", "Noise", null);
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
     * @param report the notes, warnings and errors found while reading the schema and the mapping file and while
     *               generating the code
     * @param files  the written files, Java sources and schema files; empty if the report has errors
     */
    public record Result(Report report, List<Path> files) {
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
     * Reads the schema and the mapping file, generates the module and writes its files.
     *
     * <p>Problems in the schema or the mapping file do not throw an exception but are reported in
     * {@link Result#report()}. If the report contains an error, no file is written.
     *
     * @return the report and the written files
     * @throws Exception if the schema or the mapping file cannot be read, or a file cannot be written
     */
    public Result run() throws Exception {
        Report report = new Report();
        ClassLoader classLoader = ADEGenerator.class.getClassLoader();
        Mapping mapping = config.mappingFile() != null ? Mapping.read(config.mappingFile()) : Mapping.empty();

        ADEModel model = new XSDFrontEnd(XMLObjectsSupertypeResolver.newInstance(), report)
                .read(config.schema(), config.adeName());
        Binding binding = new Binder(config.basePackage(), mapping, classLoader, report).bind(model);
        if (report.hasErrors()) {
            return new Result(report, List.of());
        }

        XMLGenerator xmlGenerator = new XMLGenerator(config.basePackage(), classLoader, report);
        List<JavaFile> javaFiles = new ArrayList<>(new ModelGenerator().generate(binding));
        javaFiles.addAll(xmlGenerator.generate(binding));
        if (report.hasErrors()) {
            return new Result(report, List.of());
        }

        List<Path> files = new ArrayList<>();
        Path javaDir = config.outputDir().resolve(JAVA_FOLDER);
        for (JavaFile javaFile : javaFiles) {
            files.add(SourceFormatter.write(javaFile, javaDir));
        }

        Path resourcesDir = config.outputDir().resolve(RESOURCES_FOLDER);
        for (Map.Entry<String, Path> entry : xmlGenerator.schemaFiles(binding).entrySet()) {
            Path target = resourcesDir.resolve(entry.getKey().substring(1));
            Files.createDirectories(target.getParent());
            files.add(Files.copy(entry.getValue(), target, StandardCopyOption.REPLACE_EXISTING));
        }

        return new Result(report, files);
    }
}
