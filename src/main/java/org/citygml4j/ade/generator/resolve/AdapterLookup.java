/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.resolve;

import org.xmlobjects.XMLObjects;
import org.xmlobjects.builder.ObjectBuilder;
import org.xmlobjects.serializer.ObjectSerializer;

import javax.xml.namespace.QName;
import java.lang.reflect.Modifier;
import java.lang.reflect.Type;
import java.lang.reflect.TypeVariable;
import java.util.*;

// finds the adapter citygml4j uses for an element of a CityGML or GML schema: the registered builder of a
// concrete element, the generic abstract adapter named after an abstract element
public class AdapterLookup {
    private static final String DEPRECATED = ".deprecated.";

    private final XMLObjects xmlObjects;
    private final ClassLoader classLoader;
    private final Map<String, Set<String>> packages = new HashMap<>();
    private final Map<String, Set<String>> localNames = new HashMap<>();
    private final Set<String> sharedPackages = new TreeSet<>();

    public AdapterLookup(XMLObjects xmlObjects, ClassLoader classLoader) {
        this.xmlObjects = Objects.requireNonNull(xmlObjects, "The XML objects registry must not be null.");
        this.classLoader = Objects.requireNonNull(classLoader, "The class loader must not be null.");

        xmlObjects.getObjectTypes().forEach((type, names) -> names.forEach(name -> {
            localNames.computeIfAbsent(name.getNamespaceURI(), k -> new TreeSet<>()).add(name.getLocalPart());
            ObjectBuilder<?> builder = xmlObjects.getBuilder(name);
            if (builder != null) {
                String packageName = builder.getClass().getPackageName();
                packages.computeIfAbsent(name.getNamespaceURI(), k -> new TreeSet<>()).add(packageName);
                if (!packageName.contains(DEPRECATED)) {
                    sharedPackages.add(packageName);
                }
            }
        }));
    }

    public XMLObjects getXMLObjects() {
        return xmlObjects;
    }

    // the local names of the concrete elements registered for the namespace
    public Set<String> localNames(String namespaceURI) {
        return localNames.getOrDefault(namespaceURI, Collections.emptySet());
    }

    public Optional<Class<?>> adapter(QName element) {
        ObjectBuilder<?> builder = xmlObjects.getBuilder(element);
        return builder != null ?
                Optional.of(builder.getClass()) :
                Optional.ofNullable(abstractAdapter(element));
    }

    public Optional<Class<?>> modelClass(QName element) {
        ObjectBuilder<?> builder = xmlObjects.getBuilder(element);
        if (builder != null) {
            Class<?> type = xmlObjects.getObjectType(element.getNamespaceURI(), builder);
            return type != null && type != Object.class ? Optional.of(type) : Optional.empty();
        }

        Class<?> adapter = abstractAdapter(element);
        if (adapter != null) {
            Type bound = adapter.getTypeParameters()[0].getBounds()[0];
            if (bound instanceof Class<?> type && type != Object.class) {
                return Optional.of(type);
            }
        }

        return Optional.empty();
    }

    // abstract elements are named _X in CityGML 2.0 and GML 3.1.1, AbstractX in CityGML 3.0 and GML 3.2
    // the adapter named after a property type, such as deprecated.building.AbstractBoundarySurfacePropertyAdapter
    // for bldg:BoundarySurfacePropertyType
    public List<Class<?>> propertyAdapters(QName propertyType) {
        String localName = propertyType.getLocalPart();
        Set<String> packageNames = packages.get(propertyType.getNamespaceURI());
        if (packageNames == null || !localName.endsWith("PropertyType")) {
            return List.of();
        }

        String name = localName.substring(0, localName.length() - "Type".length());
        List<Class<?>> adapters = new ArrayList<>();
        for (String packageName : deprecatedFirst(packageNames)) {
            for (String className : List.of(name + "Adapter", abstractClassName(name) + "Adapter")) {
                Class<?> type = load(packageName + "." + className);
                if (type != null && !Modifier.isAbstract(type.getModifiers())
                        && ObjectBuilder.class.isAssignableFrom(type)
                        && ObjectSerializer.class.isAssignableFrom(type)) {
                    adapters.add(type);
                }
            }
        }

        return adapters;
    }

    private Class<?> abstractAdapter(QName element) {
        String localName = element.getLocalPart();
        Set<String> packageNames = packages.get(element.getNamespaceURI());
        if (packageNames == null || !(localName.startsWith("_") || localName.startsWith("Abstract"))) {
            return null;
        }

        // a CityGML 2.0 namespace has builders in deprecated packages and in packages shared with 3.0, whose
        // abstract adapters read 3.0 only
        String className = abstractClassName(localName) + "Adapter";
        Class<?> adapter = find(deprecatedFirst(packageNames), className);
        return adapter != null ? adapter : find(sharedPackages, className);
    }

    private List<String> deprecatedFirst(Set<String> packageNames) {
        List<String> sorted = new ArrayList<>(packageNames);
        sorted.sort(Comparator.comparing((String packageName) -> !packageName.contains(DEPRECATED)));
        return sorted;
    }

    private Class<?> find(Collection<String> packageNames, String className) {
        for (String packageName : packageNames) {
            Class<?> type = load(packageName + "." + className);
            if (type != null && isGenericAdapter(type)) {
                return type;
            }
        }

        return null;
    }

    private boolean isGenericAdapter(Class<?> type) {
        TypeVariable<?>[] parameters = type.getTypeParameters();
        return Modifier.isAbstract(type.getModifiers())
                && parameters.length == 1
                && ObjectBuilder.class.isAssignableFrom(type)
                && ObjectSerializer.class.isAssignableFrom(type);
    }

    static String abstractClassName(String localName) {
        String name = localName.startsWith("_") ? localName.substring(1) : localName;
        return name.startsWith("Abstract") ? name : "Abstract" + name;
    }

    private Class<?> load(String className) {
        try {
            return Class.forName(className, false, classLoader);
        } catch (ClassNotFoundException e) {
            return null;
        }
    }
}
