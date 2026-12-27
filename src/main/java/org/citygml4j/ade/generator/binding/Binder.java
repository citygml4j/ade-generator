/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.binding;

import com.palantir.javapoet.*;
import org.citygml4j.ade.generator.config.Mapping;
import org.citygml4j.ade.generator.model.*;
import org.citygml4j.ade.generator.report.Report;
import org.citygml4j.ade.generator.resolve.SupertypeResolver;
import org.citygml4j.ade.generator.resolve.XMLObjectsSupertypeResolver;
import org.citygml4j.core.model.CityGMLVersion;
import org.citygml4j.core.model.ade.ADEObject;
import org.citygml4j.core.model.common.TopLevelFeature;
import org.citygml4j.core.model.core.*;
import org.citygml4j.core.model.generics.GenericThematicSurface;
import org.citygml4j.core.util.CityGMLPatterns;
import org.citygml4j.core.visitor.ObjectVisitor;
import org.citygml4j.xml.CityGMLContext;
import org.citygml4j.xml.CityGMLContextException;
import org.citygml4j.xml.module.Module;
import org.citygml4j.xml.module.citygml.CityGMLModules;
import org.xmlobjects.gml.model.base.Reference;
import org.xmlobjects.gml.model.basictypes.Code;
import org.xmlobjects.gml.model.geometry.GeometryProperty;
import org.xmlobjects.model.Child;

import javax.lang.model.SourceVersion;
import javax.xml.datatype.Duration;
import javax.xml.namespace.QName;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.*;
import java.util.regex.Matcher;

public class Binder {
    private static final String GML_PACKAGE = "org.xmlobjects.gml.";
    private static final List<Association> ASSOCIATION_PREFERENCE = List.of(
            Association.FEATURE, Association.BY_VALUE_OR_REFERENCE, Association.INLINE);

    private final String basePackage;
    private final Mapping mapping;
    private final ClassLoader classLoader;
    private final Report report;

    private final Map<ADERef, TypeDef> typeDefs = new HashMap<>();
    private final Map<String, Map<ClassName, PropertyClass>> libraryPropertyClasses = new HashMap<>();
    private final Map<ADERef, ClassName> classNames = new HashMap<>();
    private final Map<String, String> packages = new HashMap<>();
    private final Map<String, String> prefixes = new HashMap<>();
    private final Map<ADERef, Map<Association, ClassName>> propertyClasses = new HashMap<>();
    private final Set<String> usedMappings = new HashSet<>();
    private CityGMLVersion version;
    private SupertypeResolver<QName> coreResolver;

    public Binder(String basePackage, Mapping mapping, ClassLoader classLoader, Report report) {
        this.basePackage = Objects.requireNonNull(basePackage, "The base package must not be null.");
        this.mapping = Objects.requireNonNull(mapping, "The mapping must not be null.");
        this.classLoader = Objects.requireNonNull(classLoader, "The class loader must not be null.");
        this.report = Objects.requireNonNull(report, "The report must not be null.");
    }

    public Binding bind(ADEModel model) {
        typeDefs.clear();
        classNames.clear();
        packages.clear();
        prefixes.clear();
        propertyClasses.clear();
        libraryPropertyClasses.clear();
        usedMappings.clear();
        version = model.cityGMLVersion();

        model = applyMapping(model);
        assignPackages(model);
        for (ADENamespace namespace : model.namespaces()) {
            String packageName = packages.get(namespace.uri());
            for (TypeDef typeDef : namespace.types()) {
                ADERef ref = new ADERef(namespace.uri(), typeDef.name());
                typeDefs.put(ref, typeDef);
                classNames.put(ref, ClassName.get(packageName + ".model", JavaNames.className(typeDef.name())));
            }
        }

        collectPropertyClasses(model);

        List<BoundNamespace> namespaces = new ArrayList<>();
        for (ADENamespace namespace : model.namespaces()) {
            List<BoundType> types = new ArrayList<>();
            for (TypeDef typeDef : namespace.types()) {
                BoundType type = bind(namespace, typeDef);
                if (type != null) {
                    types.add(type);
                }
            }

            List<PropertyClass> properties = new ArrayList<>();
            for (TypeDef typeDef : namespace.types()) {
                ADERef ref = new ADERef(namespace.uri(), typeDef.name());
                propertyClasses.getOrDefault(ref, Map.of()).forEach((association, className) ->
                        properties.add(new PropertyClass(className, classNames.get(ref), association)));
            }

            properties.addAll(libraryPropertyClasses.getOrDefault(namespace.uri(), Map.of()).values());
            checkClassNames(namespace, types, properties);
            namespaces.add(new BoundNamespace(namespace, packages.get(namespace.uri()), types,
                    properties));
        }

        mapping.properties().keySet().stream()
                .filter(key -> !usedMappings.contains(key))
                .sorted()
                .forEach(key -> report.error(key, "The configuration file entry matches no property of the schema."));
        mapping.types().keySet().stream()
                .filter(key -> !usedMappings.contains(key))
                .sorted()
                .forEach(key -> report.error(key, "The configuration file entry matches no type of the schema."));

        return new Binding(model, namespaces);
    }

