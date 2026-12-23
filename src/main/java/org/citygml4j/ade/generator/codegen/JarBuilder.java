/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.codegen;

import org.atteo.classindex.ClassIndex;
import org.citygml4j.core.ade.ADE;
import org.citygml4j.xml.CityGMLContext;
import org.xmlobjects.XMLObjects;
import org.xmlobjects.copy.Copyable;
import org.xmlobjects.gml.model.GMLObject;
import org.xmlobjects.xal.model.Address;

import javax.tools.*;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.CodeSource;
import java.time.LocalDateTime;
import java.util.*;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;
import java.util.stream.Collectors;
import java.util.stream.Stream;

// compiles the generated sources with the compiler of the JDK and packs them with the schema files into a JAR
public class JarBuilder {
    private static final String CLASS_INDEX_PROCESSOR = "org.atteo.classindex.processor.ClassIndexProcessor";
    // a constant time, so that the same input gives the same JAR
    private static final LocalDateTime ENTRY_TIME = LocalDateTime.of(1980, 2, 1, 0, 0);
    // one class of each library the generated code is compiled against
    private static final List<Class<?>> LIBRARIES = List.of(CityGMLContext.class, ADE.class, XMLObjects.class,
            GMLObject.class, Address.class, Copyable.class, ClassIndex.class);

    public static class CompilationException extends Exception {

        CompilationException(String message) {
            super(message);
        }
    }

    // a Java runtime without the jdk.compiler module has no compiler
    public static boolean isCompilerAvailable() {
        return ToolProvider.getSystemJavaCompiler() != null;
    }

    public byte[] build(Map<String, String> sources, Map<String, Path> schemaFiles, Manifest manifest)
            throws IOException, CompilationException {
        Path classes = Files.createTempDirectory("citygml4j-ade-generator");
        try {
            compile(sources, classes);

            SortedMap<String, Path> entries = new TreeMap<>(schemaFiles);
            try (Stream<Path> files = Files.walk(classes)) {
                files.filter(Files::isRegularFile).forEach(file ->
                        entries.put(classes.relativize(file).toString().replace('\\', '/'), file));
            }

            ByteArrayOutputStream jar = new ByteArrayOutputStream();
            try (JarOutputStream output = new JarOutputStream(jar)) {
                // the manifest must be the first entry
                output.putNextEntry(entry("META-INF/MANIFEST.MF"));
                manifest.write(output);
                output.closeEntry();
                for (Map.Entry<String, Path> entry : entries.entrySet()) {
                    output.putNextEntry(entry(entry.getKey()));
                    Files.copy(entry.getValue(), output);
                    output.closeEntry();
                }
            }

            return jar.toByteArray();
        } finally {
            delete(classes);
        }
    }

    private void compile(Map<String, String> sources, Path classes) throws IOException, CompilationException {
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        List<JavaFileObject> files = new ArrayList<>();
        sources.forEach((path, source) -> files.add(new Source(path, source)));

        DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
        try (StandardJavaFileManager fileManager = compiler.getStandardFileManager(diagnostics, Locale.ENGLISH,
                StandardCharsets.UTF_8)) {
            fileManager.setLocationFromPaths(StandardLocation.CLASS_OUTPUT, List.of(classes));
            fileManager.setLocationFromPaths(StandardLocation.CLASS_PATH, libraries());

            // the processor writes the index files in META-INF/services that citygml4j finds the ADE and its
            // adapters by
            boolean success = compiler.getTask(null, fileManager, diagnostics, List.of("--release", release(),
                    "-processor", CLASS_INDEX_PROCESSOR), null, files).call();
            if (!success) {
                throw new CompilationException(diagnostics.getDiagnostics().stream()
                        .filter(diagnostic -> diagnostic.getKind() == Diagnostic.Kind.ERROR)
                        .limit(5)
                        .map(this::format)
                        .collect(Collectors.joining(" ")));
            }
        }
    }

    private String format(Diagnostic<? extends JavaFileObject> diagnostic) {
        String message = diagnostic.getMessage(Locale.ENGLISH).replaceAll("\\s+", " ");
        return diagnostic.getSource() != null ?
                diagnostic.getSource().getName() + ":" + diagnostic.getLineNumber() + ": " + message + "." :
                message + ".";
    }

    private List<Path> libraries() throws IOException {
        Set<Path> libraries = new LinkedHashSet<>();
        for (Class<?> type : LIBRARIES) {
            CodeSource source = type.getProtectionDomain().getCodeSource();
            try {
                libraries.add(Path.of(source.getLocation().toURI()));
            } catch (URISyntaxException | RuntimeException e) {
                throw new IOException("Failed to locate the library of " + type.getName() + ".", e);
            }
        }

        return List.copyOf(libraries);
    }

    // the Java version citygml4j is compiled for, from the class file version
    private String release() throws IOException {
        try (DataInputStream input = new DataInputStream(CityGMLContext.class.getResourceAsStream(
                "CityGMLContext.class"))) {
            input.skipNBytes(6);
            return String.valueOf(input.readUnsignedShort() - 44);
        }
    }

    private JarEntry entry(String name) {
        JarEntry entry = new JarEntry(name);
        entry.setTimeLocal(ENTRY_TIME);
        return entry;
    }

    private void delete(Path dir) throws IOException {
        List<Path> paths;
        try (Stream<Path> files = Files.walk(dir)) {
            paths = files.sorted(Comparator.reverseOrder()).toList();
        }

        for (Path path : paths) {
            Files.delete(path);
        }
    }

    private static class Source extends SimpleJavaFileObject {
        private final String path;
        private final String source;

        Source(String path, String source) {
            super(URI.create("string:///" + path), Kind.SOURCE);
            this.path = path;
            this.source = source;
        }

        @Override
        public String getName() {
            return path;
        }

        @Override
        public CharSequence getCharContent(boolean ignoreEncodingErrors) {
            return source;
        }
    }
}
