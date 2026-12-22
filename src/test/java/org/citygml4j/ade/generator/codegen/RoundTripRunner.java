/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.codegen;

import org.citygml4j.core.ade.ADE;
import org.citygml4j.core.ade.ADERegistry;
import org.citygml4j.core.model.CityGMLVersion;
import org.citygml4j.core.model.core.AbstractFeature;
import org.citygml4j.xml.CityGMLContext;
import org.citygml4j.xml.module.citygml.CoreModule;
import org.citygml4j.xml.reader.CityGMLReader;
import org.citygml4j.xml.writer.CityGMLWriter;
import org.xmlobjects.model.Child;

import java.io.ByteArrayOutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.*;

// runs in a class loader of its own, so that each ADE gets its own citygml4j registries
public class RoundTripRunner {

    public static String roundTrip(String adeClassName, String input) throws Exception {
        CityGMLContext context = context(adeClassName);
        AbstractFeature feature = read(context, input);

        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (CityGMLWriter writer = context.createCityGMLOutputFactory(CityGMLVersion.v3_0)
                .createCityGMLWriter(output, StandardCharsets.UTF_8.name())) {
            writer.withIndent("  ")
                    .withDefaultPrefixes()
                    .withDefaultNamespace(CoreModule.of(CityGMLVersion.v3_0).getNamespaceURI())
                    .write(feature);
        }

        return output.toString(StandardCharsets.UTF_8);
    }

    // returns the number of checked children and the violations
    public static Map<String, Object> checkParents(String adeClassName, String input, String adePackage)
            throws Exception {
        ParentCheck check = new ParentCheck(adePackage + ".");
        check.walk(read(context(adeClassName), input));
        return Map.of("checks", check.checks, "violations", List.copyOf(check.violations));
    }

    private static CityGMLContext context(String adeClassName) throws Exception {
        ClassLoader loader = RoundTripRunner.class.getClassLoader();
        ADE ade = (ADE) loader.loadClass(adeClassName).getDeclaredConstructor().newInstance();
        ADERegistry.getInstance().loadADE(ade);
        return CityGMLContext.newInstance(loader);
    }

    private static AbstractFeature read(CityGMLContext context, String input) throws Exception {
        try (CityGMLReader reader = context.createCityGMLInputFactory().createCityGMLReader(Path.of(input))) {
            return reader.next();
        }
    }

    // every child held in a field declared by an ADE class must have that object as parent; fields of
    // library classes, including the referenced object of a reference, are not checked
    private static class ParentCheck {
        private final String adePackage;
        private final Set<Object> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        private final List<String> violations = new ArrayList<>();
        private int checks;

        ParentCheck(String adePackage) {
            this.adePackage = adePackage;
        }

        void walk(Object object) throws IllegalAccessException {
            if (object == null || !visited.add(object)) {
                return;
            }

            switch (object) {
                case Collection<?> collection -> {
                    for (Object element : collection) {
                        walk(element);
                    }
                }
                case Map<?, ?> map -> {
                    for (Object value : map.values()) {
                        walk(value);
                    }
                }
                case Object[] array -> {
                    for (Object element : array) {
                        walk(element);
                    }
                }
                default -> walkFields(object);
            }
        }

        private void walkFields(Object object) throws IllegalAccessException {
            if (!isModel(object.getClass().getName())) {
                return;
            }

            for (Class<?> type = object.getClass(); type != null && isModel(type.getName());
                 type = type.getSuperclass()) {
                boolean ade = type.getName().startsWith(adePackage);
                for (Field field : type.getDeclaredFields()) {
                    if (Modifier.isStatic(field.getModifiers())) {
                        continue;
                    }

                    field.setAccessible(true);
                    Object value = field.get(object);
                    if (ade) {
                        check(object, type.getSimpleName() + "." + field.getName(), value);
                    }

                    walk(value);
                }
            }
        }

        private void check(Object object, String subject, Object value) {
            if (value instanceof Child child) {
                checks++;
                if (child.getParent() != object) {
                    violations.add(subject + ": the parent is not the object holding it");
                }
            } else if (value instanceof Collection<?> collection) {
                for (Object element : collection) {
                    check(object, subject, element);
                }
            }
        }

        private boolean isModel(String className) {
            return className.startsWith("org.citygml4j.") || className.startsWith("org.xmlobjects.")
                    || className.startsWith(adePackage);
        }
    }
}
