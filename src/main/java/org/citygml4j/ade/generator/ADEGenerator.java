/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator;

import com.palantir.javapoet.JavaFile;
import org.citygml4j.ade.generator.binding.*;
import org.citygml4j.ade.generator.codegen.JarBuilder;
import org.citygml4j.ade.generator.codegen.SourceFormatter;
import org.citygml4j.ade.generator.codegen.model.ModelGenerator;
import org.citygml4j.ade.generator.codegen.xml.XMLGenerator;
import org.citygml4j.ade.generator.config.GeneratorConfig;
import org.citygml4j.ade.generator.config.ConfigFile;
import org.citygml4j.ade.generator.model.*;
import org.citygml4j.ade.generator.report.Report;
import org.citygml4j.ade.generator.resolve.XMLObjectsSupertypeResolver;
import org.citygml4j.ade.generator.xsd.XSDFrontEnd;
import org.citygml4j.xml.CityGMLContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.lang.model.SourceVersion;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.*;
import java.util.jar.Attributes;
import java.util.jar.Manifest;
import java.util.stream.Stream;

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
 * <p>The steps, the figures found and the entries of the report are also logged with SLF4J.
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

    private static final String OUTPUT = "output";
    private static final String JAR = "jar";

    private final Logger logger = LoggerFactory.getLogger(ADEGenerator.class);
    private final GeneratorConfig config;

    /**
     * The figures of a generator run. The figures of steps that were not reached because of errors are 0.
     *
     * @param namespaces   the number of ADE namespaces, including those without content
     * @param objectTypes  the number of object and data types in the schema
     * @param hooks        the number of hook types: the property containers that extend a CityGML type
     * @param enumerations the number of enumerations in the schema
     * @param properties   the number of properties of the object and hook types
     * @param modelClasses the number of generated model classes, including property classes and enums
     * @param adapters     the number of generated XML adapters
     * @param modules      the number of generated {@code ADEModule} classes
     * @param schemaFiles  the number of schema files of the module
     */
    public record Statistics(int namespaces, int objectTypes, int hooks, int enumerations, int properties,
                             int modelClasses, int adapters, int modules, int schemaFiles) {
    }

    /**
     * The result of a generator run.
     *
     * @param report     the notes, warnings and errors found while reading the schema and the configuration and
     *                   while generating the code
     * @param statistics the figures of the run
     * @param files      the written files: Java sources, schema files and the JAR file if there is one; empty if the
     *                   report has errors
     */
    public record Result(Report report, Statistics statistics, List<Path> files) {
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
     * @param statistics  the figures of the run
     * @param sources     the Java source code by relative path; empty if the report has errors
     * @param schemaFiles the schema files of the ADE by the relative resource path the generated module loads them
     *                    from; empty if the report has errors
     */
    public record Output(Report report, Statistics statistics, Map<String, String> sources,
                         Map<String, Path> schemaFiles) {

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
     * directory. If the configuration has a JAR file, the module is also compiled and packed into it, together with
     * the schema files and the index files that {@code ADERegistry.loadADEs()} finds the ADE by. This needs the
     * compiler of a JDK; a Java runtime without it is reported as an error.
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

        Module module = generateModule();
        Output output = module.output();
        if (output.report().hasErrors()) {
            return new Result(output.report(), output.statistics(), List.of());
        }

        byte[] jar = null;
        if (config.jarFile() != null) {
            logger.info("Compiling the generated classes...");
            try {
                jar = new JarBuilder().build(output.sources(), output.schemaFiles(), manifest(module.model()));
            } catch (JarBuilder.CompilationException e) {
                String message = "The generated classes do not compile. Generate without JAR file to get the " +
                        "sources. " + e.getMessage();
                output.report().error(JAR, message);
                logger.error("{}: {}", JAR, message);
                return new Result(output.report(), output.statistics(), List.of());
            }
        }

        logger.info("Writing files to {}...", path(config.outputDir()));

        List<Path> files = new ArrayList<>();
        Path javaDir = config.outputDir().resolve(JAVA_FOLDER);
        for (Map.Entry<String, String> entry : output.sources().entrySet()) {
            Path target = javaDir.resolve(entry.getKey());
            Files.createDirectories(target.getParent());
            logger.debug("Writing {}.", target);
            files.add(Files.writeString(target, entry.getValue(), StandardCharsets.UTF_8));
        }

        Path resourcesDir = config.outputDir().resolve(RESOURCES_FOLDER);
        for (Map.Entry<String, Path> entry : output.schemaFiles().entrySet()) {
            Path target = resourcesDir.resolve(entry.getKey());
            Files.createDirectories(target.getParent());
            logger.debug("Writing {}.", target);
            files.add(Files.copy(entry.getValue(), target, StandardCopyOption.REPLACE_EXISTING));
        }

        if (jar != null) {
            Path target = path(config.jarFile());
            Files.createDirectories(target.getParent());
            logger.info("Writing JAR file {}...", target);
            files.add(Files.write(target, jar));
        }

        return new Result(output.report(), output.statistics(), files);
    }

    private static Manifest manifest(ADEModel model) {
        Manifest manifest = new Manifest();
        Attributes attributes = manifest.getMainAttributes();
        attributes.put(Attributes.Name.MANIFEST_VERSION, "1.0");
        attributes.put(Attributes.Name.IMPLEMENTATION_TITLE, model.name().replaceAll("\\R", " "));
        if (model.version() != null) {
            attributes.put(Attributes.Name.IMPLEMENTATION_VERSION, model.version().replaceAll("\\R", " "));
        }

        String cityGML4jVersion = cityGML4jVersion();
        if (cityGML4jVersion != null) {
            attributes.putValue("Citygml4j-Version", cityGML4jVersion);
        }

        return manifest;
    }

    // null if citygml4j is not run from its JAR
    private static String cityGML4jVersion() {
        return CityGMLContext.class.getPackage().getImplementationVersion();
    }

    /**
     * Reads the schema and the configuration file and generates the module in memory, without writing any file.
     *
     * <p>Problems in the schema or the configuration do not throw an exception but are reported in
     * {@link Output#report()}. If the report contains an error, the output has no files. If the configuration has an
     * output directory, a warning tells which of its files {@link #run()} would overwrite with different content.
     *
     * @return the report, the Java sources and the schema files
     * @throws Exception if the schema or the configuration file cannot be read
     */
    public Output generate() throws Exception {
        return generateModule().output();
    }

    // the model is null if the report has errors
    private record Module(Output output, ADEModel model) {
    }

    private Module generateModule() throws Exception {
        Report report = new Report();
        ReportLogger reportLogger = new ReportLogger(report);
        try {
            return generate(report, reportLogger);
        } finally {
            reportLogger.logNewEntries();
        }
    }

    private Module generate(Report report, ReportLogger reportLogger) throws Exception {
        logger.info("Using citygml4j version {}.", Objects.requireNonNullElse(cityGML4jVersion(),
                "(development build)"));
        ClassLoader classLoader = ADEGenerator.class.getClassLoader();
        if (config.configFile() != null) {
            logger.info("Loading configuration from file {}...", path(config.configFile()));
        }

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

        if (config.jarFile() != null && !JarBuilder.isCompilerAvailable()) {
            report.error(JAR, "The JAR file needs a Java compiler, but this Java runtime has none. Run the generator " +
                    "with a JDK, or without JAR file.");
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
            return new Module(new Output(report, new Statistics(0, 0, 0, 0, 0, 0, 0, 0, 0), Map.of(), Map.of()),
                    null);
        }

        logger.info("Reading ADE schema {}...", path(config.schema()));
        ADEModel model = new XSDFrontEnd(XMLObjectsSupertypeResolver.newInstance(), report)
                .read(config.schema(), name);
        model = new ADEModel(name, className, version != null ? version : model.version(), model.cityGMLVersion(),
                model.namespaces(), model.schemaFiles());
        if (model.version() == null) {
            report.warning("ade.version", "The schema declares no version, and none is given. The generated " +
                    "getVersion() returns null; set the version with --ade-version or \"version\" in the \"ade\" " +
                    "object of the configuration file.");
        }

        Statistics statistics = statistics(model.namespaces());
        logger.info("Found CityGML {} ADE with {} namespace(s).", model.cityGMLVersion(), statistics.namespaces());
        model.namespaces().forEach(this::log);
        reportLogger.logNewEntries();

        logger.info("Mapping schema types to Java classes...");
        Binding binding = new Binder(basePackage, configFile.mapping(), classLoader, report).bind(model);
        binding.namespaces().forEach(namespace -> namespace.types().forEach(this::log));
        reportLogger.logNewEntries();
        if (report.hasErrors()) {
            return new Module(new Output(report, statistics, Map.of(), Map.of()), null);
        }

        logger.info("Generating model classes and XML adapters...");

        XMLGenerator xmlGenerator = new XMLGenerator(basePackage, classLoader, report);
        List<JavaFile> modelFiles = new ModelGenerator().generate(binding);
        List<JavaFile> xmlFiles = xmlGenerator.generate(binding);
        if (report.hasErrors()) {
            return new Module(new Output(report, statistics, Map.of(), Map.of()), null);
        }

        List<JavaFile> javaFiles = new ArrayList<>(modelFiles);
        javaFiles.addAll(xmlFiles);

        Map<String, String> sources = new LinkedHashMap<>();
        for (JavaFile javaFile : javaFiles) {
            sources.put(SourceFormatter.path(javaFile), SourceFormatter.format(javaFile));
        }

        // the resource paths of the module start with /
        Map<String, Path> schemaFiles = new LinkedHashMap<>();
        xmlGenerator.schemaFiles(binding).forEach((resource, file) -> schemaFiles.put(resource.substring(1), file));

        // the XML files are the adapters, the modules, the main ADE class and the walker
        int modules = (int) model.namespaces().stream().filter(namespace -> !namespace.types().isEmpty()).count();
        statistics = new Statistics(statistics.namespaces(), statistics.objectTypes(), statistics.hooks(),
                statistics.enumerations(), statistics.properties(), modelFiles.size(), xmlFiles.size() - modules - 2,
                modules, schemaFiles.size());

        if (config.outputDir() != null) {
            checkOutputDir(sources, schemaFiles, report);
        }

        return new Module(new Output(report, statistics, sources, schemaFiles), model);
    }

    private void checkOutputDir(Map<String, String> sources, Map<String, Path> schemaFiles, Report report)
            throws IOException {
        int overwritten = 0;
        Set<Path> targets = new HashSet<>();
        Path javaDir = config.outputDir().resolve(JAVA_FOLDER);
        for (Map.Entry<String, String> entry : sources.entrySet()) {
            Path target = javaDir.resolve(entry.getKey());
            targets.add(target);
            // version control may have changed the line endings
            if (Files.exists(target) && !new String(Files.readAllBytes(target), StandardCharsets.UTF_8)
                    .replace("\r\n", "\n").equals(entry.getValue())) {
                logger.debug("The existing file {} differs from the generated one.", target);
                overwritten++;
            }
        }

        for (Map.Entry<String, Path> entry : schemaFiles.entrySet()) {
            Path target = config.outputDir().resolve(RESOURCES_FOLDER).resolve(entry.getKey());
            if (Files.exists(target) && Files.mismatch(target, entry.getValue()) != -1) {
                logger.debug("The existing file {} differs from the generated one.", target);
                overwritten++;
            }
        }

        if (overwritten > 0) {
            report.warning(OUTPUT, overwritten + " existing file(s) in the output directory differ from the " +
                    "generated ones. Writing the module overwrites them.");
        }

        // for example classes of an earlier run whose types were renamed or removed
        int others = 0;
        for (Path folder : new TreeSet<>(targets.stream().map(Path::getParent).toList())) {
            if (Files.isDirectory(folder)) {
                try (Stream<Path> files = Files.list(folder)) {
                    for (Path file : files.filter(file -> file.toString().endsWith(".java")).sorted().toList()) {
                        if (!targets.contains(file)) {
                            logger.debug("The existing file {} is not part of the generated module.", file);
                            others++;
                        }
                    }
                }
            }
        }

        if (others > 0) {
            report.warning(OUTPUT, others + " existing Java file(s) in the generated packages are not part of the " +
                    "generated module. They are kept; check whether they are left over from an earlier run.");
        }
    }

    private static Statistics statistics(List<ADENamespace> namespaces) {
        int objectTypes = 0;
        int hooks = 0;
        int enumerations = 0;
        int properties = 0;
        for (ADENamespace namespace : namespaces) {
            for (TypeDef type : namespace.types()) {
                switch (type) {
                    case ObjectType objectType -> {
                        objectTypes++;
                        properties += objectType.properties().size();
                    }
                    case HookType hookType -> {
                        hooks++;
                        properties += hookType.properties().size();
                    }
                    case EnumType ignored -> enumerations++;
                }
            }
        }

        return new Statistics(namespaces.size(), objectTypes, hooks, enumerations, properties, 0, 0, 0, 0);
    }

    private void log(ADENamespace namespace) {
        Statistics statistics = statistics(List.of(namespace));
        logger.info("{}: {} object type(s), {} hook(s), {} enumeration(s), {} properties.", namespace.uri(),
                statistics.objectTypes(), statistics.hooks(), statistics.enumerations(), statistics.properties());
        logger.debug("{}: read from {}.", namespace.uri(), namespace.source());
    }

    private void log(BoundType type) {
        if (type instanceof BoundClass boundClass) {
            logger.debug("{}: class {} extends {}.", type.def().name(), type.className().canonicalName(),
                    boundClass.superclass().canonicalName());
        } else {
            logger.debug("{}: enum {}.", type.def().name(), type.className().canonicalName());
        }
    }

    private static Path path(Path path) {
        return path.toAbsolutePath().normalize();
    }

    // logs the report entries after the step that added them
    private class ReportLogger {
        private final Report report;
        private int logged;

        ReportLogger(Report report) {
            this.report = report;
        }

        void logNewEntries() {
            List<Report.Entry> entries = report.getEntries();
            for (; logged < entries.size(); logged++) {
                Report.Entry entry = entries.get(logged);
                switch (entry.level()) {
                    case NOTE -> logger.info("{}: {}", entry.subject(), entry.message());
                    case WARNING -> logger.warn("{}: {}", entry.subject(), entry.message());
                    case ERROR -> logger.error("{}: {}", entry.subject(), entry.message());
                }
            }
        }
    }

    private static String first(String value, String fallback) {
        return value != null ? value : fallback;
    }
}