    private void assignPackages(ADEModel model) {
        boolean single = model.namespaces().size() == 1;
        Map<String, String> owners = new HashMap<>();
        for (ADENamespace namespace : model.namespaces()) {
            Mapping.NamespaceMapping namespaceMapping = mapping.namespaces().get(namespace.uri());
            String packageName = namespaceMapping != null ? namespaceMapping.packageName() : null;
            if (namespace.types().isEmpty()) {
                if (packageName != null) {
                    report.warning(namespace.uri(), "The package " + packageName + " from the configuration file is " +
                            "not used, because the namespace has no content.");
                }

                packages.put(namespace.uri(), basePackage);
                continue;
            }

            if (packageName != null && !SourceVersion.isName(packageName)) {
                report.error(namespace.uri(), "The package " + packageName + " from the configuration file is not a " +
                        "valid Java package name.");
                packageName = null;
            }

            if (packageName == null) {
                packageName = single ? basePackage : basePackage + "." + packageSegment(namespace);
            }

            // packages that only differ in case are the same folder on some file systems
            String owner = owners.putIfAbsent(packageName.toLowerCase(Locale.ROOT), namespace.uri());
            if (owner != null) {
                report.error(namespace.uri(), "The Java package " + packageName + " is already used for the namespace " +
                        owner + ". Set another one with \"package\" in the configuration file.");
            }

            packages.put(namespace.uri(), packageName);
        }
    }

    private String packageSegment(ADENamespace namespace) {
        if (namespace.prefix() == null) {
            report.error(namespace.uri(), "A namespace prefix is needed for the Java package name. Set one with " +
                    "\"namespaces\" in the configuration file.");
            return "ns" + Integer.toHexString(namespace.uri().hashCode());
        }

        return JavaNames.identifier(namespace.prefix()).toLowerCase(Locale.ROOT);
    }

    private ADEModel applyMapping(ADEModel model) {
        Set<String> uris = new HashSet<>();
        long withTypes = model.namespaces().stream().filter(namespace -> !namespace.types().isEmpty()).count();
        List<ADENamespace> namespaces = new ArrayList<>();
        for (ADENamespace namespace : model.namespaces()) {
            uris.add(namespace.uri());
            String prefix = namespace.prefix();
            Mapping.NamespaceMapping namespaceMapping = mapping.namespaces().get(namespace.uri());
            if (namespaceMapping != null && namespaceMapping.prefix() != null) {
                if (namespaceMapping.prefix().matches("[A-Za-z_][A-Za-z0-9._-]*")) {
                    prefix = namespaceMapping.prefix();
                } else {
                    report.error(namespace.uri(), "The prefix " + namespaceMapping.prefix() + " from the configuration " +
                            "file is not valid.");
                }
            } else if (prefix == null && withTypes == 1 && !namespace.types().isEmpty()) {
                prefix = model.className().toLowerCase(Locale.ROOT);
                report.warning(namespace.uri(), "The schema declares no prefix for its target namespace. Using " +
                        prefix + "; set another one with \"namespaces\" in the configuration file.");
            }

            prefixes.put(namespace.uri(), prefix);
            namespaces.add(new ADENamespace(namespace.uri(), prefix, namespace.source(), namespace.types()));
        }

        mapping.namespaces().keySet().stream()
                .filter(uri -> !uris.contains(uri))
                .sorted()
                .forEach(uri -> report.error(uri, "The configuration file entry matches no namespace of the schema."));

        List<ADENamespace> mapped = new ArrayList<>();
        for (ADENamespace namespace : namespaces) {
            List<TypeDef> types = new ArrayList<>();
            for (TypeDef typeDef : namespace.types()) {
                types.add(typeDef instanceof HookType hookType ? applyMaxOccurs(hookType) : typeDef);
                if (!(typeDef instanceof HookType)) {
                    for (PropertyDef property : properties(typeDef)) {
                        String key = mappingKey(typeDef, property);
                        Mapping.PropertyMapping propertyMapping = key != null ? mapping.properties().get(key) : null;
                        if (propertyMapping != null && propertyMapping.maxOccurs() != null) {
                            report.error(key, "maxOccurs in the configuration file is only " +
                                    "allowed for hook properties; the schema declares the multiplicity of this " +
                                    "property.");
                        }
                    }
                }
            }

            mapped.add(new ADENamespace(namespace.uri(), namespace.prefix(), namespace.source(), types));
        }

        return new ADEModel(model.name(), model.className(), model.version(), model.cityGMLVersion(), mapped,
                model.schemaFiles());
    }

    private HookType applyMaxOccurs(HookType hookType) {
        List<PropertyDef> properties = new ArrayList<>();
        for (PropertyDef property : hookType.properties()) {
            String key = mappingKey(hookType, property);
            Mapping.PropertyMapping propertyMapping = key != null ? mapping.properties().get(key) : null;
            Integer maxOccurs = propertyMapping != null ? propertyMapping.maxOccurs() : null;
            if (maxOccurs != null) {
                int min = property.multiplicity().min();
                if (maxOccurs < 1 || maxOccurs < min) {
                    report.error(key, "The maxOccurs " + maxOccurs + " from the configuration file is not valid for " +
                            "minOccurs " + min + ".");
                } else {
                    property = new PropertyDef(property.name(), new Multiplicity(min, maxOccurs), property.value(),
                            property.association(), property.choice(), property.lod(), property.encodings());
                }
            }

            properties.add(property);
        }

        return new HookType(hookType.name(), hookType.isAbstract(), hookType.supertype(), properties,
                hookType.encodings());
    }

