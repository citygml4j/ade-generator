/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.cli;

import org.citygml4j.ade.generator.ADEGenerator;
import org.citygml4j.ade.generator.config.GeneratorConfig;
import org.citygml4j.ade.generator.report.Report;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import picocli.CommandLine;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;

import java.nio.file.Path;
import java.util.concurrent.Callable;

@Command(name = "generate",
        description = "Generate a citygml4j ADE module from a CityGML ADE XML Schema.")
public class GenerateCommand implements Callable<Integer> {
    @Option(names = "--schema", required = true, paramLabel = "<xsd>",
            description = "ADE XML Schema to generate from.")
    private Path schema;

    @Option(names = "--output", required = true, paramLabel = "<dir>",
            description = "Output directory: Java sources go to its " + ADEGenerator.JAVA_FOLDER +
                    " folder, schema files to its " + ADEGenerator.RESOURCES_FOLDER + " folder.")
    private Path output;

    @Option(names = "--config-file", paramLabel = "<file>",
            description = "JSON configuration file with the ADE settings and the mapping overrides.")
    private Path configFile;

    @Option(names = "--package", paramLabel = "<package>",
            description = "Base package of the generated classes. Overrides the configuration file.")
    private String basePackage;

    @Option(names = "--name", paramLabel = "<name>",
            description = "Name of the ADE, may contain spaces. Overrides the configuration file.")
    private String adeName;

    @Option(names = "--class-name", paramLabel = "<class>",
            description = "Simple name of the main ADE class. Overrides the configuration file. Default: derived " +
                    "from the name.")
    private String className;

    @Option(names = "--ade-version", paramLabel = "<version>",
            description = "Version of the ADE. Overrides the configuration file. Default: the version attribute " +
                    "of the schema.")
    private String version;

    @Option(names = "--jar", paramLabel = "<file>",
            description = "Also compile the module into this JAR file, replacing an existing one. Requires a JDK.")
    private Path jarFile;

    @Option(names = "--preview",
            description = "Run in preview mode. No files are written.")
    private boolean preview;

    private final Logger logger = LoggerFactory.getLogger(GenerateCommand.class);

    @Override
    public Integer call() throws ExecutionException {
        if (preview) {
            logger.info("Generation is running in preview mode. No files will be written.");
        }

        Path outputDir = output.toAbsolutePath().normalize();
        logger.info("Output folder for Java sources: {}", outputDir.resolve(ADEGenerator.JAVA_FOLDER));
        logger.info("Output folder for schema files: {}", outputDir.resolve(ADEGenerator.RESOURCES_FOLDER));
        if (jarFile != null) {
            logger.info("Output JAR file: {}", jarFile.toAbsolutePath().normalize());
        }

        ADEGenerator generator = new ADEGenerator(new GeneratorConfig(schema, output, basePackage, adeName,
                className, version, configFile, jarFile));
        Report report;
        ADEGenerator.Statistics statistics;
        int files;
        try {
            if (preview) {
                ADEGenerator.Output generated = generator.generate();
                report = generated.report();
                statistics = generated.statistics();
                files = generated.sources().size() + generated.schemaFiles().size();
            } else {
                ADEGenerator.Result result = generator.run();
                report = result.report();
                statistics = result.statistics();
                files = result.files().size();
            }
        } catch (Exception e) {
            throw new ExecutionException("Failed to generate the ADE module.", e);
        }

        if (report.hasErrors()) {
            logger.warn("No files were written due to {} error(s).", report.count(Report.Level.ERROR));
            return CommandLine.ExitCode.SOFTWARE;
        }

        logger.info(preview ? "Preview of the module to be generated:" : "Generation summary:");
        logger.info("Model classes: {}, XML adapters: {}, ADE modules: {}, schema files: {}",
                statistics.modelClasses(), statistics.adapters(), statistics.modules(), statistics.schemaFiles());
        logger.info("Files {}: {}, notes: {}, warnings: {}", preview ? "to be written" : "written", files,
                report.count(Report.Level.NOTE), report.count(Report.Level.WARNING));
        return CommandLine.ExitCode.OK;
    }
}
