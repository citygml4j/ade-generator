/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.codegen.xml;

import com.palantir.javapoet.*;
import org.citygml4j.ade.generator.binding.*;
import org.citygml4j.ade.generator.model.*;
import org.citygml4j.ade.generator.report.Report;
import org.citygml4j.ade.generator.resolve.AdapterResolver;
import org.citygml4j.ade.generator.xsd.ValueTypes;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.xmlobjects.annotation.XMLElement;
import org.xmlobjects.annotation.XMLElements;
import org.xmlobjects.builder.ObjectBuildException;
import org.xmlobjects.builder.ObjectBuilder;
import org.xmlobjects.gml.adapter.base.AbstractInlinePropertyAdapter;
import org.xmlobjects.gml.adapter.base.AbstractPropertyAdapter;
import org.xmlobjects.gml.adapter.base.AbstractReferenceAdapter;
import org.xmlobjects.gml.adapter.feature.AbstractFeaturePropertyAdapter;
import org.xmlobjects.gml.model.common.GenericElement;
import org.xmlobjects.serializer.ObjectSerializeException;
import org.xmlobjects.serializer.ObjectSerializer;
import org.xmlobjects.stream.XMLReadException;
import org.xmlobjects.stream.XMLReader;
import org.xmlobjects.stream.XMLWriteException;
import org.xmlobjects.stream.XMLWriter;
import org.xmlobjects.util.composite.CompositeObjectAdapter;
import org.xmlobjects.xml.Attributes;
import org.xmlobjects.xml.Element;
import org.xmlobjects.xml.Namespaces;
import org.xmlobjects.xml.TextContent;

import javax.lang.model.element.Modifier;
import javax.xml.namespace.QName;
import java.lang.reflect.Method;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.*;
import java.util.stream.Collectors;

class AdapterGenerator {
    private static final Set<String> RESERVED = Set.of("object", "name", "attributes", "reader", "namespaces",
            "writer");

    private final XMLNames names;
    private final AdapterResolver resolver;
    private final ClassLoader classLoader;
    private final Report report;
    private final Map<ClassName, BoundEnum> enums = new HashMap<>();
    private final Set<String> hookNamespaces = new HashSet<>();

    private enum BaseKind {
        ADE,
        GENERIC,
        COMPOSITE,
        INTERFACES
    }

    private final Logger logger = LoggerFactory.getLogger(AdapterGenerator.class);

    private record Base(BaseKind kind, ClassName adapter) {
        boolean hasSuper() {
            return kind != BaseKind.INTERFACES;
        }
    }

    private sealed interface Codec {
    }

    private record Text(SimpleType type, boolean listContent) implements Codec {
    }

    private record EnumValue(ClassName enumClass) implements Codec {
    }

    private record DoubleList(ClassName modelClass) implements Codec {
    }

    private record UsingAdapter(ClassName adapter) implements Codec {
    }

    // the uom attribute of an empty element, gml:UnitOfMeasureType
    private record UomAttribute() implements Codec {
    }

    // the whole property element, for anyType
    private record DomElement() implements Codec {
    }

    private record Property(BoundField field, QName element, Codec codec) {
    }

    AdapterGenerator(XMLNames names, AdapterResolver resolver, ClassLoader classLoader, Report report) {
        this.names = names;
        this.resolver = resolver;
        this.classLoader = classLoader;
        this.report = report;
    }

