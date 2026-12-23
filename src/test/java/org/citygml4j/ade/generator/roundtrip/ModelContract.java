/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.roundtrip;

import com.palantir.javapoet.ClassName;
import com.palantir.javapoet.ParameterizedTypeName;
import com.palantir.javapoet.TypeName;
import org.citygml4j.ade.generator.binding.*;
import org.citygml4j.ade.generator.model.Association;
import org.citygml4j.ade.generator.model.ChoiceGroup;
import org.xmlobjects.gml.model.common.GenericElement;
import org.xmlobjects.model.Child;
import org.xmlobjects.model.ChildList;

import javax.xml.datatype.DatatypeFactory;
import javax.xml.parsers.DocumentBuilderFactory;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.*;

// checks the parent relations and choices of compiled model classes against their binding
class ModelContract {
    private final Binding binding;
    private final ClassLoader loader;
    private final Map<ClassName, BoundClass> classes = new HashMap<>();
    private final List<String> violations = new ArrayList<>();
    private int checks;

    ModelContract(Binding binding, ClassLoader loader) {
        this.binding = binding;
        this.loader = loader;
        binding.namespaces().forEach(namespace -> namespace.types().forEach(type -> {
            if (type instanceof BoundClass boundClass) {
                classes.put(boundClass.className(), boundClass);
            }
        }));
    }

    List<String> check() throws Exception {
        violations.clear();
        checks = 0;
        for (BoundClass boundClass : classes.values()) {
            if (boundClass.isAbstract()) {
                // the fields of abstract classes are checked on their concrete subclasses
                if (concreteSubclass(boundClass) == null) {
                    violations.add(boundClass.className().simpleName() + ": no concrete class to check it on");
                }

                continue;
            }

            Class<?> type = load(boundClass.className());
            List<BoundField> fields = fields(boundClass);
            for (BoundField field : fields) {
                checkField(type, field);
            }

            checkChoices(type, fields);
        }

        for (BoundNamespace namespace : binding.namespaces()) {
            for (PropertyClass propertyClass : namespace.propertyClasses()) {
                checkPropertyClass(propertyClass);
            }
        }

        return List.copyOf(violations);
    }

    int checks() {
        return checks;
    }

    private void checkField(Class<?> type, BoundField field) throws Exception {
        String subject = type.getSimpleName() + "." + field.name();
        Method getter = type.getMethod(field.getter());
        Method setter = setter(type, field);

        if (field.list()) {
            Object object = newInstance(type);
            Object list = getter.invoke(object);
            expect(list == getter.invoke(object), subject, "the getter returns a new list on each call");
            Object value = value(field.type());
            ((List<Object>) list).add(value);
            expect(((List<?>) getter.invoke(object)).contains(value), subject, "an element added through the " +
                    "getter is lost");
            expect((boolean) type.getMethod(field.isSet()).invoke(object), subject, "isSet is false after adding");
            if (field.child()) {
                expect(list instanceof ChildList<?> childList && childList.getParent() == object, subject,
                        "the getter does not return a ChildList with the object as parent");
                expect(((Child) value).getParent() == object, subject, "an element added through the getter " +
                        "does not get the object as parent");
            }

            object = newInstance(type);
            value = value(field.type());
            setter.invoke(object, new ArrayList<>(List.of(value)));
            expect(((List<?>) getter.invoke(object)).contains(value), subject, "a list set through the setter " +
                    "is lost");
            if (field.child()) {
                expect(((Child) value).getParent() == object, subject, "an element of a list set through the " +
                        "setter does not get the object as parent");
                expect(getter.invoke(object) instanceof ChildList<?> childList && childList.getParent() == object,
                        subject, "a list set through the setter is not a ChildList with the object as parent");
            }
        } else {
            Object object = newInstance(type);
            Object value = value(field.type());
            setter.invoke(object, value);
            expect(getter.invoke(object) == value, subject, "the getter does not return the value set");
            if (field.child()) {
                expect(((Child) value).getParent() == object, subject, "the setter does not set the object as " +
                        "parent");
            }
        }
    }

    private void checkChoices(Class<?> type, List<BoundField> fields) throws Exception {
        for (BoundField field : fields) {
            ChoiceGroup choice = field.def().choice();
            if (choice == null) {
                continue;
            }

            for (BoundField other : fields) {
                ChoiceGroup otherChoice = other.def().choice();
                if (otherChoice == null || !otherChoice.id().equals(choice.id())
                        || otherChoice.branch() == choice.branch()) {
                    continue;
                }

                String subject = type.getSimpleName() + "." + other.name();
                Object object = newInstance(type);
                setter(type, field).invoke(object, argument(field));
                setter(type, other).invoke(object, argument(other));
                Object cleared = type.getMethod(field.getter()).invoke(object);
                expect(field.list() ? ((List<?>) cleared).isEmpty() : cleared == null, subject,
                        "the setter does not clear the alternative " + field.name());
            }
        }
    }

