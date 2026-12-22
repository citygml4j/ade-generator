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
import org.citygml4j.ade.generator.codegen.xml.XmlGenerator;
import org.citygml4j.ade.generator.config.GeneratorConfig;
import org.citygml4j.ade.generator.config.Mapping;
import org.citygml4j.ade.generator.model.AdeModel;
import org.citygml4j.ade.generator.report.Report;
import org.citygml4j.ade.generator.resolve.XmlObjectsSupertypeResolver;
import org.citygml4j.ade.generator.xsd.XsdFrontEnd;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class AdeGenerator {
    public static final String JAVA_FOLDER = "java";
    public static final String RESOURCES_FOLDER = "resources";

    private final GeneratorConfig config;

    public record Result(Report report, List<Path> files) {
    }

    public AdeGenerator(GeneratorConfig config) {
        this.config = config;
    }

    public GeneratorConfig getConfig() {
        return config;
    }

    // writes nothing if the schema or the mapping file has errors
    public Result run() throws Exception {
        Report report = new Report();
        ClassLoader classLoader = AdeGenerator.class.getClassLoader();
        Mapping mapping = config.mappingFile() != null ? Mapping.read(config.mappingFile()) : Mapping.empty();

        AdeModel model = new XsdFrontEnd(XmlObjectsSupertypeResolver.newInstance(), report)
                .read(config.schema(), config.adeName());
        Binding binding = new Binder(config.basePackage(), mapping, classLoader, report).bind(model);
        if (report.hasErrors()) {
            return new Result(report, List.of());
        }

        XmlGenerator xmlGenerator = new XmlGenerator(config.basePackage(), classLoader, report);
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
