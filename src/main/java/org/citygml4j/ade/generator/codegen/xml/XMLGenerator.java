/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.codegen.xml;

import com.palantir.javapoet.JavaFile;
import com.palantir.javapoet.TypeSpec;
import org.citygml4j.ade.generator.binding.Binding;
import org.citygml4j.ade.generator.model.ADENamespace;
import org.citygml4j.ade.generator.report.Report;
import org.citygml4j.ade.generator.resolve.AdapterLookup;
import org.citygml4j.ade.generator.resolve.AdapterResolver;
import org.citygml4j.xml.CityGMLContext;
import org.citygml4j.xml.CityGMLContextException;

import java.nio.file.Path;
import java.util.*;

public class XMLGenerator {
    private static final String INDENT = "    ";
    private static final String SCHEMA_FOLDER = "schema";

    private final String basePackage;
    private final AdapterResolver resolver;
    private final ClassLoader classLoader;
    private final Report report;

    public XMLGenerator(String basePackage, ClassLoader classLoader, Report report) {
        this.basePackage = Objects.requireNonNull(basePackage, "The base package must not be null.");
        this.classLoader = Objects.requireNonNull(classLoader, "The class loader must not be null.");
        this.report = Objects.requireNonNull(report, "The report must not be null.");
        try {
            resolver = new AdapterResolver(new AdapterLookup(CityGMLContext.newInstance(classLoader).getXMLObjects(),
                    classLoader), classLoader);
        } catch (CityGMLContextException e) {
            throw new IllegalStateException("Failed to create the citygml4j context.", e);
        }
    }

    public List<JavaFile> generate(Binding binding) {
        XMLNames names = new XMLNames(binding, basePackage);
        List<JavaFile> files = new ArrayList<>(new AdapterGenerator(names, resolver, classLoader, report)
                .generate(binding));

        Map<String, String> resources = schemaResources(binding);
        ModuleGenerator moduleGenerator = new ModuleGenerator(names);
        List<XMLNames.Module> modules = new ArrayList<>();
        for (XMLNames.Module module : names.modules()) {
            ADENamespace namespace = module.namespace().namespace();
            if (namespace.types().isEmpty()) {
                continue;
            } else if (namespace.prefix() == null) {
                report.error(namespace.uri(), "A namespace prefix is needed for the ADE module. Set one " +
                        "with \"namespaces\" in the configuration file.");
            }

            modules.add(module);
            files.add(javaFile(module.className().packageName(), moduleGenerator.module(module,
                    binding.model().cityGMLVersion(), resources.get(namespace.uri()))));
        }

        files.add(javaFile(basePackage, moduleGenerator.adeClass(binding, modules)));
        files.add(javaFile(names.walkerClass().packageName(), new WalkerGenerator(names, classLoader)
                .generate(binding)));

        return files;
    }

    // schema resource path of each namespace; the schema files keep their relative layout
    public Map<String, String> schemaResources(Binding binding) {
        Map<String, Path> sources = new LinkedHashMap<>();
        for (ADENamespace namespace : binding.model().namespaces()) {
            if (namespace.source() != null && "file".equals(namespace.source().getScheme())) {
                sources.put(namespace.uri(), Path.of(namespace.source()).toAbsolutePath().normalize());
            }
        }

        Path root = null;
        for (Path source : sources.values()) {
            Path parent = source.getParent();
            if (root == null) {
                root = parent;
            } else {
                while (!parent.startsWith(root)) {
                    root = root.getParent();
                }
            }
        }

        Map<String, String> resources = new LinkedHashMap<>();
        String folder = "/" + basePackage.replace('.', '/') + "/" + SCHEMA_FOLDER + "/";
        for (Map.Entry<String, Path> entry : sources.entrySet()) {
            resources.put(entry.getKey(), folder + root.relativize(entry.getValue()).toString().replace('\\', '/'));
        }

        return resources;
    }

    // schema files to copy, keyed by resource path
    public Map<String, Path> schemaFiles(Binding binding) {
        Map<String, Path> files = new LinkedHashMap<>();
        Map<String, String> resources = schemaResources(binding);
        for (ADENamespace namespace : binding.model().namespaces()) {
            String resource = resources.get(namespace.uri());
            if (resource != null) {
                files.put(resource, Path.of(namespace.source()));
            }
        }

        return files;
    }

    static JavaFile javaFile(String packageName, TypeSpec spec) {
        return JavaFile.builder(packageName, spec)
                .skipJavaLangImports(true)
                .indent(INDENT)
                .build();
    }
}