    private void collectPropertyClasses(ADEModel model) {
        Map<ADERef, Set<Association>> used = new LinkedHashMap<>();
        for (ADENamespace namespace : model.namespaces()) {
            for (TypeDef typeDef : namespace.types()) {
                for (PropertyDef property : properties(typeDef)) {
                    if (property.value() instanceof ValueRef.ADE(ADERef target)
                            && property.association() != Association.NONE) {
                        used.computeIfAbsent(target, k -> EnumSet.noneOf(Association.class))
                                .add(property.association());
                    }
                }
            }
        }

        used.forEach((target, associations) -> {
            ClassName targetName = classNames.get(target);
            if (targetName == null) {
                return;
            }

            Map<Association, ClassName> names = new EnumMap<>(Association.class);
            if (associations.contains(Association.BY_REFERENCE)) {
                names.put(Association.BY_REFERENCE, ClassName.get(targetName.packageName(),
                        targetName.simpleName() + "Reference"));
            }

            boolean first = true;
            for (Association association : ASSOCIATION_PREFERENCE) {
                if (associations.contains(association)) {
                    String suffix = first ? "Property" : suffix(association) + "Property";
                    names.put(association, ClassName.get(targetName.packageName(),
                            targetName.simpleName() + suffix));
                    if (!first) {
                        report.warning(name(target), "The type is used with several kinds of property. The " +
                                association + " property class is named " + targetName.simpleName() + suffix +
                                ".");
                    }

                    first = false;
                }
            }

            propertyClasses.put(target, names);
        });
    }

    private String suffix(Association association) {
        return switch (association) {
            case FEATURE -> "Feature";
            case BY_VALUE_OR_REFERENCE -> "Reference";
            case INLINE -> "Inline";
            case BY_REFERENCE, NONE -> "";
        };
    }

    private BoundType bind(ADENamespace namespace, TypeDef typeDef) {
        ADERef ref = new ADERef(namespace.uri(), typeDef.name());
        ClassName className = classNames.get(ref);
        String key = typeSubject(typeDef);
        Mapping.TypeMapping typeMapping = mapping.types().get(key);
        if (typeMapping != null) {
            usedMappings.add(key);
            if (!(typeDef instanceof ObjectType)) {
                if (typeMapping.boundaries() != null) {
                    report.error(key, "boundaries in the configuration file is only allowed for space types.");
                }

                if (typeMapping.topLevel() != null) {
                    report.error(key, "topLevel in the configuration file is only allowed for feature types.");
                }
            }
        }

        return switch (typeDef) {
            case EnumType enumType -> bindEnum(enumType, className);
            case ObjectType objectType -> bindObject(namespace, objectType, className);
            case HookType hookType -> bindHook(namespace, hookType, className);
        };
    }

    private BoundEnum bindEnum(EnumType enumType, ClassName className) {
        List<BoundEnum.Constant> constants = new ArrayList<>();
        Set<String> names = new HashSet<>();
        for (String value : enumType.values()) {
            String name = JavaNames.enumConstant(value);
            if (!names.add(name)) {
                report.error(typeSubject(enumType), "The enumeration values give the constant " + name +
                        " more than once.");
            }

            constants.add(new BoundEnum.Constant(name, value));
        }

        return new BoundEnum(enumType, className, constants);
    }

    private BoundClass bindObject(ADENamespace namespace, ObjectType objectType, ClassName className) {
        String subject = typeSubject(objectType);
        ClassName superclass;
        boolean adeSuperclass;
        if (objectType.supertype() instanceof ADERef ref) {
            superclass = classNames.get(ref);
            adeSuperclass = true;
            if (superclass == null) {
                report.error(subject, "The ADE supertype " + name(ref) + " is not part of the schema.");
                return null;
            }
        } else if (objectType.supertype() instanceof CoreRef ref) {
            superclass = className(ref.className(), subject);
            adeSuperclass = false;
            if (superclass == null) {
                return null;
            }
        } else {
            // already reported by the front end
            return null;
        }

        Class<?> coreClass = coreClass(objectType);
        if (coreClass == null) {
            return null;
        }

        List<ClassName> interfaces = new ArrayList<>();
        boolean classifier = isStandardObjectClassifier(objectType, coreClass, subject);
        if (classifier) {
            interfaces.add(ClassName.get(StandardObjectClassifier.class));
        }

        if (!adeSuperclass) {
            interfaces.add(ClassName.get(ADEObject.class));
        }

        if (addsTopLevel(objectType, coreClass, subject)) {
            interfaces.add(ClassName.get(TopLevelFeature.class));
        }

        List<BoundField> fields = bindFields(namespace, objectType, objectType.properties(), coreClass,
                inheritedFieldNames(objectType), classifier, subject);

        return new BoundClass(objectType, className, superclass, adeSuperclass, objectType.isAbstract(),
                interfaces, fields, !adeSuperclass && overridesAccept(coreClass),
                adeSuperclass ? List.of() : stubs(coreClass, subject),
                groupNames(objectType, fields, coreClass, subject),
                boundaries(coreClass, !adeSuperclass && leavesBoundariesOpen(coreClass), subject));
    }

