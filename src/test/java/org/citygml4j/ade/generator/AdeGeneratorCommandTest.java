/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator;

import org.junit.jupiter.api.Test;
import picocli.CommandLine;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AdeGeneratorCommandTest {

    @Test
    void helpAndVersionSucceed() {
        assertEquals(CommandLine.ExitCode.OK, AdeGeneratorCommand.execute(new String[]{"--help"}));
        assertEquals(CommandLine.ExitCode.OK, AdeGeneratorCommand.execute(new String[]{"--version"}));
    }

    @Test
    void missingOptionsAreUsageErrors() {
        assertEquals(CommandLine.ExitCode.USAGE, AdeGeneratorCommand.execute(new String[]{"--schema", "ade.xsd"}));
    }

    @Test
    void executionErrorsAreReportedWithoutStackTrace() {
        assertEquals(CommandLine.ExitCode.SOFTWARE, AdeGeneratorCommand.execute(new String[]{
                "--schema", "ade.xsd", "--output", "out", "--package", "org.example", "--name", "Example"}));
    }
}
