/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.codegen.model;

import com.palantir.javapoet.*;
import org.citygml4j.ade.generator.binding.*;
import org.citygml4j.ade.generator.model.Association;
import org.citygml4j.ade.generator.model.ChoiceGroup;
import org.citygml4j.core.model.ade.ADEObject;
import org.citygml4j.core.model.common.LevelOfDetail;
import org.citygml4j.core.model.core.AbstractSpaceBoundary;
import org.citygml4j.core.visitor.ObjectVisitor;
import org.xmlobjects.gml.model.base.AbstractInlineProperty;
import org.xmlobjects.gml.model.base.AbstractProperty;
import org.xmlobjects.gml.model.base.AbstractReference;
import org.xmlobjects.gml.model.base.AssociationAttributes;
import org.xmlobjects.gml.model.feature.FeatureProperty;
import org.xmlobjects.model.ChildList;

import javax.lang.model.SourceVersion;
import javax.lang.model.element.Modifier;
import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.lang.reflect.Type;
import java.util.*;

public class ModelGenerator {
    private static final String INDENT = "    ";

    public List<JavaFile> generate(Binding binding) {
        List<JavaFile> files = new ArrayList<>();
        for (BoundNamespace namespace : binding.namespaces()) {
            for (BoundType type : namespace.types()) {
                TypeSpec spec = switch (type) {
                    case BoundClass boundClass -> modelClass(boundClass);
                    case BoundEnum boundEnum -> enumType(boundEnum);
                };

                files.add(javaFile(type.className().packageName(), spec));
            }

            for (PropertyClass propertyClass : namespace.propertyClasses()) {
                files.add(javaFile(propertyClass.className().packageName(), propertyClass(propertyClass)));
            }
        }

        return files;
    }

    private JavaFile javaFile(String packageName, TypeSpec spec) {
        return JavaFile.builder(packageName, spec)
                .skipJavaLangImports(true)
                .indent(INDENT)
                .build();
    }

    private TypeSpec modelClass(BoundClass boundClass) {
        TypeSpec.Builder builder = TypeSpec.classBuilder(boundClass.className())
                .addModifiers(Modifier.PUBLIC)
                .superclass(boundClass.superclass())
                .addSuperinterfaces(boundClass.interfaces());

        if (boundClass.isAbstract()) {
            builder.addModifiers(Modifier.ABSTRACT);
        }

        for (BoundField field : boundClass.fields()) {
            FieldSpec.Builder fieldBuilder = FieldSpec.builder(field.fieldType(), field.name(), Modifier.PRIVATE);
            if (field.lod() != null) {
                fieldBuilder.addAnnotation(AnnotationSpec.builder(LevelOfDetail.class)
                        .addMember("value", "$L", field.lod())
                        .build());
            }

            builder.addField(fieldBuilder.build());
        }

        for (Method stub : boundClass.stubs()) {
            builder.addMethod(stub(stub));
        }

        if (boundClass.boundaries() != null) {
            builder.addMethod(isValidBoundary(boundClass.boundaries()));
        }

        Map<String, List<BoundField>> choices = choices(boundClass.fields());
        for (BoundField field : boundClass.fields()) {
            builder.addMethod(getter(field));
            if (field.list()) {
                builder.addMethod(isSet(field));
            }

            builder.addMethod(setter(field, alternatives(field, choices)));
        }

        Set<String> methods = new HashSet<>();
        builder.build().methodSpecs().forEach(method -> methods.add(method.name()));
        choices.forEach((id, fields) -> {
            String group = boundClass.groupNames().getOrDefault(id, groupName(id, fields, methods));
            builder.addMethod(isSetGroup(group, fields));
            builder.addMethod(unsetGroup(group, fields));
        });

        if (boundClass.overridesAccept()) {
            builder.addMethod(MethodSpec.methodBuilder("accept")
                    .addAnnotation(Override.class)
                    .addModifiers(Modifier.PUBLIC)
                    .addParameter(ObjectVisitor.class, "visitor")
                    .addStatement("visitor.visit(($T) this)", ADEObject.class)
                    .build());
        }

        return builder.build();
    }

