/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.roundtrip;

import org.citygml4j.core.ade.ADE;
import org.citygml4j.core.ade.ADERegistry;
import org.citygml4j.core.model.CityGMLVersion;
import org.citygml4j.core.model.core.AbstractFeature;
import org.citygml4j.xml.CityGMLContext;
import org.citygml4j.xml.module.citygml.CoreModule;
import org.citygml4j.xml.reader.CityGMLReader;
import org.citygml4j.xml.writer.CityGMLWriter;
import org.xml.sax.ErrorHandler;
import org.xml.sax.SAXParseException;
import org.xmlobjects.model.Child;
import org.xmlobjects.xml.TextContent;

import javax.xml.XMLConstants;
import javax.xml.transform.stream.StreamSource;
import javax.xml.validation.Schema;
import javax.xml.validation.SchemaFactory;
import javax.xml.validation.Validator;

import java.io.ByteArrayOutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZoneOffset;
import java.util.*;

// runs in a class loader of its own, so that each ADE gets its own citygml4j registries, see IsolatedRunner; the
// context and the schema are kept for all calls in that class loader
public class RoundTripRunner {
    private static CityGMLContext context;
    private static Schema schema;

    public static String roundTrip(String adeClassName, String input) throws Exception {
        return roundTrip(adeClassName, input, CityGMLVersion.v3_0.name());
    }

    public static String roundTrip(String adeClassName, String input, String versionName) throws Exception {
        CityGMLVersion version = CityGMLVersion.valueOf(versionName);
        CityGMLContext context = context(adeClassName);
        return write(context, read(context, input), version);
    }

    // reads the input with one context, and returns the output, the schema errors of input and output, and the
    // result of the parent check; times without offset are read as UTC, so that the output does not depend on
    // the time zone of the machine
    public static Map<String, Object> check(String adeClassName, String input, String versionName,
                                            String adePackage) throws Exception {
        TextContent.setZoneOffsetProvider(dateTime -> ZoneOffset.UTC);
        CityGMLVersion version = CityGMLVersion.valueOf(versionName);
        CityGMLContext context = context(adeClassName);
        AbstractFeature feature = read(context, input);

        ParentCheck check = new ParentCheck(adePackage + ".");
        check.walk(feature);

        String output = write(context, feature, version);
        Validator validator = validator(context);
        return Map.of("output", output,
                "inputErrors", validate(validator, Files.readString(Path.of(input))),
                "outputErrors", validate(validator, output),
                "checks", check.checks,
                "violations", List.copyOf(check.violations));
    }

    // a city model holding every concrete ADE class, see SyntheticData
    public static String synthesize(String adeClassName, String plan, String versionName) throws Exception {
        CityGMLVersion version = CityGMLVersion.valueOf(versionName);
        CityGMLContext context = context(adeClassName);
        AbstractFeature cityModel = new SyntheticData(context, plan).build();
        return write(context, cityModel, version);
    }

    // the classes of the ADEs that citygml4j finds by itself
    public static List<String> loadADEs() throws Exception {
        ADERegistry.getInstance().loadADEs();
        return ADERegistry.getInstance().getADEs().stream().map(ade -> ade.getClass().getName()).toList();
    }

    private static String write(CityGMLContext context, AbstractFeature feature, CityGMLVersion version)
            throws Exception {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (CityGMLWriter writer = context.createCityGMLOutputFactory(version)
                .createCityGMLWriter(output, StandardCharsets.UTF_8.name())) {
            writer.withIndent("  ")
                    .withDefaultPrefixes()
                    .withDefaultNamespace(CoreModule.of(version).getNamespaceURI())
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

    // returns the schema errors of the document, validated against the CityGML schemas and the ADE schema
    public static List<String> validate(String adeClassName, String document) throws Exception {
        return validate(validator(context(adeClassName)), document);
    }

    private static Validator validator(CityGMLContext context) throws Exception {
        if (schema == null) {
            schema = SchemaFactory.newInstance(XMLConstants.W3C_XML_SCHEMA_NS_URI)
                    .newSchema(context.getDefaultSchemaHandler().getSchemas());
        }

        return schema.newValidator();
    }

    private static List<String> validate(Validator validator, String document) throws Exception {
        List<String> errors = new ArrayList<>();
        validator.setErrorHandler(new ErrorHandler() {
            @Override
            public void warning(SAXParseException e) {
                error(e);
            }

            @Override
            public void error(SAXParseException e) {
                errors.add("[" + e.getLineNumber() + ", " + e.getColumnNumber() + "] " + e.getMessage());
            }

            @Override
            public void fatalError(SAXParseException e) {
                error(e);
            }
        });

        validator.validate(new StreamSource(new StringReader(document)));
        return errors;
    }

    private static CityGMLContext context(String adeClassName) throws Exception {
        ClassLoader loader = RoundTripRunner.class.getClassLoader();
        Class<?> adeClass = loader.loadClass(adeClassName);
        ADERegistry registry = ADERegistry.getInstance();
        if (registry.getADEs().stream().noneMatch(adeClass::isInstance)) {
            registry.loadADE((ADE) adeClass.getDeclaredConstructor().newInstance());
            context = null;
        }

        if (context == null) {
            context = CityGMLContext.newInstance(loader);
        }

        return context;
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
