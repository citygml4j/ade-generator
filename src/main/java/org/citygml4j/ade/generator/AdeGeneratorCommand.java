/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator;

import org.citygml4j.ade.generator.config.GeneratorConfig;
import org.citygml4j.ade.generator.report.Report;
import picocli.CommandLine;
import picocli.CommandLine.Command;
import picocli.CommandLine.Model.CommandSpec;
import picocli.CommandLine.Option;
import picocli.CommandLine.Spec;

import java.io.PrintWriter;
import java.nio.file.Path;
import java.util.concurrent.Callable;

@Command(name = AdeGeneratorCommand.COMMAND,
        description = "Generates a citygml4j ADE module from a CityGML ADE XML Schema.",
        mixinStandardHelpOptions = true,
        versionProvider = AdeGeneratorCommand.class,
        showAtFileInUsageHelp = true,
        sortOptions = false)
public class AdeGeneratorCommand implements Callable<Integer>, CommandLine.IVersionProvider {
    static final String COMMAND = "citygml4j-ade-generator";

    @Option(names = "--schema", required = true, paramLabel = "<xsd>",
            description = "ADE XML Schema to generate from.")
    private Path schema;

    @Option(names = "--output", required = true, paramLabel = "<dir>",
            description = "Output directory: Java sources go to its " + AdeGenerator.JAVA_FOLDER +
                    " folder, schema files to its " + AdeGenerator.RESOURCES_FOLDER + " folder.")
    private Path output;

    @Option(names = "--package", required = true, paramLabel = "<package>",
            description = "Base package of the generated classes.")
    private String basePackage;

    @Option(names = "--name", required = true, paramLabel = "<name>",
            description = "Name of the ADE.")
    private String adeName;

    @Option(names = "--mapping", paramLabel = "<json>",
            description = "JSON mapping file with overrides.")
    private Path mapping;

    static {
        System.setProperty("picocli.disable.closures", "true");
    }

    public static void main(String[] args) {
        System.exit(execute(args));
    }

    static int execute(String[] args) {
        return new CommandLine(new AdeGeneratorCommand())
                .setCaseInsensitiveEnumValuesAllowed(true)
                .setAbbreviatedOptionsAllowed(true)
                .setExecutionExceptionHandler((e, commandLine, parseResult) -> {
                    commandLine.getErr().println(commandLine.getColorScheme().errorText("Error: " + e.getMessage()));
                    for (Throwable cause = e.getCause(); cause != null; cause = cause.getCause()) {
                        commandLine.getErr().println("Caused by: " + cause.getMessage());
                    }

                    return CommandLine.ExitCode.SOFTWARE;
                })
                .execute(args);
    }

    @Spec
    private CommandSpec spec;

    @Override
    public Integer call() throws Exception {
        AdeGenerator.Result result = new AdeGenerator(new GeneratorConfig(schema, output, basePackage, adeName,
                mapping)).run();

        PrintWriter err = spec.commandLine().getErr();
        for (Report.Entry entry : result.report().getEntries()) {
            err.println(entry.level() + " " + entry.subject() + ": " + entry.message());
        }

        if (result.report().hasErrors()) {
            err.println("Nothing was generated because of the errors above.");
            return CommandLine.ExitCode.SOFTWARE;
        }

        spec.commandLine().getOut().println("Wrote " + result.files().size() + " files to " + output + ".");
        return CommandLine.ExitCode.OK;
    }

    @Override
    public String[] getVersion() {
        String version = AdeGeneratorCommand.class.getPackage().getImplementationVersion();
        return new String[]{COMMAND + " " + (version != null ? version : "(development build)")};
    }
}
