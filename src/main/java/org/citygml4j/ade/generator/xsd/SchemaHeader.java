/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.xsd;

import org.xmlobjects.schema.SchemaHandlerException;
import org.xmlobjects.util.xml.SecureXMLProcessors;

import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.util.HashMap;
import java.util.Map;

record SchemaHeader(String targetNamespace, String version, Map<String, String> prefixes) {

    SchemaHeader {
        prefixes = Map.copyOf(prefixes);
    }

    static SchemaHeader read(URI source) throws SchemaHandlerException {
        try (InputStream stream = source.toURL().openStream()) {
            XMLStreamReader reader = SecureXMLProcessors.newXMLInputFactory().createXMLStreamReader(stream);
            try {
                while (reader.hasNext()) {
                    if (reader.next() == XMLStreamConstants.START_ELEMENT) {
                        Map<String, String> prefixes = new HashMap<>();
                        for (int i = 0; i < reader.getNamespaceCount(); i++) {
                            String prefix = reader.getNamespacePrefix(i);
                            if (prefix != null && !prefix.isEmpty()) {
                                prefixes.putIfAbsent(reader.getNamespaceURI(i), prefix);
                            }
                        }

                        return new SchemaHeader(
                                reader.getAttributeValue(null, "targetNamespace"),
                                reader.getAttributeValue(null, "version"),
                                prefixes);
                    }
                }
            } finally {
                reader.close();
            }
        } catch (IOException | XMLStreamException e) {
            throw new SchemaHandlerException("Failed to read the schema document " + source + ".", e);
        }

        throw new SchemaHandlerException("The schema document " + source + " has no root element.");
    }
}
