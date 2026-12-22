/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.resolve;

import org.xmlobjects.builder.ObjectBuilder;
import org.xmlobjects.serializer.ObjectSerializer;

import java.lang.reflect.Modifier;
import java.util.Objects;
import java.util.Optional;

public class AdapterResolver {
    private static final String CORE_MODEL = "org.citygml4j.core.model.";
    private static final String XML_ADAPTER = "org.citygml4j.xml.adapter.";

    private final ClassLoader classLoader;

    public enum Kind {
        GENERIC,
        CONCRETE
    }

    public record Adapter(Class<?> type, Kind kind) {
    }

    public AdapterResolver(ClassLoader classLoader) {
        this.classLoader = Objects.requireNonNull(classLoader, "The class loader must not be null.");
    }

    public Optional<Adapter> resolve(Class<?> modelClass) {
        Class<?> type = load(adapterClassName(modelClass.getName()));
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
