/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.codegen.xml;

import com.palantir.javapoet.JavaFile;
import com.palantir.javapoet.TypeSpec;
import org.citygml4j.ade.generator.binding.Binding;
import org.citygml4j.ade.generator.model.ADEModel;
import org.citygml4j.ade.generator.model.ADENamespace;
import org.citygml4j.ade.generator.report.Report;
import org.citygml4j.ade.generator.resolve.AdapterLookup;
import org.citygml4j.ade.generator.resolve.AdapterResolver;
import org.citygml4j.xml.CityGMLContext;
import org.citygml4j.xml.CityGMLContextException;

import java.net.URI;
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

    // schema resource path of each namespace
    public Map<String, String> schemaResources(Binding binding) {
        Map<Path, String> paths = resourcePaths(binding.model());
        Map<String, String> resources = new LinkedHashMap<>();
        for (ADENamespace namespace : binding.model().namespaces()) {
            if (isFile(namespace.source())) {
                resources.put(namespace.uri(), paths.get(path(namespace.source())));
            }
        }

        return resources;
    }

    // schema files to copy, keyed by resource path
    public Map<String, Path> schemaFiles(Binding binding) {
        Map<String, Path> files = new LinkedHashMap<>();
        resourcePaths(binding.model()).forEach((file, resource) -> files.put(resource, file));
        return files;
    }

    // the schema files keep their relative layout, so that the references between them still work
    private Map<Path, String> resourcePaths(ADEModel model) {
        Set<Path> files = new LinkedHashSet<>();
        model.namespaces().stream().map(ADENamespace::source).filter(this::isFile).map(this::path).forEach(files::add);
        model.schemaFiles().stream().map(this::path).forEach(files::add);

        Path root = null;
        for (Path file : files) {
            root = root == null ? file.getParent() : root;
            while (!file.startsWith(root)) {
                root = root.getParent();
            }
        }

        Map<Path, String> resources = new LinkedHashMap<>();
        String folder = "/" + basePackage.replace('.', '/') + "/" + SCHEMA_FOLDER + "/";
        for (Path file : files) {
            resources.put(file, folder + root.relativize(file).toString().replace('\\', '/'));
        }

        return resources;
    }

    private boolean isFile(URI source) {
        return source != null && "file".equals(source.getScheme());
    }

    private Path path(URI source) {
        return Path.of(source).toAbsolutePath().normalize();
    }

    static JavaFile javaFile(String packageName, TypeSpec spec) {
        return JavaFile.builder(packageName, spec)
                .skipJavaLangImports(true)
                .indent(INDENT)
                .build();
    }
}
