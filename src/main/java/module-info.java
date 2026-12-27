/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

module org.citygml4j.ade.generator {
    requires com.palantir.javapoet;
    requires java.compiler;
    requires java.xml;
    requires org.citygml4j.xml;
    requires org.slf4j;
    requires tools.jackson.databind;

    // only needed for the command line tool
    requires static info.picocli;
    requires static org.apache.logging.log4j;
    requires static org.apache.logging.log4j.core;

    exports org.citygml4j.ade.generator;
    exports org.citygml4j.ade.generator.config;
    exports org.citygml4j.ade.generator.report;

    opens org.citygml4j.ade.generator.cli to info.picocli;
}
