/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.codegen.xml;

import com.palantir.javapoet.ClassName;
import org.citygml4j.ade.generator.binding.*;
import org.citygml4j.ade.generator.model.ObjectType;

import java.util.*;

class XmlNames {
    private final ClassName adeClass;
    private final ClassName walkerClass;
    private final Map<String, Module> modules = new LinkedHashMap<>();
    private final Map<ClassName, BoundClass> classes = new HashMap<>();
    private final Set<ClassName> withSubtypes = new HashSet<>();

    record Module(BoundNamespace namespace, ClassName className, String constant) {
    }

    XmlNames(Binding binding, String basePackage) {
        String adeName = binding.model().name();
        adeClass = ClassName.get(basePackage, JavaNames.className(adeName));
        walkerClass = ClassName.get(basePackage + ".walker", adeClass.simpleName() + "Walker");

        boolean single = binding.namespaces().size() == 1;
        for (BoundNamespace namespace : binding.namespaces()) {
            String name = single ?
                    adeClass.simpleName() :
                    JavaNames.className(Objects.requireNonNullElse(namespace.namespace().prefix(), "ns"));
            modules.put(namespace.namespace().uri(), new Module(namespace,
                    ClassName.get(namespace.basePackage() + ".module", name + "Module"),
                    constant(name) + "_NAMESPACE"));

            for (BoundType type : namespace.types()) {
                if (type instanceof BoundClass boundClass) {
                    classes.put(boundClass.className(), boundClass);
                }
            }
        }

        for (BoundClass boundClass : classes.values()) {
            if (boundClass.adeSuperclass()) {
                withSubtypes.add(boundClass.superclass());
            }
        }
    }

    ClassName adeClass() {
        return adeClass;
    }

    ClassName walkerClass() {
        return walkerClass;
    }

    Collection<Module> modules() {
        return modules.values();
    }

    Module module(String namespaceURI) {
        return modules.get(namespaceURI);
    }

    BoundClass boundClass(ClassName className) {
        return classes.get(className);
    }

    boolean hasSubtypes(BoundClass boundClass) {
        return withSubtypes.contains(boundClass.className());
    }

    boolean isGeneric(BoundClass boundClass) {
        return boundClass.def() instanceof ObjectType && (boundClass.isAbstract() || hasSubtypes(boundClass));
    }

    // the adapter that subclasses extend: the generic one if there is one
    ClassName superAdapter(BoundClass boundClass) {
        return isGeneric(boundClass) ? genericAdapter(boundClass) : adapter(boundClass);
    }

    ClassName genericAdapter(BoundClass boundClass) {
        String name = boundClass.className().simpleName();
        return adapterClass(boundClass.className(), name.startsWith("Abstract") ? name : "Abstract" + name);
    }

    // the concrete adapter, null for abstract classes
    ClassName adapter(BoundClass boundClass) {
        return boundClass.isAbstract() ? null : adapterClass(boundClass.className(), boundClass.className().simpleName());
    }

    ClassName propertyAdapter(ClassName propertyClass) {
        return adapterClass(propertyClass, propertyClass.simpleName());
    }

    private ClassName adapterClass(ClassName modelClass, String name) {
        String packageName = modelClass.packageName();
        packageName = packageName.substring(0, packageName.length() - ".model".length()) + ".adapter";
        return ClassName.get(packageName, name + "Adapter");
    }

    static String constant(String name) {
        return name.replaceAll("[^A-Za-z0-9]+", "_").toUpperCase(Locale.ROOT);
    }
}