    private boolean addsTopLevel(ObjectType objectType, Class<?> coreClass, String subject) {
        Mapping.TypeMapping typeMapping = mapping.types().get(subject);
        Boolean setting = typeMapping != null ? typeMapping.topLevel() : null;
        if (setting != null && !AbstractFeature.class.isAssignableFrom(coreClass)) {
            report.error(subject, "topLevel in the configuration file is only allowed for feature types.");
            return false;
        }

        boolean inherited = TopLevelFeature.class.isAssignableFrom(coreClass) || hasTopLevelSupertype(objectType);
        if (inherited && Boolean.FALSE.equals(setting)) {
            report.error(subject, "topLevel in the configuration file cannot be false because the superclass is " +
                    "a top-level feature.");
        }

        return !inherited && AbstractFeature.class.isAssignableFrom(coreClass) && isTopLevel(objectType);
    }

    private boolean isTopLevel(ObjectType objectType) {
        Mapping.TypeMapping typeMapping = mapping.types().get(typeSubject(objectType));
        return typeMapping != null && typeMapping.topLevel() != null ? typeMapping.topLevel() : objectType.topLevel();
    }

    private boolean hasTopLevelSupertype(ObjectType objectType) {
        Set<ADERef> visited = new HashSet<>();
        SuperRef supertype = objectType.supertype();
        while (supertype instanceof ADERef ref && visited.add(ref)
                && typeDefs.get(ref) instanceof ObjectType superType) {
            if (isTopLevel(superType)) {
                return true;
            }

            supertype = superType.supertype();
        }

        return false;
    }

    private BoundClass bindHook(ADENamespace namespace, HookType hookType, ClassName className) {
        String subject = typeSubject(hookType);
        boolean adeSuperclass = hookType.supertype() instanceof ADERef;
        ClassName superclass = switch (hookType.supertype()) {
            case ADERef ref -> classNames.get(ref);
            case CoreRef ref -> className(ref.className(), subject);
            // already reported by the front end
            case null -> null;
        };

        Class<?> coreClass = superclass != null ? coreClass(hookType) : null;
        if (coreClass == null) {
            return null;
        }

        List<BoundField> fields = bindFields(namespace, hookType, hookType.properties(), coreClass,
                inheritedFieldNames(hookType), false, subject);

        return new BoundClass(hookType, className, superclass, adeSuperclass, hookType.isAbstract(), List.of(),
                fields, !adeSuperclass && overridesAccept(coreClass),
                adeSuperclass ? List.of() : stubs(coreClass, subject),
                groupNames(hookType, fields, coreClass, subject), null);
    }

    private List<BoundField> bindFields(ADENamespace namespace, TypeDef typeDef, List<PropertyDef> properties,
                                        Class<?> coreClass, Set<String> inherited, boolean classifier,
                                        String subject) {
        List<BoundField> fields = new ArrayList<>();
        Set<String> names = new HashSet<>(inherited);
        for (PropertyDef property : properties) {
            String key = typeDef instanceof HookType && type(typeDef) == null ? mappingKey(typeDef, property) : null;
            String propertySubject = key != null ? key : subject + "/" + elementName(property);
            BoundField field = bindField(namespace, typeDef, property, classifier, propertySubject);
            if (field == null) {
                continue;
            }

            if (!names.add(field.name())) {
                report.error(propertySubject, "The Java field name " + field.name() + " is used more than once " +
                        "in the class or its ADE superclasses.");
            }

            checkInheritedGetter(field, coreClass, propertySubject);
            fields.add(field);
        }

        return fields;
    }

    private BoundField bindField(ADENamespace namespace, TypeDef typeDef, PropertyDef property,
                                 boolean classifier, String subject) {
        boolean list = property.multiplicity().isMany();
        String name = fieldName(typeDef, property, subject);

        TypeName type;
        boolean child;
        Class<?> javaClass = null;
        switch (property.value()) {
            case ValueRef.Simple simple -> {
                if (simple.list() && list) {
                    report.error(subject, "Repeated list values are not supported.");
                    return null;
                }

                type = simpleType(simple.type());
                if (simple.list()) {
                    list = true;
                }

                child = false;
            }
            case ValueRef.Library library -> {
                javaClass = load(library.className());
                if (javaClass == null) {
                    report.error(subject, "The class " + library.className() + " is not available.");
                    return null;
                }

                type = typeName(javaClass);
                child = Child.class.isAssignableFrom(javaClass);
            }
            case ValueRef.ADE(ADERef target) -> {
                TypeDef targetDef = typeDefs.get(target);
                if (targetDef == null) {
                    report.error(subject, "The ADE type " + name(target) + " is not part of the schema.");
                    return null;
                }

                if (property.association() == Association.NONE) {
                    type = classNames.get(target);
                    child = !(targetDef instanceof EnumType);
                } else {
                    type = propertyClasses.get(target).get(property.association());
                    child = true;
                }
            }
            case ValueRef.Core(CoreRef target) -> {
                javaClass = switch (property.association()) {
                    case NONE -> load(target.className());
                    case BY_REFERENCE -> referenceClass(target.className(), subject);
                    default -> propertyClass(target.className());
                };

                if (javaClass != null) {
                    type = typeName(javaClass);
                    child = Child.class.isAssignableFrom(javaClass);
                } else if (property.association() != Association.NONE && load(target.className()) != null) {
                    type = libraryPropertyClass(namespace, load(target.className()), property.association(), subject);
                    child = true;
                } else {
                    report.error(subject, "The class " + target.className() + " is not available.");
                    return null;
                }
            }
        }

        boolean overrides = classifier && isClassifierProperty(property);
        return new BoundField(property, name, type, list, child, lod(namespace, typeDef, property, javaClass, subject),
                overrides);
    }