    private MethodSpec getter(BoundField field) {
        MethodSpec.Builder builder = accessor(field, field.getter())
                .returns(field.fieldType());

        if (field.list()) {
            builder.beginControlFlow("if ($N == null)", field.name())
                    .addStatement(field.child() ? "$N = new $T<>(this)" : "$N = new $T<>()", field.name(),
                            field.child() ? ChildList.class : ArrayList.class)
                    .endControlFlow()
                    .addCode("\n");
        }

        return builder.addStatement("return $N", field.name()).build();
    }

    private MethodSpec isSet(BoundField field) {
        return accessor(field, field.isSet())
                .returns(TypeName.BOOLEAN)
                .addStatement("return $N != null && !$N.isEmpty()", field.name(), field.name())
                .build();
    }

    private MethodSpec setter(BoundField field, List<BoundField> alternatives) {
        MethodSpec.Builder builder = accessor(field, field.setter())
                .addParameter(field.fieldType(), field.name())
                .addStatement(field.child() ? "this.$N = asChild($N)" : "this.$N = $N", field.name(), field.name());

        for (BoundField alternative : alternatives) {
            builder.addStatement("this.$N = null", alternative.name());
        }

        return builder.build();
    }

    private MethodSpec.Builder accessor(BoundField field, String name) {
        MethodSpec.Builder builder = MethodSpec.methodBuilder(name).addModifiers(Modifier.PUBLIC);
        if (field.overrides()) {
            builder.addAnnotation(Override.class);
        }

        return builder;
    }

    private Map<String, List<BoundField>> choices(List<BoundField> fields) {
        Map<String, List<BoundField>> choices = new LinkedHashMap<>();
        for (BoundField field : fields) {
            ChoiceGroup choice = field.def().choice();
            if (choice != null) {
                choices.computeIfAbsent(choice.id(), k -> new ArrayList<>()).add(field);
            }
        }

        return choices;
    }

    private List<BoundField> alternatives(BoundField field, Map<String, List<BoundField>> choices) {
        ChoiceGroup choice = field.def().choice();
        if (choice == null) {
            return List.of();
        }

        return choices.get(choice.id()).stream()
                .filter(other -> other.def().choice().branch() != choice.branch())
                .toList();
    }

    private String groupName(String id, List<BoundField> fields, Set<String> methods) {
        List<List<String>> words = fields.stream().map(field -> words(field.name())).toList();
        List<String> suffix = new ArrayList<>();
        for (int i = 1; ; i++) {
            String word = null;
            boolean common = true;
            for (List<String> name : words) {
                if (name.size() < i) {
                    common = false;
                    break;
                }

                String current = name.get(name.size() - i);
                if (word == null) {
                    word = current;
                } else if (!word.equals(current)) {
                    common = false;
                    break;
                }
            }

            if (!common) {
                break;
            }

            suffix.addFirst(JavaNames.capitalize(word));
        }

        String group = suffix.isEmpty() ? JavaNames.capitalize(id) : String.join("", suffix);
        if (methods.contains("isSet" + group) || methods.contains("unset" + group)
                || SourceVersion.isKeyword(group.toLowerCase(Locale.ROOT))) {
            group = JavaNames.capitalize(id);
        }

        return group;
    }

    private List<String> words(String name) {
        List<String> words = new ArrayList<>();
        int start = 0;
        for (int i = 1; i < name.length(); i++) {
            if (Character.isUpperCase(name.charAt(i))) {
                words.add(name.substring(start, i).toLowerCase(Locale.ROOT));
                start = i;
            }
        }

        words.add(name.substring(start).toLowerCase(Locale.ROOT));
        return words;
    }

