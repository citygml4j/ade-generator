/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.resolve;

import org.citygml4j.ade.generator.model.CoreRef;
import org.citygml4j.core.util.CityGMLConstants;
import org.citygml4j.xml.CityGMLContext;
import org.citygml4j.xml.CityGMLContextException;
import org.xmlobjects.XMLObjects;
import org.xmlobjects.gml.model.GMLObject;
import org.xmlobjects.gml.model.base.AbstractGML;
import org.xmlobjects.gml.model.feature.AbstractFeature;

import javax.xml.namespace.QName;
import java.util.*;

public class XMLObjectsSupertypeResolver implements SupertypeResolver<QName> {
    private static final String GML = "http://www.opengis.net/gml/3.2";
    private static final String GML_3_1 = "http://www.opengis.net/gml";
    private static final String HOOK_PREFIX_2 = "_GenericApplicationPropertyOf";
    private static final Map<QName, Class<?>> GML_ROOTS = Map.of(
            new QName(GML, "AbstractObject"), GMLObject.class,
            new QName(GML, "AbstractGML"), AbstractGML.class,
            new QName(GML, "AbstractFeature"), AbstractFeature.class,
            new QName(GML_3_1, "_Object"), GMLObject.class,
            new QName(GML_3_1, "_GML"), AbstractGML.class,
            // CityGML 2.0 has no core:AbstractFeature; citygml4j reads gml:_Feature subtypes such as
            // core:Address into subclasses of its own AbstractFeature
            new QName(GML_3_1, "_Feature"), org.citygml4j.core.model.core.AbstractFeature.class);
    // 2.0 hooks whose element does not resolve to the class citygml4j reads the hook into
    private static final Map<QName, QName> HOOK_ELEMENTS = Map.of(
            new QName(CityGMLConstants.CITYGML_2_0_WATERBODY_NAMESPACE, "WaterObject"),
            new QName(CityGMLConstants.CITYGML_2_0_WATERBODY_NAMESPACE, "WaterBody"));

    private final AdapterLookup lookup;
    private final ClassLoader classLoader;
    private final Map<String, Set<String>> packages = new HashMap<>();

    public XMLObjectsSupertypeResolver(XMLObjects xmlObjects, ClassLoader classLoader) {
        this.lookup = new AdapterLookup(xmlObjects, classLoader);
        this.classLoader = Objects.requireNonNull(classLoader, "The class loader must not be null.");

        xmlObjects.getObjectTypes().forEach((type, names) -> names.forEach(name ->
                packages.computeIfAbsent(name.getNamespaceURI(), k -> new TreeSet<>())
                        .add(type.getPackageName())));
    }

    public static XMLObjectsSupertypeResolver newInstance() throws CityGMLContextException {
        ClassLoader classLoader = XMLObjectsSupertypeResolver.class.getClassLoader();
        return new XMLObjectsSupertypeResolver(CityGMLContext.newInstance(classLoader).getXMLObjects(), classLoader);
    }

    @Override
    public Optional<CoreRef> resolve(QName name) {
        return resolveClass(name).map(type -> new CoreRef(type.getName()));
    }

    // the head _GenericApplicationPropertyOf<X> names the element X or _X; the hook class is the first ADEOf
    // class found for the class of that element or one of its superclasses
    @Override
    public Optional<CoreRef> resolveHook(QName head) {
        if (!head.getLocalPart().startsWith(HOOK_PREFIX_2)) {
            return Optional.empty();
        }

        QName owner = new QName(head.getNamespaceURI(), head.getLocalPart().substring(HOOK_PREFIX_2.length()));
        owner = HOOK_ELEMENTS.getOrDefault(owner, owner);

        Optional<Class<?>> type = Optional.empty();
        for (String localName : lookup.localNames(owner.getNamespaceURI())) {
            if (localName.equalsIgnoreCase(owner.getLocalPart())) {
                type = resolveClass(new QName(owner.getNamespaceURI(), localName));
                break;
            }
        }

        if (type.isEmpty()) {
            type = resolveClass(new QName(owner.getNamespaceURI(), "_" + owner.getLocalPart()));
        }

        for (Class<?> current = type.orElse(null); current != null; current = current.getSuperclass()) {
            Class<?> hook = load(current.getPackageName() + ".ADEOf" + current.getSimpleName());
            if (hook != null) {
                return Optional.of(new CoreRef(hook.getName()));
            }
        }

        return Optional.empty();
    }

    private Optional<Class<?>> resolveClass(QName name) {
        Class<?> type = GML_ROOTS.get(name);
        if (type == null) {
            type = lookup.modelClass(name).orElseGet(() -> findByPackage(name));
        }

        return type != null && type != Object.class ? Optional.of(type) : Optional.empty();
    }

    private Class<?> findByPackage(QName name) {
        String className = AdapterLookup.abstractClassName(name.getLocalPart());
        if (!name.getLocalPart().startsWith("_")) {
            className = name.getLocalPart();
        }

        Class<?> result = null;
        for (String packageName : packages.getOrDefault(name.getNamespaceURI(), Collections.emptySet())) {
            Class<?> type = load(packageName + "." + className);
            if (type != null) {
                if (result != null) {
                    return null;
                }

                result = type;
            }
        }

        return result;
    }

    private Class<?> load(String className) {
        try {
            return Class.forName(className, false, classLoader);
        } catch (ClassNotFoundException e) {
            return null;
        }
    }
}
