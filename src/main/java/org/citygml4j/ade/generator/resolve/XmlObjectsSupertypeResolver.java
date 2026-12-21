/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.resolve;

import org.citygml4j.ade.generator.model.CoreRef;
import org.citygml4j.xml.CityGMLContext;
import org.citygml4j.xml.CityGMLContextException;
import org.xmlobjects.XMLObjects;
import org.xmlobjects.builder.ObjectBuilder;
import org.xmlobjects.gml.model.GMLObject;
import org.xmlobjects.gml.model.base.AbstractGML;
import org.xmlobjects.gml.model.feature.AbstractFeature;

import javax.xml.namespace.QName;
import java.util.*;

public class XmlObjectsSupertypeResolver implements SupertypeResolver<QName> {
    private static final String GML = "http://www.opengis.net/gml/3.2";
    private static final String GML_3_1 = "http://www.opengis.net/gml";
    private static final Map<QName, Class<?>> GML_ROOTS = Map.of(
            new QName(GML, "AbstractObject"), GMLObject.class,
            new QName(GML, "AbstractGML"), AbstractGML.class,
            new QName(GML, "AbstractFeature"), AbstractFeature.class,
            new QName(GML_3_1, "_Object"), GMLObject.class,
            new QName(GML_3_1, "_GML"), AbstractGML.class,
            new QName(GML_3_1, "_Feature"), AbstractFeature.class);

    private final XMLObjects xmlObjects;
    private final ClassLoader classLoader;
    private final Map<String, Set<String>> packages = new HashMap<>();

    public XmlObjectsSupertypeResolver(XMLObjects xmlObjects, ClassLoader classLoader) {
        this.xmlObjects = Objects.requireNonNull(xmlObjects, "The XML objects registry must not be null.");
        this.classLoader = Objects.requireNonNull(classLoader, "The class loader must not be null.");

        xmlObjects.getObjectTypes().forEach((type, names) -> names.forEach(name ->
                packages.computeIfAbsent(name.getNamespaceURI(), k -> new TreeSet<>())
                        .add(type.getPackageName())));
    }

    public static XmlObjectsSupertypeResolver newInstance() throws CityGMLContextException {
        ClassLoader classLoader = XmlObjectsSupertypeResolver.class.getClassLoader();
        return new XmlObjectsSupertypeResolver(CityGMLContext.newInstance(classLoader).getXMLObjects(), classLoader);
    }

    @Override
    public Optional<CoreRef> resolve(QName name) {
        Class<?> type = GML_ROOTS.get(name);
        if (type == null) {
            ObjectBuilder<?> builder = xmlObjects.getBuilder(name);
            type = builder != null ?
                    xmlObjects.getObjectType(name.getNamespaceURI(), builder) :
                    findByPackage(name);
        }

        return type != null && type != Object.class ?
                Optional.of(new CoreRef(type.getName())) :
                Optional.empty();
    }

    private Class<?> findByPackage(QName name) {
        String className = className(name.getLocalPart());
        Class<?> result = null;
        for (String packageName : packages.getOrDefault(name.getNamespaceURI(), Collections.emptySet())) {
            try {
                Class<?> type = Class.forName(packageName + "." + className, false, classLoader);
                if (result != null) {
                    return null;
                }

                result = type;
            } catch (ClassNotFoundException e) {
                // try the next package
            }
        }

        return result;
    }

    private String className(String localName) {
        if (localName.startsWith("_")) {
            String name = localName.substring(1);
            return name.startsWith("Abstract") ? name : "Abstract" + name;
        } else {
            return localName;
        }
    }
}