    private MethodSpec isSetGroup(String group, List<BoundField> fields) {
        CodeBlock.Builder condition = CodeBlock.builder();
        for (int i = 0; i < fields.size(); i++) {
            BoundField field = fields.get(i);
            if (i > 0) {
                condition.add("\n|| ");
            }

            condition.add(field.list() ? "($N != null && !$N.isEmpty())" : "$N != null",
                    field.list() ? new Object[]{field.name(), field.name()} : new Object[]{field.name()});
        }

        return MethodSpec.methodBuilder("isSet" + group)
                .addModifiers(Modifier.PUBLIC)
                .returns(TypeName.BOOLEAN)
                .addStatement("return $L", condition.build())
                .build();
    }

    private MethodSpec unsetGroup(String group, List<BoundField> fields) {
        MethodSpec.Builder builder = MethodSpec.methodBuilder("unset" + group)
                .addModifiers(Modifier.PUBLIC);
        fields.forEach(field -> builder.addStatement("$N = null", field.name()));
        return builder.build();
    }

    private MethodSpec isValidBoundary(List<ClassName> boundaries) {
        CodeBlock.Builder condition = CodeBlock.builder();
        for (ClassName boundary : boundaries) {
            condition.add("$T.class.isAssignableFrom(type)\n|| ", boundary);
        }

        condition.add("$T.class.isAssignableFrom(type)", ADEObject.class);
        return MethodSpec.methodBuilder("isValidBoundary")
                .addAnnotation(Override.class)
                .addModifiers(Modifier.PUBLIC)
                .returns(TypeName.BOOLEAN)
                .addParameter(ParameterizedTypeName.get(ClassName.get(Class.class),
                        WildcardTypeName.subtypeOf(AbstractSpaceBoundary.class)), "type")
                .addStatement("return $L", condition.build())
                .build();
    }

    private MethodSpec stub(Method method) {
        MethodSpec.Builder builder = MethodSpec.methodBuilder(method.getName())
                .addAnnotation(Override.class)
                .addModifiers(java.lang.reflect.Modifier.isProtected(method.getModifiers()) ?
                        Modifier.PROTECTED :
                        Modifier.PUBLIC)
                .returns(TypeName.get(method.getGenericReturnType()));

        Set<String> names = new HashSet<>();
        Parameter[] parameters = method.getParameters();
        for (int i = 0; i < parameters.length; i++) {
            String name = parameterName(parameters[i], i, names);
            builder.addParameter(TypeName.get(parameters[i].getParameterizedType()), name);
        }

        for (Type exception : method.getGenericExceptionTypes()) {
            builder.addException(TypeName.get(exception));
        }

        Class<?> returnType = method.getReturnType();
        if (returnType == boolean.class) {
            builder.addStatement("return false");
        } else if (returnType == char.class) {
            builder.addStatement("return '\\0'");
        } else if (returnType.isPrimitive() && returnType != void.class) {
            builder.addStatement("return 0");
        } else if (returnType != void.class) {
            builder.addStatement("return null");
        }

        return builder.build();
    }

    private String parameterName(Parameter parameter, int index, Set<String> names) {
        String name;
        if (parameter.isNamePresent()) {
            name = parameter.getName();
        } else if (parameter.getType() == Class.class) {
            name = "type";
        } else if (parameter.getType().isPrimitive() || parameter.getType().isArray()) {
            name = "arg" + index;
        } else {
            String simpleName = parameter.getType().getSimpleName();
            name = Character.toLowerCase(simpleName.charAt(0)) + simpleName.substring(1);
        }

        if (SourceVersion.isKeyword(name) || !names.add(name)) {
            name = "arg" + index;
            names.add(name);
        }

        return name;
    }