    private String fieldName(TypeDef typeDef, PropertyDef property, String subject) {
        Mapping.PropertyMapping propertyMapping = propertyMapping(typeDef, property);
        if (propertyMapping != null && propertyMapping.name() != null) {
            if (SourceVersion.isName(propertyMapping.name())) {
                return propertyMapping.name();
            } else if (subject != null) {
                report.error(subject, "The field name " + propertyMapping.name() + " from the configuration file is not " +
                        "a valid Java name.");
            }
        }

        return JavaNames.fieldName(property.name(), property.multiplicity().isMany());
    }

    private Mapping.PropertyMapping propertyMapping(TypeDef typeDef, PropertyDef property) {
        String key = mappingKey(typeDef, property);
        Mapping.PropertyMapping propertyMapping = key != null ? mapping.properties().get(key) : null;
        if (propertyMapping != null) {
            usedMappings.add(key);
        }

        return propertyMapping;
    }

    private Integer lod(ADENamespace namespace, TypeDef typeDef, PropertyDef property, Class<?> javaClass,
                        String subject) {
        boolean geometry = javaClass != null && (GeometryProperty.class.isAssignableFrom(javaClass)
                || ImplicitGeometryProperty.class.isAssignableFrom(javaClass));

        Mapping.PropertyMapping propertyMapping = propertyMapping(typeDef, property);
        if (propertyMapping != null) {
            if (propertyMapping.lod() != null) {
                if (geometry) {
                    return propertyMapping.lod();
                }

                report.warning(subject, "The LoD from the configuration file is ignored because the property is not " +
                        "a geometry property.");
            }
        }

        if (!geometry) {
            return null;
        } else if (property.lod() != null) {
            return property.lod();
        }

        String elementName = elementName(property);
        Matcher matcher = CityGMLPatterns.LOD_FROM_PROPERTY_NAME.matcher(elementName);
        return matcher.matches() ? Integer.valueOf(matcher.group(1)) : null;
    }

    // <prefix>:<TypeName>/<element>, or <prefix>:<element> for a CityGML 2.0 hook element, which has no type
    private String mappingKey(TypeDef typeDef, PropertyDef property) {
        if (typeDef instanceof HookType && type(typeDef) == null) {
            QName element = property.encodings().stream()
                    .filter(PropertyEncoding.XML.class::isInstance)
                    .map(encoding -> ((PropertyEncoding.XML) encoding).element())
                    .findFirst()
                    .orElse(null);
            String prefix = element != null ? prefixes.get(element.getNamespaceURI()) : null;
            return prefix != null ? prefix + ":" + element.getLocalPart() : null;
        }

        QName type = type(typeDef);
        String prefix = type != null ? prefixes.get(type.getNamespaceURI()) : null;
        return prefix != null ? prefix + ":" + type.getLocalPart() + "/" + elementName(property) : null;
    }

    private QName type(TypeDef typeDef) {
        return typeDef.encodings().stream()
                .filter(TypeEncoding.XML.class::isInstance)
                .map(encoding -> ((TypeEncoding.XML) encoding).type())
                .filter(Objects::nonNull)
                .findFirst()
                .orElse(null);
    }

    private boolean isStandardObjectClassifier(ObjectType objectType, Class<?> coreClass, String subject) {
        Map<String, PropertyDef> properties = new HashMap<>();
        objectType.properties().forEach(property -> properties.put(property.name(), property));

        PropertyDef classifier = properties.get("class");
        PropertyDef function = properties.get("function");
        PropertyDef usage = properties.get("usage");
        if (classifier == null || function == null || usage == null
                || !isCode(classifier) || !isCode(function) || !isCode(usage)
                || classifier.multiplicity().isMany()
                || !function.multiplicity().isMany()
                || !usage.multiplicity().isMany()) {
            return false;
        } else if (StandardObjectClassifier.class.isAssignableFrom(coreClass)) {
            report.warning(subject, "The class, function and usage properties duplicate those inherited from " +
                    coreClass.getName() + ".");
            return false;
        } else if (objectType.supertype() instanceof ADERef ref && implementsClassifier(ref)) {
            return false;
        }

        return true;
    }

    private boolean implementsClassifier(ADERef ref) {
        for (TypeDef typeDef = typeDefs.get(ref); typeDef instanceof ObjectType objectType;
             typeDef = objectType.supertype() instanceof ADERef superRef ? typeDefs.get(superRef) : null) {
            Set<String> names = new HashSet<>();
            objectType.properties().forEach(property -> names.add(property.name()));
            if (names.containsAll(List.of("class", "function", "usage"))) {
                return true;
            }
        }

        return false;
    }

