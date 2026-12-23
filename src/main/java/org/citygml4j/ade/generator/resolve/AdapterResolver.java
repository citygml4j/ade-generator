/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.resolve;

import org.xmlobjects.builder.ObjectBuilder;
import org.xmlobjects.serializer.ObjectSerializer;

import javax.xml.namespace.QName;
import java.lang.reflect.Modifier;
import java.util.Objects;
import java.util.Optional;

public class AdapterResolver {
    private static final String CORE_MODEL = "org.citygml4j.core.model.";
    private static final String XML_ADAPTER = "org.citygml4j.xml.adapter.";

    private final ClassLoader classLoader;
    private final AdapterLookup lookup;

    public enum Kind {
        GENERIC,
        CONCRETE
    }

    public record Adapter(Class<?> type, Kind kind) {
    }

    public AdapterResolver(AdapterLookup lookup, ClassLoader classLoader) {
        this.lookup = Objects.requireNonNull(lookup, "The adapter lookup must not be null.");
        this.classLoader = Objects.requireNonNull(classLoader, "The class loader must not be null.");
    }

    // the adapter citygml4j uses for the element, needed for CityGML 2.0, whose adapters do not follow the naming
    // convention; it must be an adapter for the model class
    public Optional<Adapter> resolve(QName element, Class<?> modelClass) {
        if (element != null && lookup.modelClass(element).filter(modelClass::equals).isPresent()) {
            Optional<Adapter> adapter = lookup.adapter(element).flatMap(this::classify);
            if (adapter.isPresent()) {
                return adapter;
            }
        }

        return resolve(modelClass);
    }

    public Optional<Adapter> resolve(Class<?> modelClass) {
        return classify(load(adapterClassName(modelClass.getName())));
    }

    private Optional<Adapter> classify(Class<?> type) {
        if (type == null
                || !ObjectBuilder.class.isAssignableFrom(type)
                || !ObjectSerializer.class.isAssignableFrom(type)) {
            return Optional.empty();
        }

        boolean isAbstract = Modifier.isAbstract(type.getModifiers());
        if (isAbstract && type.getTypeParameters().length == 1) {
            return Optional.of(new Adapter(type, Kind.GENERIC));
        } else if (!isAbstract && type.getTypeParameters().length == 0) {
            return Optional.of(new Adapter(type, Kind.CONCRETE));
        } else {
            return Optional.empty();
        }
    }

    // the adapter citygml4j uses for the property type, if it specializes the one found by convention: CityGML
    // 2.0 property types may need one that restricts the namespaces written
    public Optional<Class<?>> resolveConcrete(QName propertyType, Class<?> modelClass) {
        Optional<Class<?>> adapter = resolveConcrete(modelClass);
        if (propertyType != null && adapter.isPresent()) {
            for (Class<?> candidate : lookup.propertyAdapters(propertyType)) {
                if (adapter.get().isAssignableFrom(candidate)) {
                    return Optional.of(candidate);
                }
            }
        }

        return adapter;
    }

    public Optional<Class<?>> resolveConcrete(Class<?> modelClass) {
        return resolve(modelClass)
                .filter(adapter -> adapter.kind() == Kind.CONCRETE)
                .map(Adapter::type);
    }

    private String adapterClassName(String modelClassName) {
        String className = modelClassName.startsWith(CORE_MODEL) ?
                XML_ADAPTER + modelClassName.substring(CORE_MODEL.length()) :
                modelClassName.replace(".model.", ".adapter.");
        return className + "Adapter";
    }

    private Class<?> load(String className) {
        try {
            return Class.forName(className, false, classLoader);
        } catch (ClassNotFoundException e) {
            return null;
        }
    }
}
