/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.codegen.xml;

import com.palantir.javapoet.*;
import org.citygml4j.ade.generator.binding.*;
import org.citygml4j.ade.generator.model.Association;
import org.citygml4j.ade.generator.model.ValueRef;
import org.citygml4j.core.model.ade.ADEObject;
import org.citygml4j.core.visitor.ADEWalker;
import org.citygml4j.core.visitor.ObjectWalker;
import org.xmlobjects.gml.model.base.AbstractAssociation;
import org.xmlobjects.gml.model.base.AbstractInlineProperty;
import org.xmlobjects.gml.model.base.AbstractProperty;
import org.xmlobjects.gml.model.base.AbstractReference;
import org.xmlobjects.gml.model.feature.FeatureProperty;

import javax.lang.model.SourceVersion;
import javax.lang.model.element.Modifier;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

class WalkerGenerator {
    private final XMLNames names;
    private final ClassLoader classLoader;

    WalkerGenerator(XMLNames names, ClassLoader classLoader) {
        this.names = names;
        this.classLoader = classLoader;
    }

    TypeSpec generate(Binding binding) {
        List<BoundClass> classes = new ArrayList<>();
        binding.namespaces().forEach(namespace -> namespace.types().forEach(type -> {
            if (type instanceof BoundClass boundClass) {
                classes.add(boundClass);
            }
        }));

        classes.sort(Comparator.comparing((BoundClass boundClass) -> boundClass.className().simpleName())
                .thenComparing(boundClass -> boundClass.className().packageName()));

        TypeSpec.Builder builder = TypeSpec.classBuilder(names.walkerClass())
                .addModifiers(Modifier.PUBLIC)
                .superclass(ADEWalker.class);

        for (BoundClass boundClass : classes) {
            MethodSpec visit = visit(boundClass);
            if (visit != null) {
                builder.addMethod(visit);
            }
        }

        return builder.build();
    }

    private MethodSpec visit(BoundClass boundClass) {
        String parameter = parameterName(boundClass.className().simpleName());
        CodeBlock.Builder body = CodeBlock.builder();

        CodeBlock superCall = superCall(boundClass, parameter);
        if (superCall != null) {
            body.add(superCall);
        }

        for (BoundField field : boundClass.fields()) {
            CodeBlock visit = visitField(field, parameter);
            if (visit == null) {
                continue;
            }

            if (!body.isEmpty()) {
                body.add("\n");
            }

            body.add(visit);
        }

        if (body.isEmpty()) {
            return null;
        }

        return MethodSpec.methodBuilder("visit")
                .addModifiers(Modifier.PUBLIC)
                .addParameter(boundClass.className(), parameter)
                .addCode(body.build())
                .build();
    }

    // visits the nearest superclass that has a visit method, in this walker or in the object walker
    private CodeBlock superCall(BoundClass boundClass, String parameter) {
        BoundClass current = boundClass;
        while (current.adeSuperclass()) {
            BoundClass superclass = names.boundClass(current.superclass());
            if (superclass == null) {
                return null;
            } else if (hasVisit(superclass)) {
                return CodeBlock.builder().addStatement("visit(($T) $N)", superclass.className(), parameter).build();
            }

            current = superclass;
        }

        ClassName visited = visitedSuperclass(current.superclass());
        return visited != null ?
                CodeBlock.builder().addStatement("walker.visit(($T) $N)", visited, parameter).build() :
                null;
    }

    private boolean hasVisit(BoundClass boundClass) {
        return superCall(boundClass, "x") != null
                || boundClass.fields().stream().anyMatch(field -> visitField(field, "x") != null);
    }

    private CodeBlock visitField(BoundField field, String parameter) {
        TypeName cast;
        String variable;
        Association association = field.def().association();
        boolean generated = field.type() instanceof ClassName type && names.isPropertyClass(type);
        if (generated || field.def().value() instanceof ValueRef.ADE) {
            if (association != Association.NONE) {
                cast = wildcard(switch (association) {
                    case FEATURE -> FeatureProperty.class;
                    case BY_VALUE_OR_REFERENCE -> AbstractProperty.class;
                    case INLINE -> AbstractInlineProperty.class;
                    default -> AbstractReference.class;
                });
                variable = association == Association.BY_REFERENCE ? "reference" : "property";
            } else if (names.boundClass((ClassName) field.type()) != null) {
                cast = ClassName.get(ADEObject.class);
                variable = "object";
            } else {
                // enumeration
                return null;
            }
        } else if (field.def().value() instanceof ValueRef.Simple) {
            return null;
        } else {
            ClassName className = field.type() instanceof ParameterizedTypeName parameterized ?
                    parameterized.rawType() :
                    (ClassName) field.type();
            Class<?> type = load(className.reflectionName());
            if (type == null || !AbstractAssociation.class.isAssignableFrom(type)) {
                return null;
            }

            cast = null;
            variable = AbstractReference.class.isAssignableFrom(type) ? "reference" : "property";
        }

        if (variable.equals(parameter)) {
            variable = variable + "Value";
        }

        CodeBlock.Builder code = CodeBlock.builder();
        if (field.list()) {
            code.beginControlFlow("if ($N.$N())", parameter, field.isSet())
                    .beginControlFlow("for ($T $N : new $T<>($N.$N()))", field.type(), variable, ArrayList.class,
                            parameter, field.getter())
                    .add(visitStatement(cast, CodeBlock.of("$N", variable)))
                    .endControlFlow()
                    .endControlFlow();
        } else {
            code.beginControlFlow("if ($N.$N() != null)", parameter, field.getter())
                    .add(visitStatement(cast, CodeBlock.of("$N.$N()", parameter, field.getter())))
                    .endControlFlow();
        }

        return code.build();
    }

    private CodeBlock visitStatement(TypeName cast, CodeBlock value) {
        return cast != null ?
                CodeBlock.builder().addStatement("walker.visit(($T) $L)", cast, value).build() :
                CodeBlock.builder().addStatement("walker.visit($L)", value).build();
    }

    // the nearest superclass for which the object walker has a visit method
    private ClassName visitedSuperclass(ClassName superclass) {
        for (Class<?> type = load(superclass.reflectionName()); type != null && type != Object.class;
             type = type.getSuperclass()) {
            try {
                ObjectWalker.class.getMethod("visit", type);
                return ClassName.get(type);
            } catch (NoSuchMethodException e) {
                // try the next superclass
            }
        }

        return null;
    }

    private TypeName wildcard(Class<?> type) {
        return ParameterizedTypeName.get(ClassName.get(type), WildcardTypeName.subtypeOf(Object.class));
    }

    private String parameterName(String simpleName) {
        String name = simpleName.startsWith("Abstract") && simpleName.length() > "Abstract".length() ?
                simpleName.substring("Abstract".length()) :
                simpleName;
        name = Character.toLowerCase(name.charAt(0)) + name.substring(1);
        return SourceVersion.isKeyword(name) || name.equals("walker") ? name + "Object" : name;
    }

    private Class<?> load(String className) {
        try {
            return Class.forName(className, false, classLoader);
        } catch (ClassNotFoundException e) {
            return null;
        }
    }
}