    private boolean isClassifierProperty(PropertyDef property) {
        return switch (property.name()) {
            case "class", "function", "usage" -> property.choice() == null && isCode(property);
            default -> false;
        };
    }

    private boolean isCode(PropertyDef property) {
        return property.value() instanceof ValueRef.Library(String className)
                && className.equals(Code.class.getName());
    }

    private Set<String> inheritedFieldNames(TypeDef typeDef) {
        Set<String> names = new HashSet<>();
        SuperRef supertype = supertype(typeDef);
        while (supertype instanceof ADERef ref && typeDefs.get(ref) != null) {
            TypeDef superType = typeDefs.get(ref);
            properties(superType).forEach(property -> names.add(fieldName(superType, property, null)));
            supertype = supertype(superType);
        }

        return names;
    }

    private void checkInheritedGetter(BoundField field, Class<?> coreClass, String subject) {
        if (field.overrides()) {
            return;
        }

        for (Method method : coreClass.getMethods()) {
            if (method.getParameterCount() == 0 && method.getName().equals(field.getter())) {
                report.error(subject, "The getter " + field.getter() + "() clashes with the method inherited " +
                        "from " + method.getDeclaringClass().getName() + ". Give the field another name with " +
                        "\"name\" in the configuration file.");
                return;
            }
        }
    }

    private SuperRef supertype(TypeDef typeDef) {
        return switch (typeDef) {
            case ObjectType objectType -> objectType.supertype();
            case HookType hookType -> hookType.supertype();
            case EnumType ignored -> null;
        };
    }

    private Class<?> coreClass(TypeDef typeDef) {
        SuperRef supertype = supertype(typeDef);
        Set<ADERef> visited = new HashSet<>();
        while (supertype instanceof ADERef ref) {
            if (!visited.add(ref) || typeDefs.get(ref) == null) {
                report.error(typeSubject(typeDef), "The ADE supertype chain does not end in a citygml4j class.");
                return null;
            }

            supertype = supertype(typeDefs.get(ref));
        }

        if (supertype instanceof CoreRef(String className)) {
            Class<?> type = load(className);
            if (type == null) {
                report.error(typeSubject(typeDef), "The class " + className + " is not available.");
            }

            return type;
        }

        return null;
    }

    private boolean overridesAccept(Class<?> coreClass) {
        try {
            Method method = coreClass.getMethod("accept", ObjectVisitor.class);
            return !method.getDeclaringClass().isInterface();
        } catch (NoSuchMethodException e) {
            return false;
        }
    }

    private List<Method> stubs(Class<?> coreClass, String subject) {
        if (!Modifier.isAbstract(coreClass.getModifiers())) {
            return List.of();
        }

        Map<String, Method> abstractMethods = new LinkedHashMap<>();
        Set<String> implemented = new HashSet<>();
        Deque<Class<?>> queue = new ArrayDeque<>();
        Set<Class<?>> visited = new HashSet<>();

        // every generated class is an ADEObject, whose default methods count as implemented
        queue.add(ADEObject.class);
        for (Class<?> type = coreClass; type != null; type = type.getSuperclass()) {
            for (Method method : type.getDeclaredMethods()) {
                if (method.isSynthetic() || Modifier.isPrivate(method.getModifiers())
                        || Modifier.isStatic(method.getModifiers())) {
                    continue;
                }

                String signature = signature(method);
                if (Modifier.isAbstract(method.getModifiers())) {
                    if (!implemented.contains(signature)) {
                        abstractMethods.putIfAbsent(signature, method);
                    }
                } else {
                    implemented.add(signature);
                }
            }

            queue.addAll(List.of(type.getInterfaces()));
        }

        while (!queue.isEmpty()) {
            Class<?> type = queue.poll();
            if (!visited.add(type)) {
                continue;
            }

            for (Method method : type.getDeclaredMethods()) {
                String signature = signature(method);
                if (method.isDefault()) {
                    implemented.add(signature);
                } else if (Modifier.isAbstract(method.getModifiers()) && !implemented.contains(signature)) {
                    abstractMethods.putIfAbsent(signature, method);
                }
            }

            queue.addAll(List.of(type.getInterfaces()));
        }

        List<Method> stubs = new ArrayList<>();
        abstractMethods.forEach((signature, method) -> {
            if (!implemented.contains(signature) && !isValidBoundaryMethod(method)) {
                stubs.add(method);
                report.warning(subject, "The method " + method.getName() + " inherited from " +
                        method.getDeclaringClass().getName() + " gets a stub; edit it by hand.");
            }
        });

        return stubs;
    }

    private boolean isValidBoundaryMethod(Method method) {
        return method.getName().equals("isValidBoundary")
                && Arrays.equals(method.getParameterTypes(), new Class<?>[]{Class.class});
    }

    private boolean leavesBoundariesOpen(Class<?> coreClass) {
        try {
            return Modifier.isAbstract(coreClass.getMethod("isValidBoundary", Class.class).getModifiers());
        } catch (NoSuchMethodException e) {
            return false;
        }
    }