    List<JavaFile> generate(Binding binding) {
        enums.clear();
        hookNamespaces.clear();
        binding.namespaces().forEach(namespace -> namespace.types().forEach(type -> {
            if (type instanceof BoundEnum boundEnum) {
                enums.put(boundEnum.className(), boundEnum);
            } else if (type instanceof BoundClass boundClass && isHook2(boundClass)) {
                hookNamespaces.add(namespace.namespace().uri());
            }
        }));

        List<JavaFile> files = new ArrayList<>();
        for (BoundNamespace namespace : binding.namespaces()) {
            for (BoundType type : namespace.types()) {
                if (type instanceof BoundClass boundClass) {
                    String packageName = names.superAdapter(boundClass).packageName();
                    adapters(boundClass).forEach(spec -> files.add(XMLGenerator.javaFile(packageName, spec)));
                }
            }

            for (PropertyClass propertyClass : namespace.propertyClasses()) {
                files.add(XMLGenerator.javaFile(names.propertyAdapter(propertyClass.className()).packageName(),
                        propertyAdapter(propertyClass)));
            }
        }

        return files;
    }

    private List<TypeSpec> adapters(BoundClass boundClass) {
        Base base = base(boundClass);
        if (base == null) {
            return List.of();
        }

        logger.debug("{}: the adapter uses {}.", subject(boundClass.def()), base.adapter() != null ?
                base.adapter().canonicalName() : "no other adapter");

        List<Property> properties = properties(boundClass);
        ClassName modelClass = boundClass.className();
        QName element = element(boundClass.def());
        List<TypeSpec> specs = new ArrayList<>();

        if (isHook2(boundClass)) {
            // CityGML 2.0 hook elements are read into one object; without an element of its own, only the
            // hook elements are written
            TypeSpec.Builder hook = TypeSpec.classBuilder(names.adapter(boundClass))
                    .addModifiers(Modifier.PUBLIC);
            addBase(hook, base, modelClass);
            addXMLElements(hook, properties);
            hook.addMethod(createObject(modelClass));
            addReadMethod(hook, "initializeObject", boundClass, modelClass, base, properties);
            addWriteChildElements(hook, modelClass, base, properties);
            specs.add(hook.build());
        } else if (names.isGeneric(boundClass)) {
            TypeVariableName t = TypeVariableName.get("T", modelClass);
            TypeSpec.Builder generic = TypeSpec.classBuilder(names.genericAdapter(boundClass))
                    .addModifiers(Modifier.PUBLIC, Modifier.ABSTRACT)
                    .addTypeVariable(t);
            addBase(generic, base, t);
            addReadMethod(generic, "buildChildObject", boundClass, t, base, properties);
            addWriteChildElements(generic, t, base, properties);
            specs.add(generic.build());

            if (!boundClass.isAbstract()) {
                TypeSpec.Builder concrete = TypeSpec.classBuilder(names.adapter(boundClass))
                        .addModifiers(Modifier.PUBLIC)
                        .superclass(ParameterizedTypeName.get(names.genericAdapter(boundClass), modelClass));
                addXMLElement(concrete, element);
                concrete.addMethod(createObject(modelClass));
                addCreateElement(concrete, modelClass, element);
                specs.add(concrete.build());
            }
        } else {
            TypeSpec.Builder concrete = TypeSpec.classBuilder(names.adapter(boundClass))
                    .addModifiers(Modifier.PUBLIC);
            addBase(concrete, base, modelClass);
            addXMLElement(concrete, element);
            concrete.addMethod(createObject(modelClass));
            addReadMethod(concrete, "buildChildObject", boundClass, modelClass, base, properties);
            addCreateElement(concrete, modelClass, element);
            addWriteChildElements(concrete, modelClass, base, properties);
            specs.add(concrete.build());
        }

        return specs;
    }

    private Base base(BoundClass boundClass) {
        if (boundClass.adeSuperclass()) {
            BoundClass superclass = names.boundClass(boundClass.superclass());
            return superclass != null ? new Base(BaseKind.ADE, names.genericAdapter(superclass)) : null;
        }

        Class<?> coreClass = load(boundClass.superclass().reflectionName());
        if (coreClass == null) {
            report.error(subject(boundClass.def()), "The class " + boundClass.superclass().reflectionName() +
                    " is not available.");
            return null;
        }

        return resolver.resolve(baseElement(boundClass.def()), coreClass)
                .map(adapter -> adapter.kind() == AdapterResolver.Kind.GENERIC ?
                        new Base(BaseKind.GENERIC, ClassName.get(adapter.type())) :
                        new Base(BaseKind.COMPOSITE, ClassName.get(adapter.type())))
                .orElse(new Base(BaseKind.INTERFACES, null));
    }

