/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.cli.logging;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.appender.ConsoleAppender;
import org.apache.logging.log4j.core.config.Configurator;
import org.apache.logging.log4j.core.config.builder.api.ConfigurationBuilder;
import org.apache.logging.log4j.core.config.builder.api.ConfigurationBuilderFactory;
import org.apache.logging.log4j.core.config.builder.api.RootLoggerComponentBuilder;
import org.apache.logging.log4j.core.config.builder.impl.BuiltConfiguration;

import java.nio.file.Path;

// a reduced version of the logging of citydb-tool: same pattern, console and file output
public class LoggerManager {
    public static final String DEFAULT_LOG_FILE = "citygml4j-ade-generator.log";

    private static final String LOG_PATTERN = "[%d{HH:mm:ss} %p] %m%n";
    private static final String CONSOLE_APPENDER_NAME = "LOG_CONSOLE";
    private static final String FILE_APPENDER_NAME = "LOG_FILE";

    private LoggerManager() {
    }

    public static void configure(org.slf4j.event.Level level, boolean console, Path logFile) {
        Level logLevel = Level.valueOf(level.name());
        ConfigurationBuilder<BuiltConfiguration> builder = ConfigurationBuilderFactory.newConfigurationBuilder();
        RootLoggerComponentBuilder rootLogger = builder.newRootLogger(logLevel);

        if (console) {
            // no stack traces unless debugging
            String pattern = logLevel.isMoreSpecificThan(Level.INFO) ? LOG_PATTERN + "%ex{0}" : LOG_PATTERN;
            rootLogger.add(builder.newAppenderRef(CONSOLE_APPENDER_NAME));
            builder.add(builder.newAppender(CONSOLE_APPENDER_NAME, "CONSOLE")
                    .addAttribute("target", ConsoleAppender.Target.SYSTEM_ERR)
                    .add(builder.newLayout("PatternLayout").addAttribute("pattern", pattern)));
        }

        if (logFile != null) {
            rootLogger.add(builder.newAppenderRef(FILE_APPENDER_NAME));
            builder.add(builder.newAppender(FILE_APPENDER_NAME, "File")
                    .addAttribute("fileName", logFile.toString())
                    .addAttribute("append", false)
                    .add(builder.newLayout("PatternLayout").addAttribute("pattern", LOG_PATTERN)));
        }

        Configurator.reconfigure(builder.add(rootLogger).build());
    }
}
