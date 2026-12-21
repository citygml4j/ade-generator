/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator;

import org.citygml4j.ade.generator.config.GeneratorConfig;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

public class AdeGenerator {
    private static final String USAGE = """
            Usage: citygml4j-ade-generator --schema <xsd> --output <dir> --package <base package> --name <ADE name>
                                           [--mapping <json>]""";

    private final GeneratorConfig config;

    public AdeGenerator(GeneratorConfig config) {
        this.config = config;
    }

    public GeneratorConfig getConfig() {
        return config;
    }

    public void run() {
        throw new UnsupportedOperationException("Code generation is not implemented yet.");
    }

    public static void main(String[] args) {
        GeneratorConfig config;
        try {
            config = parseArguments(args);
        } catch (IllegalArgumentException e) {
            System.err.println(e.getMessage());
            System.err.println(USAGE);
            System.exit(1);
            return;
        }

        new AdeGenerator(config).run();
    }

    static GeneratorConfig parseArguments(String[] args) {
        Map<String, String> options = new HashMap<>();
        for (int i = 0; i < args.length; i++) {
            String option = args[i];
            if (!option.startsWith("--")) {
                throw new IllegalArgumentException("Unexpected argument: " + option);
            } else if (i + 1 == args.length) {
                throw new IllegalArgumentException("Missing value for " + option + ".");
            }

            options.put(option.substring(2), args[++i]);
        }

        String mapping = options.remove("mapping");
        GeneratorConfig config = new GeneratorConfig(
                Path.of(required(options, "schema")),
                Path.of(required(options, "output")),
                required(options, "package"),
                required(options, "name"),
                mapping != null ? Path.of(mapping) : null);

        if (!options.isEmpty()) {
            throw new IllegalArgumentException("Unknown options: " + String.join(", ", options.keySet()) + ".");
        }

        return config;
    }

    private static String required(Map<String, String> options, String name) {
        String value = options.remove(name);
        if (value == null) {
            throw new IllegalArgumentException("Missing option --" + name + ".");
        }

        return value;
    }
}