    private void addBase(TypeSpec.Builder builder, Base base, TypeName type) {
        switch (base.kind()) {
            case ADE, GENERIC -> builder.superclass(ParameterizedTypeName.get(base.adapter(), type));
            case COMPOSITE -> builder.superclass(ParameterizedTypeName.get(ClassName.get(CompositeObjectAdapter.class),
                            type))
                    .addMethod(MethodSpec.constructorBuilder()
                            .addModifiers(Modifier.PUBLIC)
                            .addStatement("super($T.class)", base.adapter())
                            .build());
            case INTERFACES -> builder
                    .addSuperinterface(ParameterizedTypeName.get(ClassName.get(ObjectBuilder.class), type))
                    .addSuperinterface(ParameterizedTypeName.get(ClassName.get(ObjectSerializer.class), type));
        }
    }

    private void addXMLElement(TypeSpec.Builder builder, QName element) {
        if (element != null) {
            builder.addAnnotation(AnnotationSpec.builder(XMLElement.class)
                    .addMember("name", "$S", element.getLocalPart())
                    .addMember("namespaceURI", namespace(element.getNamespaceURI()))
                    .build());
        }
    }

    private void addXMLElements(TypeSpec.Builder builder, List<Property> properties) {
        AnnotationSpec.Builder elements = AnnotationSpec.builder(XMLElements.class);
        for (Property property : properties) {
            elements.addMember("value", "$L", AnnotationSpec.builder(XMLElement.class)
                    .addMember("name", "$S", property.element().getLocalPart())
                    .addMember("namespaceURI", namespace(property.element().getNamespaceURI()))
                    .build());
        }

        builder.addAnnotation(elements.build());
    }

    private MethodSpec createObject(ClassName modelClass) {
        return MethodSpec.methodBuilder("createObject")
                .addAnnotation(Override.class)
                .addModifiers(Modifier.PUBLIC)
                .returns(modelClass)
                .addParameter(QName.class, "name")
                .addParameter(Object.class, "parent")
                .addException(ObjectBuildException.class)
                .addStatement("return new $T()", modelClass)
                .build();
    }

    private void addCreateElement(TypeSpec.Builder builder, ClassName modelClass, QName element) {
        if (element != null) {
            builder.addMethod(MethodSpec.methodBuilder("createElement")
                    .addAnnotation(Override.class)
                    .addModifiers(Modifier.PUBLIC)
                    .returns(Element.class)
                    .addParameter(modelClass, "object")
                    .addParameter(Namespaces.class, "namespaces")
                    .addException(ObjectSerializeException.class)
                    .addStatement("return $T.of($L, $S)", Element.class, namespace(element.getNamespaceURI()),
                            element.getLocalPart())
                    .build());
        }
    }