    private TypeSpec propertyClass(PropertyClass propertyClass) {
        if (propertyClass.association() == Association.BY_REFERENCE) {
            return referenceClass(propertyClass);
        }

        ClassName target = propertyClass.target();
        Class<?> base = switch (propertyClass.association()) {
            case FEATURE -> FeatureProperty.class;
            case BY_VALUE_OR_REFERENCE -> AbstractProperty.class;
            case INLINE -> AbstractInlineProperty.class;
            case BY_REFERENCE, NONE -> throw new IllegalArgumentException("A property class needs an association.");
        };

        TypeSpec.Builder builder = TypeSpec.classBuilder(propertyClass.className())
                .addModifiers(Modifier.PUBLIC)
                .superclass(ParameterizedTypeName.get(ClassName.get(base), target))
                .addSuperinterface(ADEObject.class)
                .addMethod(MethodSpec.constructorBuilder()
                        .addModifiers(Modifier.PUBLIC)
                        .build())
                .addMethod(MethodSpec.constructorBuilder()
                        .addModifiers(Modifier.PUBLIC)
                        .addParameter(target, "object")
                        .addStatement("super(object)")
                        .build());

        if (propertyClass.association() != Association.INLINE) {
            builder.addMethod(MethodSpec.constructorBuilder()
                    .addModifiers(Modifier.PUBLIC)
                    .addParameter(String.class, "href")
                    .addStatement("super(href)")
                    .build());
        }

        return builder.addMethod(getTargetType(target)).build();
    }

    private TypeSpec referenceClass(PropertyClass propertyClass) {
        ClassName target = propertyClass.target();
        return TypeSpec.classBuilder(propertyClass.className())
                .addModifiers(Modifier.PUBLIC)
                .superclass(ParameterizedTypeName.get(ClassName.get(AbstractReference.class), target))
                .addSuperinterface(ADEObject.class)
                .addMethod(MethodSpec.constructorBuilder()
                        .addModifiers(Modifier.PUBLIC)
                        .build())
                .addMethod(MethodSpec.constructorBuilder()
                        .addModifiers(Modifier.PUBLIC)
                        .addParameter(String.class, "href")
                        .addStatement("super(href)")
                        .build())
                .addMethod(MethodSpec.constructorBuilder()
                        .addModifiers(Modifier.PUBLIC)
                        .addParameter(target, "object")
                        .addStatement("super(object)")
                        .build())
                .addMethod(MethodSpec.constructorBuilder()
                        .addModifiers(Modifier.PUBLIC)
                        .addParameter(AssociationAttributes.class, "reference")
                        .addStatement("super(reference)")
                        .build())
                .addMethod(getTargetType(target))
                .build();
    }

    private MethodSpec getTargetType(ClassName target) {
        return MethodSpec.methodBuilder("getTargetType")
                .addAnnotation(Override.class)
                .addModifiers(Modifier.PUBLIC)
                .returns(ParameterizedTypeName.get(ClassName.get(Class.class), target))
                .addStatement("return $T.class", target)
                .build();
    }

    private TypeSpec enumType(BoundEnum boundEnum) {
        ClassName name = boundEnum.className();
        TypeSpec.Builder builder = TypeSpec.enumBuilder(name)
                .addModifiers(Modifier.PUBLIC);

        for (BoundEnum.Constant constant : boundEnum.constants()) {
            builder.addEnumConstant(constant.name(), TypeSpec.anonymousClassBuilder("$S", constant.value()).build());
        }

        return builder.addField(String.class, "value", Modifier.PRIVATE, Modifier.FINAL)
                .addMethod(MethodSpec.constructorBuilder()
                        .addParameter(String.class, "value")
                        .addStatement("this.value = value")
                        .build())
                .addMethod(MethodSpec.methodBuilder("toValue")
                        .addModifiers(Modifier.PUBLIC)
                        .returns(String.class)
                        .addStatement("return value")
                        .build())
                .addMethod(MethodSpec.methodBuilder("fromValue")
                        .addModifiers(Modifier.PUBLIC, Modifier.STATIC)
                        .returns(name)
                        .addParameter(String.class, "value")
                        .beginControlFlow("for ($T v : $T.values())", name, name)
                        .beginControlFlow("if (v.value.equals(value))")
                        .addStatement("return v")
                        .endControlFlow()
                        .endControlFlow()
                        .addCode("\n")
                        .addStatement("return null")
                        .build())
                .addMethod(MethodSpec.methodBuilder("toString")
                        .addAnnotation(Override.class)
                        .addModifiers(Modifier.PUBLIC)
                        .returns(String.class)
                        .addStatement("return value")
                        .build())
                .build();
    }
}
