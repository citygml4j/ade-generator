/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.xsd;

import org.citygml4j.ade.generator.report.Report;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SchemaFilesTest {

    @Test
    void reportsRemoteAndMissingFilesAndSkipsKnownNamespaces(@TempDir Path dir) throws Exception {
        Path schema = Files.writeString(dir.resolve("ade.xsd"), """
                <schema xmlns="http://www.w3.org/2001/XMLSchema" targetNamespace="urn:ade">
                  <include schemaLocation="my types.xsd"/>
                  <include schemaLocation="missing.xsd"/>
                  <import namespace="urn:known" schemaLocation="known.xsd"/>
                  <import namespace="urn:remote" schemaLocation="http://example.org/remote.xsd"/>
                  <import namespace="urn:nowhere"/>
                </schema>""");
        Path types = Files.writeString(dir.resolve("my types.xsd"),
                "<schema xmlns=\"http://www.w3.org/2001/XMLSchema\"/>");

        Report report = new Report();
        List<URI> files = new SchemaFiles(Set.of("urn:known"), report).collect(List.of(schema.toUri()));
        assertEquals(List.of(schema, types), files.stream().map(Path::of).toList());
        assertEquals(List.of(
                new Report.Entry(Report.Level.WARNING, schema.toUri().toString(), "The referenced schema file " +
                        "missing.xsd was not found and is missing in the module."),
                new Report.Entry(Report.Level.WARNING, "http://example.org/remote.xsd", "The schema file is not " +
                        "local and does not become part of the module. It is loaded from its location whenever the " +
                        "schema of the ADE is parsed.")), report.getEntries());
    }
}