    private void addReadMethod(TypeSpec.Builder builder, String methodName, BoundClass boundClass, TypeName type,
                               Base base, List<Property> properties) {
        if (properties.isEmpty()) {
            return;
        }

        String namespaceURI = properties.getFirst().element().getNamespaceURI();
        CodeBlock namespace = namespace(namespaceURI);
        CodeBlock superCall = CodeBlock.of("super.$N(object, name, attributes, reader)", methodName);
        MethodSpec.Builder method = MethodSpec.methodBuilder(methodName)
                .addAnnotation(Override.class)
                .addModifiers(Modifier.PUBLIC)
                .addParameter(type, "object")
                .addParameter(QName.class, "name")
                .addParameter(Attributes.class, "attributes")
                .addParameter(XMLReader.class, "reader")
                .addException(ObjectBuildException.class)
                .addException(XMLReadException.class);

        if (properties.size() == 1) {
            Property property = properties.getFirst();
            method.beginControlFlow("if ($L.equals(name.getNamespaceURI())\n$>$>&& $S.equals(name.getLocalPart())$<$<)",
                    namespace, property.element().getLocalPart());
            method.addStatement(read(property));
            if (base.hasSuper()) {
                method.nextControlFlow("else").addStatement(superCall);
            }

            method.endControlFlow();
        } else {
            // with an ADE superclass of the same namespace, the switch must fall through to the superclass;
            // so must it for CityGML 2.0 hook elements of the namespace, which the core adapters read
            boolean fallThrough = base.kind() == BaseKind.ADE && superHandles(boundClass, namespaceURI)
                    || base.hasSuper() && hookNamespaces.contains(namespaceURI);
            method.beginControlFlow("if ($L.equals(name.getNamespaceURI()))", namespace)
                    .beginControlFlow("switch (name.getLocalPart())");
            for (Property property : properties) {
                method.addCode("case $S:\n$>", property.element().getLocalPart())
                        .addStatement(read(property))
                        .addStatement(fallThrough ? "return" : "break")
                        .addCode("$<");
            }

            method.endControlFlow();
            if (base.hasSuper() && !fallThrough) {
                method.nextControlFlow("else").addStatement(superCall);
            }

            method.endControlFlow();
            if (fallThrough) {
                method.addCode("\n").addStatement(superCall);
            }
        }

        builder.addMethod(method.build());
    }

    private void addWriteChildElements(TypeSpec.Builder builder, TypeName type, Base base, List<Property> properties) {
        if (properties.isEmpty()) {
            return;
        }

        MethodSpec.Builder method = MethodSpec.methodBuilder("writeChildElements")
                .addAnnotation(Override.class)
                .addModifiers(Modifier.PUBLIC)
                .addParameter(type, "object")
                .addParameter(Namespaces.class, "namespaces")
                .addParameter(XMLWriter.class, "writer")
                .addException(ObjectSerializeException.class)
                .addException(XMLWriteException.class);

        boolean first = true;
        if (base.hasSuper()) {
            method.addStatement("super.writeChildElements(object, namespaces, writer)");
            first = false;
        }

        for (Property property : properties) {
            if (!first) {
                method.addCode("\n");
            }

            BoundField field = property.field();
            if (field.list() && !isListContent(property)) {
                String variable = variable(property);
                method.beginControlFlow("if (object.$N())", field.isSet())
                        .beginControlFlow("for ($T $N : object.$N())", field.type(), variable, field.getter())
                        .addStatement(write(property, CodeBlock.of("$N", variable)))
                        .endControlFlow()
                        .endControlFlow();
            } else {
                method.beginControlFlow(field.list() ? "if (object.$N())" : "if (object.$N() != null)",
                                field.list() ? field.isSet() : field.getter())
                        .addStatement(write(property, CodeBlock.of("object.$N()", field.getter())))
                        .endControlFlow();
            }

            first = false;
        }

        builder.addMethod(method.build());
    }

    private CodeBlock read(Property property) {
        BoundField field = property.field();
        boolean many = field.list() && !isListContent(property);
        return switch (property.codec()) {
            case Text text -> readText(field, text, many);
            case EnumValue(ClassName enumClass) ->
                    CodeBlock.of("reader.getTextContent().ifPresent(v -> $L)", assign(field, many,
                            CodeBlock.of("$T.fromValue(v)", enumClass)));
            case DoubleList(ClassName modelClass) ->
                    CodeBlock.of("reader.getTextContent().ifDoubleList(v -> $L)", assign(field, many,
                            CodeBlock.of("$T.fromList(v)", modelClass)));
            case UsingAdapter(ClassName adapter) ->
                    assign(field, many, CodeBlock.of("reader.getObjectUsingBuilder($T.class)", adapter));
            case UomAttribute ignored -> CodeBlock.of("attributes.getValue($S).ifPresent($L)", "uom",
                    many ?
                            CodeBlock.of("object.$N()::add", field.getter()) :
                            CodeBlock.of("object::$N", field.setter()));
            case DomElement ignored -> assign(field, many, CodeBlock.of("$T.of(reader.getDOMElement())",
                    GenericElement.class));
        };
    }

