/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.cli;

import org.apache.logging.log4j.LogManager;
import org.citygml4j.ade.generator.cli.logging.LoggerManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.event.Level;
import picocli.CommandLine;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;
import picocli.CommandLine.ScopeType;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.Callable;
import java.util.stream.Collectors;

@Command(name = Launcher.APP_COMMAND,
        scope = ScopeType.INHERIT,
        description = "Command-line interface for the citygml4j ADE generator.",
        synopsisSubcommandLabel = "COMMAND",
        abbreviateSynopsis = true,
        mixinStandardHelpOptions = true,
        versionProvider = Launcher.class,
        showAtFileInUsageHelp = true,
        sortOptions = false,
        subcommands = {
                CommandLine.HelpCommand.class,
                GenerateCommand.class
        })
public class Launcher implements Callable<Integer>, CommandLine.IVersionProvider {
    static final String APP_COMMAND = "ade-generator";
    private static final Properties PROPERTIES = loadProperties();

    @Option(names = {"-L", "--log-level"}, scope = ScopeType.INHERIT, paramLabel = "<level>",
            description = "Log level: ${COMPLETION-CANDIDATES} (default: ${DEFAULT-VALUE}).")
    private LogLevel logLevel = LogLevel.info;

    @Option(names = "--log-file", scope = ScopeType.INHERIT, paramLabel = "<file>",
            description = "Write log messages to this file.")
    private Path logFile;

    @Option(names = "--quiet", scope = ScopeType.INHERIT,
            description = "Disable console log messages.")
    private boolean quiet;

    private final Logger logger = LoggerFactory.getLogger(Launcher.class);
    private String subCommandName;

    static {
        System.setProperty("picocli.disable.closures", "true");
        System.setProperty("log4j2.shutdownHookEnabled", "false");
    }

    enum LogLevel {
        error(Level.ERROR),
        warn(Level.WARN),
        info(Level.INFO),
        debug(Level.DEBUG),
        trace(Level.TRACE);

        private final Level level;

        LogLevel(Level level) {
            this.level = level;
        }
    }

    public static void main(String[] args) {
        int exitCode = new Launcher().run(args);
        LogManager.shutdown();
        System.exit(exitCode);
    }

    public int run(String[] args) {
        try {
            return execute(args);
        } catch (Throwable e) {
            logException(e);
            return CommandLine.ExitCode.SOFTWARE;
        }
    }

    private int execute(String[] args) {
        CommandLine cmd = new CommandLine(this)
                .setCaseInsensitiveEnumValuesAllowed(true)
                .setAbbreviatedOptionsAllowed(true)
                .setAbbreviatedSubcommandsAllowed(true)
                .setExecutionStrategy(new CommandLine.RunAll());

        try {
            CommandLine.ParseResult parseResult = cmd.parseArgs(args);
            List<CommandLine> commandLines = parseResult.asCommandLineList();
            for (CommandLine commandLine : commandLines) {
                if (commandLine.isUsageHelpRequested() || commandLine.isVersionHelpRequested()) {
                    return CommandLine.executeHelpRequest(parseResult);
                } else if (commandLine.getCommand() instanceof CommandLine.HelpCommand) {
                    return cmd.getExecutionStrategy().execute(parseResult);
                }
            }

            if (!parseResult.hasSubcommand()) {
                throw new CommandLine.ParameterException(cmd, "Missing required subcommand.");
            }

            initializeLogging();
            logger.info("Starting {}, version {}.", APP_COMMAND, version());

            subCommandName = commandLines.subList(1, commandLines.size()).stream()
                    .map(CommandLine::getCommandName)
                    .collect(Collectors.joining(" "));

            Instant start = Instant.now();
            int exitCode = cmd.getExecutionStrategy().execute(parseResult);
            logger.info("Total execution time: {}.", formatElapsedTime(Duration.between(start, Instant.now())));

            if (exitCode == CommandLine.ExitCode.OK) {
                logger.info("{} successfully completed.", APP_COMMAND);
            } else {
                logger.warn("{} execution failed.", APP_COMMAND);
            }

            return exitCode;
        } catch (CommandLine.ParameterException e) {
            try {
                cmd.getParameterExceptionHandler().handleParseException(e, args);
            } catch (Exception handlerException) {
                logException(handlerException);
            }

            return CommandLine.ExitCode.USAGE;
        } catch (CommandLine.ExecutionException e) {
            logException(e.getCause() != null ? e.getCause() : e);
            return CommandLine.ExitCode.SOFTWARE;
        }
    }

    @Override
    public Integer call() {
        logger.info("Executing '{}' command.", subCommandName);
        return CommandLine.ExitCode.OK;
    }

    private void initializeLogging() {
        if (logFile != null) {
            logFile = logFile.toAbsolutePath().normalize();
            if (Files.isDirectory(logFile)) {
                logFile = logFile.resolve(LoggerManager.DEFAULT_LOG_FILE);
            }
        }

        LoggerManager.configure(logLevel.level, !quiet, logFile);
        if (logFile != null) {
            logger.debug("Writing log messages to {}.", logFile);
        }
    }

    private void logException(Throwable e) {
        String message = e instanceof ExecutionException ?
                e.getMessage() :
                "An unexpected " + e.getClass().getName() + " error has occurred during execution.";
        Throwable cause = e instanceof ExecutionException ? e.getCause() : e;
        logger.error(message, cause);
        if (logLevel.level.toInt() >= Level.INFO.toInt()) {
            for (; cause != null; cause = cause.getCause()) {
                logger.error(cause.toString());
            }
        }

        logger.warn("{} execution failed.", APP_COMMAND);
    }

    private String formatElapsedTime(Duration elapsed) {
        long m = elapsed.toMinutes();
        long s = elapsed.toSecondsPart();
        return m > 0 ? String.format("%02d m, %02d s", m, s) : String.format("%02d s", s);
    }

    private static String version() {
        return PROPERTIES.getProperty("version", "(development build)");
    }

    // a missing file must not break the commands, for example if an IDE has not copied the resources
    private static Properties loadProperties() {
        Properties properties = new Properties();
        try (InputStream stream = Launcher.class.getResourceAsStream("application.properties")) {
            if (stream != null) {
                properties.load(stream);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to load the application properties.", e);
        }

        return properties;
    }

    @Override
    public String[] getVersion() {
        return new String[]{
                APP_COMMAND + " " + version(),
                "Copyright (C) " + PROPERTIES.getProperty("copyrightYear", "2026") + " Claus Nagel <claus.nagel@gmail.com>\n"
        };
    }
}
