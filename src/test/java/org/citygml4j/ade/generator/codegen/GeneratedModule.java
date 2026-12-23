/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.codegen;

import com.palantir.javapoet.JavaFile;
import org.citygml4j.ade.generator.binding.Binder;
import org.citygml4j.ade.generator.binding.Binding;
import org.citygml4j.ade.generator.codegen.model.ModelGenerator;
import org.citygml4j.ade.generator.codegen.xml.XMLGenerator;
import org.citygml4j.ade.generator.config.ConfigFile;
import org.citygml4j.ade.generator.config.Mapping;
import org.citygml4j.ade.generator.model.ADEModel;
import org.citygml4j.ade.generator.report.Report;
import org.citygml4j.ade.generator.resolve.XMLObjectsSupertypeResolver;
import org.citygml4j.ade.generator.xsd.XSDFrontEnd;

import javax.tools.JavaCompiler;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BinaryOperator;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

// generates an ADE module from a schema and compiles it, together with its schema files
record GeneratedModule(Binding binding, Path classes) {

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

        Path classes = tmp.resolve("classes");
        compile(files, tmp.resolve("src"), classes, edit);
        for (Map.Entry<String, Path> entry : xmlGenerator.schemaFiles(binding).entrySet()) {
            Path target = classes.resolve(entry.getKey().substring(1));
            Files.createDirectories(target.getParent());
            Files.copy(entry.getValue(), target);
        }

        return new GeneratedModule(binding, classes);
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

    private static void compile(List<JavaFile> files, Path sourceDir, Path classes, BinaryOperator<String> edit)
            throws Exception {
        List<Path> sources = new ArrayList<>();
        for (JavaFile file : files) {
            Path path = SourceFormatter.write(file, sourceDir);
            Files.writeString(path, edit.apply(file.typeSpec().name(), Files.readString(path)));
            sources.add(path);
        }

        Files.createDirectories(classes);
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        StringWriter output = new StringWriter();
        try (StandardJavaFileManager fileManager = compiler.getStandardFileManager(null, null,
                StandardCharsets.UTF_8)) {
            // annotation processing writes the classindex entries that xml-objects finds the adapters by
            boolean success = compiler.getTask(output, fileManager, null,
                    List.of("-processor", JarBuilder.CLASS_INDEX_PROCESSOR, "-classpath", System.getProperty("java.class.path"),
                            "-d", classes.toString()),
                    null, fileManager.getJavaFileObjectsFromPaths(sources)).call();
            assertTrue(success, output::toString);
        }
    }
}