    private CodeBlock readText(BoundField field, Text text, boolean many) {
        String suffix = suffix(text.type());
        if (text.listContent()) {
            return text.type() == SimpleType.DATE ?
                    CodeBlock.of("reader.getTextContent().ifDateList(v -> object.$N(v.stream().map($T::toLocalDate)" +
                            ".collect($T.toList())))", field.setter(), OffsetDateTime.class, Collectors.class) :
                    CodeBlock.of("reader.getTextContent().if$LList(object::$N)", suffix,
                            field.setter());
        } else if (text.type() == SimpleType.DATE) {
            return CodeBlock.of("reader.getTextContent().ifDate(v -> $L)", assign(field, many,
                    CodeBlock.of("v.toLocalDate()")));
        } else {
            return CodeBlock.of("reader.getTextContent().if$L($L)", suffix.isEmpty() ? "Present" : suffix,
                    many ?
                            CodeBlock.of("object.$N()::add", field.getter()) :
                            CodeBlock.of("object::$N", field.setter()));
        }
    }

    private CodeBlock assign(BoundField field, boolean many, CodeBlock value) {
        return many ?
                CodeBlock.of("object.$N().add($L)", field.getter(), value) :
                CodeBlock.of("object.$N($L)", field.setter(), value);
    }

    private CodeBlock write(Property property, CodeBlock value) {
        CodeBlock element = CodeBlock.of("$T.of($L, $S)", Element.class,
                namespace(property.element().getNamespaceURI()), property.element().getLocalPart());
        return switch (property.codec()) {
            case Text text -> CodeBlock.of("writer.writeElement($L.addTextContent($L))", element,
                    writeText(text, value));
            case EnumValue ignored -> CodeBlock.of("writer.writeElement($L.addTextContent($L.toValue()))", element,
                    value);
            case DoubleList ignored -> CodeBlock.of("writer.writeElement($L.addTextContent($T.ofDoubleList($L" +
                    ".toList())))", element, TextContent.class, value);
            case UsingAdapter(ClassName adapter) ->
                    CodeBlock.of("writer.writeElementUsingSerializer($L, $L, $T.class, namespaces)", element, value,
                            adapter);
            case UomAttribute ignored -> CodeBlock.of("writer.writeElement($L.addAttribute($S, $L))", element, "uom",
                    value);
            case DomElement ignored -> CodeBlock.of("writer.writeDOMElement($L.getContent())", value);
        };
    }

    private CodeBlock writeText(Text text, CodeBlock value) {
        String suffix = suffix(text.type());
        if (text.listContent()) {
            return text.type() == SimpleType.DATE ?
                    CodeBlock.of("$T.ofDateList($L.stream().map(v -> $T.of(v, $T.MIN, $T.UTC)).toList())",
                            TextContent.class, value, OffsetDateTime.class, LocalTime.class, ZoneOffset.class) :
                    CodeBlock.of("$T.of$LList($L)", TextContent.class, suffix, value);
        } else if (text.type() == SimpleType.DATE) {
            return CodeBlock.of("$T.ofDate($T.of($L, $T.MIN, $T.UTC))", TextContent.class, OffsetDateTime.class,
                    value, LocalTime.class, ZoneOffset.class);
        } else if (suffix.isEmpty()) {
            return value;
        } else {
            return CodeBlock.of("$T.of$L($L)", TextContent.class, suffix, value);
        }
    }

