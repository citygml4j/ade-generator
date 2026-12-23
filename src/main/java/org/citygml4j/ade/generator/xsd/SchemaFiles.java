/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.xsd;

import org.citygml4j.ade.generator.report.Report;
import org.xmlobjects.schema.SchemaHandlerException;
import org.xmlobjects.util.xml.SecureXMLProcessors;

import javax.xml.XMLConstants;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

// the local schema files an ADE module needs: those of the ADE namespaces and the files they include or import,
// except for namespaces that citygml4j has its own schemas for
class SchemaFiles {
    private static final Set<String> REFERENCES = Set.of("include", "import", "redefine", "override");

    private final Set<String> knownNamespaces;
    private final Report report;

    private record Reference(String kind, String namespace, String location) {
    }

    SchemaFiles(Set<String> knownNamespaces, Report report) {
        this.knownNamespaces = knownNamespaces;
        this.report = report;
    }

    List<URI> collect(Collection<URI> sources) throws SchemaHandlerException {
        Set<URI> files = new LinkedHashSet<>();
        Set<URI> remote = new LinkedHashSet<>();
        Deque<URI> open = new ArrayDeque<>();
        sources.stream().map(URI::normalize).forEach(open::add);
        while (!open.isEmpty()) {
            URI source = open.remove();
            if (!isFile(source)) {
                remote.add(source);
            } else if (files.add(source)) {
                for (Reference reference : read(source)) {
                    if (reference.location() != null && !isKnown(reference)) {
                        URI target = resolve(source, reference.location());
                        if (target != null) {
                            open.add(target);
                        }
                    }
                }
            }
        }

        remote.forEach(source -> report.warning(source.toString(), "The schema file is not local and does not become " +
                "part of the module. It is loaded from its location whenever the schema of the ADE is parsed."));
        return List.copyOf(files);
    }

    private boolean isKnown(Reference reference) {
        return reference.kind().equals("import") && reference.namespace() != null
                && (knownNamespaces.contains(reference.namespace())
                || reference.namespace().equals(XMLConstants.XML_NS_URI));
    }

    private boolean isFile(URI source) {
        return "file".equalsIgnoreCase(source.getScheme());
    }

    private URI resolve(URI source, String location) {
        try {
            URI target = source.resolve(location.strip().replace(" ", "%20")).normalize();
            if (!isFile(target) || Files.isRegularFile(Path.of(target))) {
                return target;
            }
        } catch (IllegalArgumentException e) {
            // reported below
        }

        report.warning(source.toString(), "The referenced schema file " + location + " was not found and is missing " +
                "in the module.");
        return null;
    }

    private List<Reference> read(URI source) throws SchemaHandlerException {
        List<Reference> references = new ArrayList<>();
        try (InputStream stream = Files.newInputStream(Path.of(source))) {
            XMLStreamReader reader = SecureXMLProcessors.newXMLInputFactory().createXMLStreamReader(stream);
            try {
                int depth = 0;
                while (reader.hasNext()) {
                    int event = reader.next();
                    if (event == XMLStreamConstants.END_ELEMENT) {
                        depth--;
                    } else if (event == XMLStreamConstants.START_ELEMENT && ++depth == 2
                            && XMLConstants.W3C_XML_SCHEMA_NS_URI.equals(reader.getNamespaceURI())
                            && REFERENCES.contains(reader.getLocalName())) {
                        references.add(new Reference(reader.getLocalName(),
                                reader.getAttributeValue(null, "namespace"),
                                reader.getAttributeValue(null, "schemaLocation")));
                    }
                }
            } finally {
                reader.close();
            }
        } catch (IOException | XMLStreamException e) {
            throw new SchemaHandlerException("Failed to read the schema document " + source + ".", e);
        }

        return references;
    }
}