    // the boundary classes accepted besides ADEObject; null if the class does not generate isValidBoundary
    private List<ClassName> boundaries(Class<?> coreClass, boolean open, String subject) {
        Mapping.TypeMapping typeMapping = mapping.types().get(subject);
        if (typeMapping != null && typeMapping.boundaries() != null) {
            if (!AbstractSpace.class.isAssignableFrom(coreClass)) {
                report.error(subject, "boundaries in the configuration file is only allowed for space types.");
                return null;
            }

            List<ClassName> boundaries = new ArrayList<>();
            for (String name : typeMapping.boundaries()) {
                ClassName boundary = boundaryClass(name, subject);
                if (boundary != null && !boundaries.contains(boundary)) {
                    boundaries.add(boundary);
                }
            }

            return boundaries;
        } else if (open) {
            report.note(subject, "isValidBoundary accepts ClosureSurface, GenericThematicSurface and the " +
                    "boundaries of every ADE. Set the boundaries with \"types\" in the configuration file.");
            return List.of(ClassName.get(ClosureSurface.class), ClassName.get(GenericThematicSurface.class));
        }

        return null;
    }

    private ClassName boundaryClass(String name, String subject) {
        int colon = name.indexOf(':');
        if (colon < 1 || !name.endsWith("Type") || name.length() == colon + 1 + "Type".length()) {
            report.error(subject, "The boundary " + name + " from the configuration file is not a type name of the form " +
                    "<prefix>:<TypeName>.");
            return null;
        }

        for (Map.Entry<ADERef, TypeDef> entry : typeDefs.entrySet()) {
            if (name.equals(typeSubject(entry.getValue()))) {
                Class<?> root = entry.getValue() instanceof ObjectType objectType ? rootClass(objectType) : null;
                if (root == null || !AbstractSpaceBoundary.class.isAssignableFrom(root)) {
                    report.error(subject, "The boundary " + name + " from the configuration file is not a space " +
                            "boundary type.");
                    return null;
                }

                return classNames.get(entry.getKey());
            }
        }

        String prefix = name.substring(0, colon);
        String localName = name.substring(colon + 1, name.length() - "Type".length());
        Module module = CityGMLModules.of(version).getModules().stream()
                .filter(candidate -> prefix.equals(candidate.getNamespacePrefix()))
                .findFirst()
                .orElse(null);
        Class<?> type = module != null ?
                coreResolver().resolve(new QName(module.getNamespaceURI(), localName))
                        .map(ref -> load(ref.className()))
                        .orElse(null) :
                null;

        if (type == null) {
            report.error(subject, "The boundary " + name + " from the configuration file is not a type of the schema or " +
                    "of CityGML " + version + ".");
            return null;
        } else if (!AbstractSpaceBoundary.class.isAssignableFrom(type)) {
            report.error(subject, "The boundary " + name + " from the configuration file is not a space boundary type.");
            return null;
        }

        return ClassName.get(type);
    }

    private SupertypeResolver<QName> coreResolver() {
        if (coreResolver == null) {
            try {
                coreResolver = new XMLObjectsSupertypeResolver(CityGMLContext.newInstance(classLoader).getXMLObjects(),
                        classLoader);
            } catch (CityGMLContextException e) {
                throw new IllegalStateException("Failed to create a CityGML context.", e);
            }
        }

        return coreResolver;
    }

    private Class<?> rootClass(ObjectType objectType) {
        SuperRef supertype = objectType.supertype();
        Set<ADERef> visited = new HashSet<>();
        while (supertype instanceof ADERef ref) {
            if (!visited.add(ref) || !(typeDefs.get(ref) instanceof ObjectType superType)) {
                return null;
            }

            supertype = superType.supertype();
        }

        return supertype instanceof CoreRef(String className) ? load(className) : null;
    }

    private Map<String, String> groupNames(TypeDef typeDef, List<BoundField> fields, Class<?> coreClass,
                                           String subject) {
        Map<String, String> groups = new LinkedHashMap<>();
        for (BoundField field : fields) {
            Mapping.PropertyMapping propertyMapping = propertyMapping(typeDef, field.def());
            if (propertyMapping == null || propertyMapping.group() == null) {
                continue;
            }

            String key = mappingKey(typeDef, field.def());
            String group = JavaNames.capitalize(propertyMapping.group());
            ChoiceGroup choice = field.def().choice();
            if (choice == null) {
                report.error(key, "group in the configuration file is only allowed for the alternatives of a choice.");
            } else if (group.isEmpty() || !SourceVersion.isName("isSet" + group)) {
                report.error(key, "The group name " + propertyMapping.group() + " from the configuration file is not " +
                        "valid in a Java method name.");
            } else {
                String other = groups.putIfAbsent(choice.id(), group);
                if (other != null && !other.equals(group)) {
                    report.error(key, "The configuration file gives the choice the group names " + other + " and " +
                            group + ".");
                }
            }
        }

        Set<String> methods = new HashSet<>();
        for (BoundField field : fields) {
            methods.addAll(List.of(field.getter(), field.setter(), field.isSet()));
        }

        for (Method method : coreClass.getMethods()) {
            if (method.getParameterCount() == 0) {
                methods.add(method.getName());
            }
        }

        Set<String> used = new HashSet<>();
        groups.values().removeIf(group -> {
            if (methods.contains("isSet" + group) || methods.contains("unset" + group) || !used.add(group)) {
                report.error(subject, "The group name " + group + " from the configuration file clashes with another " +
                        "method of the class.");
                return true;
            }

            return false;
        });

        return groups;
    }