    private String suffix(SimpleType type) {
        return switch (type) {
            case STRING, URI -> "";
            case BOOLEAN -> "Boolean";
            case INTEGER -> "Integer";
            case DOUBLE -> "Double";
            case DATE -> "Date";
            case DATE_TIME -> "DateTime";
            case TIME -> "Time";
            case DURATION -> "Duration";
            case G_YEAR -> "GYear";
            case G_YEAR_MONTH -> "GYearMonth";
            case G_MONTH_DAY -> "GMonthDay";
            case G_MONTH -> "GMonth";
            case G_DAY -> "GDay";
        };
    }

    private String variable(Property property) {
        BoundField field = property.field();
        String name;
        if (property.codec() instanceof UsingAdapter && field.def().association() != Association.NONE) {
            name = field.def().association() == Association.BY_REFERENCE ? "reference" : "property";
        } else {
            name = JavaNames.fieldName(field.def().name(), false);
        }

        return RESERVED.contains(name) ? name + "Value" : name;
    }

    private boolean isListContent(Property property) {
        return property.codec() instanceof Text text && text.listContent();
    }

    private List<Property> properties(BoundClass boundClass) {
        List<Property> properties = new ArrayList<>();
        String namespaceURI = null;
        for (BoundField field : boundClass.fields()) {
            String subject = subject(boundClass.def()) + "/" + field.def().name();
            QName element = element(field.def());
            if (element == null) {
                report.error(subject, "The property has no XML element name.");
                continue;
            }

            if (namespaceURI == null) {
                namespaceURI = element.getNamespaceURI();
            } else if (!namespaceURI.equals(element.getNamespaceURI())) {
                report.error(subject, "The properties of a type must share one namespace.");
                continue;
            }

            Codec codec = codec(field, subject);
            if (codec != null) {
                properties.add(new Property(field, element, codec));
            }
        }

        return properties;
    }

    private Codec codec(BoundField field, String subject) {
        PropertyDef def = field.def();
        switch (def.value()) {
            case ValueRef.Simple simple -> {
                return ValueTypes.isUnitOfMeasure(propertyType(def)) ?
                        new UomAttribute() :
                        new Text(simple.type(), simple.list());
            }
            case ValueRef.ADE ignored -> {
                ClassName type = (ClassName) field.type();
                if (def.association() != Association.NONE) {
                    return new UsingAdapter(names.propertyAdapter(type));
                } else if (enums.containsKey(type)) {
                    return new EnumValue(type);
                }

                BoundClass target = names.boundClass(type);
                ClassName adapter = target != null ? names.adapter(target) : null;
                if (adapter == null) {
                    report.error(subject, "The property holds the abstract type " + type.simpleName() +
                            " directly, which cannot be read.");
                    return null;
                }

                return new UsingAdapter(adapter);
            }
            case ValueRef.Library ignored -> {
                return libraryCodec(field, subject);
            }
            case ValueRef.Core ignored -> {
                // a property class generated for a library class
                if (field.type() instanceof ClassName type && names.isPropertyClass(type)) {
                    return new UsingAdapter(names.propertyAdapter(type));
                }

                return libraryCodec(field, subject);
            }
        }
    }

    private Codec libraryCodec(BoundField field, String subject) {
        ClassName className = field.type() instanceof ParameterizedTypeName parameterized ?
                parameterized.rawType() :
                (ClassName) field.type();
        Class<?> type = load(className.reflectionName());
        if (type == null) {
            report.error(subject, "The class " + className.reflectionName() + " is not available.");
            return null;
        }

        if (type == GenericElement.class) {
            return new DomElement();
        } else if (type.isEnum()) {
            return new EnumValue(className);
        }

        Optional<Class<?>> adapter = resolver.resolveConcrete(propertyType(field.def()), type);
        if (adapter.isPresent()) {
            return new UsingAdapter(ClassName.get(adapter.get()));
        } else if (isDoubleList(type)) {
            return new DoubleList(className);
        }

        report.error(subject, "No adapter found for " + type.getName() + ".");
        return null;
    }

