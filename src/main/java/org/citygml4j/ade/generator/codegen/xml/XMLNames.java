/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.codegen.xml;

import com.palantir.javapoet.ClassName;
import org.citygml4j.ade.generator.binding.*;

import java.util.*;

class XMLNames {
    private final ClassName adeClass;
    private final ClassName walkerClass;
    private final Map<String, Module> modules = new LinkedHashMap<>();
    private final Map<ClassName, BoundClass> classes = new HashMap<>();
    private final Set<ClassName> propertyClasses = new HashSet<>();
    private final Set<ClassName> withSubtypes = new HashSet<>();

    record Module(BoundNamespace namespace, ClassName className, String constant) {
    }

    XMLNames(Binding binding, String basePackage) {
        adeClass = ClassName.get(basePackage, binding.model().className());
        walkerClass = ClassName.get(basePackage + ".walker", adeClass.simpleName() + "Walker");

        boolean single = binding.namespaces().size() == 1;
        for (BoundNamespace namespace : binding.namespaces()) {
            String name = single ?
                    adeClass.simpleName() :
                    JavaNames.className(Objects.requireNonNullElse(namespace.namespace().prefix(), "ns"));
            modules.put(namespace.namespace().uri(), new Module(namespace,
                    ClassName.get(namespace.basePackage() + ".module", name + "Module"),
                    constant(name) + "_NAMESPACE"));

            namespace.propertyClasses().forEach(property -> propertyClasses.add(property.className()));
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
        return boundClass.isAbstract() || hasSubtypes(boundClass);
    }

    // the adapter that subclasses extend: the generic one if there is one
    ClassName superAdapter(BoundClass boundClass) {
        return isGeneric(boundClass) ? genericAdapter(boundClass) : adapter(boundClass);
    }

    // Abstract<X>Adapter, or Generic<X>Adapter if that is the name of another adapter: the concrete one of a class
    // that is named Abstract<X> without being abstract, or one of the ADE's own class Abstract<X>
    ClassName genericAdapter(BoundClass boundClass) {
        ClassName className = boundClass.className();
        String name = className.simpleName();
        if (boundClass.isAbstract()) {
            return adapterClass(className, name.startsWith("Abstract") ? name : "Abstract" + name);
        }

        boolean taken = name.startsWith("Abstract") || classes.containsKey(className.peerClass("Abstract" + name));
        return adapterClass(className, (taken ? "Generic" : "Abstract") + name);
    }

    // the concrete adapter, null for abstract classes
    ClassName adapter(BoundClass boundClass) {
        return boundClass.isAbstract() ? null : adapterClass(boundClass.className(), boundClass.className().simpleName());
    }

    boolean isPropertyClass(ClassName className) {
        return propertyClasses.contains(className);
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