    private String signature(Method method) {
        return method.getName() + Arrays.toString(method.getParameterTypes());
    }

    private Class<?> referenceClass(String targetClassName, String subject) {
        Class<?> type = load(targetClassName + "Reference");
        if (type == null) {
            report.warning(subject, "No reference class found for " + targetClassName + ". The property is " +
                    "mapped to an untyped reference.");
            type = Reference.class;
        }

        return type;
    }

    private ClassName libraryPropertyClass(ADENamespace namespace, Class<?> target, Association association,
                                           String subject) {
        ClassName className = ClassName.get(packages.get(namespace.uri()) + ".model",
                target.getSimpleName() + "Property");
        PropertyClass propertyClass = new PropertyClass(className, ClassName.get(target), association);
        PropertyClass existing = libraryPropertyClasses.computeIfAbsent(namespace.uri(), k -> new LinkedHashMap<>())
                .putIfAbsent(className, propertyClass);
        if (existing != null && !existing.equals(propertyClass)) {
            report.error(subject, "The property class " + className.simpleName() + " is already generated for " +
                    existing.target() + " with the association " + existing.association() + ". It cannot be used for " +
                    target.getName() + " with the association " + association + ".");
        }

        return className;
    }

    private Class<?> propertyClass(String targetClassName) {
        for (Class<?> target = load(targetClassName); target != null; target = target.getSuperclass()) {
            String simpleName = target.getSimpleName();
            if (target.getName().startsWith(GML_PACKAGE) && simpleName.startsWith("Abstract")) {
                simpleName = simpleName.substring("Abstract".length());
            }

            Class<?> propertyClass = load(target.getPackageName() + "." + simpleName + "Property");
            if (propertyClass != null) {
                return propertyClass;
            }
        }

        return null;
    }

    private TypeName simpleType(SimpleType type) {
        return switch (type) {
            case STRING, URI -> ClassName.get(String.class);
            case BOOLEAN -> ClassName.get(Boolean.class);
            case INTEGER -> ClassName.get(Integer.class);
            case DOUBLE -> ClassName.get(Double.class);
            case DATE -> ClassName.get(LocalDate.class);
            case DURATION -> ClassName.get(Duration.class);
            case DATE_TIME, TIME, G_YEAR, G_YEAR_MONTH, G_MONTH_DAY, G_MONTH, G_DAY ->
                    ClassName.get(OffsetDateTime.class);
        };
    }

    private TypeName typeName(Class<?> type) {
        ClassName className = ClassName.get(type);
        int parameters = type.getTypeParameters().length;
        if (parameters == 0) {
            return className;
        }

        TypeName[] arguments = new TypeName[parameters];
        Arrays.fill(arguments, WildcardTypeName.subtypeOf(Object.class));
        return ParameterizedTypeName.get(className, arguments);
    }

    private ClassName className(String name, String subject) {
        Class<?> type = load(name);
        if (type == null) {
            report.error(subject, "The class " + name + " is not available.");
            return null;
        }

        return ClassName.get(type);
    }

    private Class<?> load(String className) {
        try {
            return Class.forName(className, false, classLoader);
        } catch (ClassNotFoundException e) {
            return null;
        }
    }

    private void checkClassNames(ADENamespace namespace, List<BoundType> types, List<PropertyClass> properties) {
        Map<String, Integer> counts = new HashMap<>();
        types.forEach(type -> counts.merge(type.className().simpleName(), 1, Integer::sum));
        properties.forEach(property -> counts.merge(property.className().simpleName(), 1, Integer::sum));
        counts.forEach((name, count) -> {
            if (count > 1) {
                report.error(namespace.uri(), "The Java class name " + name + " is used more than once.");
            }
        });
    }

    private List<PropertyDef> properties(TypeDef typeDef) {
        return switch (typeDef) {
            case ObjectType objectType -> objectType.properties();
            case HookType hookType -> hookType.properties();
            case EnumType ignored -> List.of();
        };
    }

    private String elementName(PropertyDef property) {
        return property.encodings().stream()
                .filter(PropertyEncoding.XML.class::isInstance)
                .map(encoding -> ((PropertyEncoding.XML) encoding).element().getLocalPart())
                .findFirst()
                .orElse(property.name());
    }

    private String typeSubject(TypeDef typeDef) {
        for (TypeEncoding encoding : typeDef.encodings()) {
            if (encoding instanceof TypeEncoding.XML xml && xml.type() != null) {
                return name(xml.type());
            }
        }

        return typeDef.name();
    }

    private String name(ADERef ref) {
        TypeDef typeDef = typeDefs.get(ref);
        return typeDef != null ? typeSubject(typeDef) : name(new QName(ref.namespace(), ref.name()));
    }

    private String name(QName name) {
        String prefix = prefixes.get(name.getNamespaceURI());
        return prefix != null ? prefix + ":" + name.getLocalPart() : name.toString();
    }
}