    private boolean isDoubleList(Class<?> type) {
        try {
            Method fromList = type.getMethod("fromList", List.class);
            Method toList = type.getMethod("toList");
            return java.lang.reflect.Modifier.isStatic(fromList.getModifiers()) && fromList.getReturnType() == type
                    && List.class.isAssignableFrom(toList.getReturnType());
        } catch (NoSuchMethodException e) {
            return false;
        }
    }

    // true if an ADE superclass reads elements of the namespace itself
    private boolean superHandles(BoundClass boundClass, String namespaceURI) {
        for (BoundClass current = names.boundClass(boundClass.superclass()); current != null;
             current = current.adeSuperclass() ? names.boundClass(current.superclass()) : null) {
            for (BoundField field : current.fields()) {
                QName element = element(field.def());
                if (element != null && namespaceURI.equals(element.getNamespaceURI())) {
                    return true;
                }
            }
        }

        return false;
    }

    private TypeSpec propertyAdapter(PropertyClass propertyClass) {
        Class<?> base = switch (propertyClass.association()) {
            case FEATURE -> AbstractFeaturePropertyAdapter.class;
            case BY_VALUE_OR_REFERENCE -> AbstractPropertyAdapter.class;
            case INLINE -> AbstractInlinePropertyAdapter.class;
            case BY_REFERENCE -> AbstractReferenceAdapter.class;
            case NONE -> throw new IllegalArgumentException("A property class needs an association.");
        };

        return TypeSpec.classBuilder(names.propertyAdapter(propertyClass.className()))
                .addModifiers(Modifier.PUBLIC)
                .superclass(ParameterizedTypeName.get(ClassName.get(base), propertyClass.className()))
                .addMethod(createObject(propertyClass.className()))
                .build();
    }

    private CodeBlock namespace(String namespaceURI) {
        XMLNames.Module module = names.module(namespaceURI);
        return module != null ?
                CodeBlock.of("$T.$N", module.className(), module.constant()) :
                CodeBlock.of("$S", namespaceURI);
    }

    private boolean isHook2(BoundClass boundClass) {
        return boundClass.def() instanceof HookType && element(boundClass.def()) == null;
    }

    private QName baseElement(TypeDef typeDef) {
        for (TypeEncoding encoding : typeDef.encodings()) {
            if (encoding instanceof TypeEncoding.XML xml && xml.baseElement() != null) {
                return xml.baseElement();
            }
        }

        return null;
    }

    private QName element(TypeDef typeDef) {
        for (TypeEncoding encoding : typeDef.encodings()) {
            if (encoding instanceof TypeEncoding.XML xml && xml.element() != null) {
                return xml.element();
            }
        }

        return null;
    }

    private QName propertyType(PropertyDef property) {
        for (PropertyEncoding encoding : property.encodings()) {
            if (encoding instanceof PropertyEncoding.XML xml && xml.type() != null) {
                return xml.type();
            }
        }

        return null;
    }

    private QName element(PropertyDef property) {
        for (PropertyEncoding encoding : property.encodings()) {
            if (encoding instanceof PropertyEncoding.XML xml && xml.element() != null) {
                return xml.element();
            }
        }

        return null;
    }

    private String subject(TypeDef typeDef) {
        for (TypeEncoding encoding : typeDef.encodings()) {
            if (encoding instanceof TypeEncoding.XML xml && xml.type() != null) {
                XMLNames.Module module = names.module(xml.type().getNamespaceURI());
                String prefix = module != null ? module.namespace().namespace().prefix() : null;
                return prefix != null ? prefix + ":" + xml.type().getLocalPart() : xml.type().toString();
            }
        }

        return typeDef.name();
    }

    private Class<?> load(String className) {
        try {
            return Class.forName(className, false, classLoader);
        } catch (ClassNotFoundException e) {
            return null;
        }
    }
}
