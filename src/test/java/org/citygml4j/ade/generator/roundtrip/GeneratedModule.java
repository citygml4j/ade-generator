/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.roundtrip;

import com.palantir.javapoet.JavaFile;
import org.citygml4j.ade.generator.binding.Binder;
import org.citygml4j.ade.generator.binding.Binding;
import org.citygml4j.ade.generator.codegen.JarBuilder;
import org.citygml4j.ade.generator.codegen.SourceFormatter;
import org.citygml4j.ade.generator.codegen.model.ModelGenerator;
import org.citygml4j.ade.generator.codegen.xml.XMLGenerator;
import org.citygml4j.ade.generator.config.ConfigFile;
import org.citygml4j.ade.generator.config.Mapping;
import org.citygml4j.ade.generator.model.ADEModel;
import org.citygml4j.ade.generator.report.Report;
import org.citygml4j.ade.generator.resolve.XMLObjectsSupertypeResolver;
import org.citygml4j.ade.generator.xsd.XSDFrontEnd;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BinaryOperator;
import java.util.jar.Attributes;
import java.util.jar.Manifest;

import static org.junit.jupiter.api.Assertions.assertFalse;

// generates an ADE module from a schema and compiles it into a JAR, together with its schema files; a JAR, since
// opening every class file on its own is slow on Windows
record GeneratedModule(Binding binding, Path jar) {

    static GeneratedModule generate(Path schema, String adeName, String basePackage, Path tmp) throws Exception {
        return generate(schema, adeName, basePackage, tmp, (name, source) -> source);
    }

    // the edit gets the simple class name and the source, and returns the source to compile
    static GeneratedModule generate(Path schema, String adeName, String basePackage, Path tmp,
                                    BinaryOperator<String> edit) throws Exception {
        return generate(schema, Mapping.empty(), adeName, basePackage, tmp, edit);
    }

    static GeneratedModule generate(Path schema, Path mapping, String adeName, String basePackage, Path tmp)
            throws Exception {
        return generate(schema, mapping != null ? ConfigFile.read(mapping).mapping() : Mapping.empty(), adeName, basePackage, tmp,
                (name, source) -> source);
    }

    private static GeneratedModule generate(Path schema, Mapping mapping, String adeName, String basePackage,
                                            Path tmp, BinaryOperator<String> edit) throws Exception {
        Binding binding = bind(schema, mapping, adeName, basePackage);
        Report report = new Report();
        XMLGenerator xmlGenerator = new XMLGenerator(basePackage, GeneratedModule.class.getClassLoader(), report);
        List<JavaFile> files = new ArrayList<>(new ModelGenerator().generate(binding));
        files.addAll(xmlGenerator.generate(binding));
        assertFalse(report.hasErrors(), () -> report.getEntries().toString());

        Map<String, String> sources = new LinkedHashMap<>();
        for (JavaFile file : files) {
            sources.put(SourceFormatter.path(file), edit.apply(file.typeSpec().name(), SourceFormatter.format(file)));
        }

        Map<String, Path> schemaFiles = new LinkedHashMap<>();
        xmlGenerator.schemaFiles(binding).forEach((resource, path) -> schemaFiles.put(resource.substring(1), path));
        Files.createDirectories(tmp);
        Manifest manifest = new Manifest();
        manifest.getMainAttributes().put(Attributes.Name.MANIFEST_VERSION, "1.0");
        Path jar = Files.write(tmp.resolve("module.jar"), new JarBuilder().build(sources, schemaFiles, manifest));
        return new GeneratedModule(binding, jar);
    }

    static Binding bind(Path schema, String adeName, String basePackage) throws Exception {
        return bind(schema, Mapping.empty(), adeName, basePackage);
    }

    static Binding bind(Path schema, Mapping mapping, String adeName, String basePackage) throws Exception {
        Report report = new Report();
        ADEModel model = new XSDFrontEnd(XMLObjectsSupertypeResolver.newInstance(), report).read(schema, adeName);
        Binding binding = new Binder(basePackage, mapping, GeneratedModule.class.getClassLoader(), report)
                .bind(model);
        assertFalse(report.hasErrors(), () -> report.getEntries().toString());
        return binding;
    }
}