    private void checkPropertyClass(PropertyClass propertyClass) throws Exception {
        if (propertyClass.association() == Association.BY_REFERENCE) {
            // a referenced object is deliberately not a child
            return;
        }

        String subject = propertyClass.className().simpleName();
        BoundClass target = classes.get(propertyClass.target());
        if (target == null) {
            return;
        }

        BoundClass concrete = target.isAbstract() ? concreteSubclass(target) : target;
        if (concrete == null) {
            violations.add(subject + ": no concrete target to check it with");
            return;
        }

        Class<?> type = load(propertyClass.className());
        Object value = newInstance(load(concrete.className()));
        Object property = type.getConstructor(load(target.className())).newInstance(value);
        checks++;
        expect(((Child) value).getParent() == property, subject, "the constructor does not set the property as " +
                "parent of its object");
    }

    private Object argument(BoundField field) throws Exception {
        Object value = value(field.type());
        return field.list() ? new ArrayList<>(List.of(value)) : value;
    }

    private Method setter(Class<?> type, BoundField field) throws NoSuchMethodException {
        for (Method method : type.getMethods()) {
            if (method.getName().equals(field.setter()) && method.getParameterCount() == 1) {
                return method;
            }
        }

        throw new NoSuchMethodException(type.getName() + "." + field.setter());
    }

    private List<BoundField> fields(BoundClass boundClass) {
        Deque<BoundField> fields = new ArrayDeque<>();
        for (BoundClass current = boundClass; current != null;
             current = current.adeSuperclass() ? classes.get(current.superclass()) : null) {
            current.fields().reversed().forEach(fields::addFirst);
        }

        return new ArrayList<>(fields);
    }

    private BoundClass concreteSubclass(BoundClass boundClass) {
        for (BoundClass candidate : classes.values()) {
            if (!candidate.isAbstract()) {
                for (BoundClass current = candidate; current.adeSuperclass();
                     current = classes.get(current.superclass())) {
                    if (current.superclass().equals(boundClass.className())) {
                        return candidate;
                    }
                }
            }
        }

        return null;
    }

    private Object value(TypeName typeName) throws Exception {
        ClassName className = typeName instanceof ParameterizedTypeName parameterized ?
                parameterized.rawType() :
                (ClassName) typeName;
        BoundClass boundClass = classes.get(className);
        if (boundClass != null && boundClass.isAbstract()) {
            className = concreteSubclass(boundClass).className();
        }

        Class<?> type = load(className);
        if (type == String.class) {
            return "value";
        } else if (type == Boolean.class) {
            return Boolean.TRUE;
        } else if (type == Integer.class) {
            return 1;
        } else if (type == Double.class) {
            return 1.0;
        } else if (type == LocalDate.class) {
            return LocalDate.of(2026, 1, 1);
        } else if (type == OffsetDateTime.class) {
            return OffsetDateTime.of(2026, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC);
        } else if (type == javax.xml.datatype.Duration.class) {
            return DatatypeFactory.newInstance().newDuration("P1D");
        } else if (type.isEnum()) {
            return type.getEnumConstants()[0];
        } else if (type == GenericElement.class) {
            return GenericElement.of(DocumentBuilderFactory.newInstance().newDocumentBuilder().newDocument()
                    .createElementNS("http://example.org", "value"));
        } else {
            return newInstance(type);
        }
    }

    private Object newInstance(Class<?> type) throws Exception {
        if (Modifier.isAbstract(type.getModifiers())) {
            throw new IllegalStateException("Cannot create an instance of the abstract class " + type.getName());
        }

        Constructor<?> constructor = type.getConstructor();
        try {
            return constructor.newInstance();
        } catch (InvocationTargetException e) {
            throw new IllegalStateException("Cannot create an instance of " + type.getName(), e.getCause());
        }
    }

    private Class<?> load(ClassName className) throws ClassNotFoundException {
        return Class.forName(className.reflectionName(), false, loader);
    }

    private void expect(boolean condition, String subject, String message) {
        checks++;
        if (!condition) {
            violations.add(subject + ": " + message);
        }
    }
}
