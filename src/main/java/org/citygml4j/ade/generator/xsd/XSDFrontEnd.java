/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.xsd;

import com.sun.xml.xsom.*;
import com.sun.xml.xsom.util.DomAnnotationParserFactory;
import org.citygml4j.ade.generator.binding.JavaNames;
import org.citygml4j.ade.generator.model.*;
import org.citygml4j.ade.generator.report.Report;
import org.citygml4j.ade.generator.resolve.SupertypeResolver;
import org.citygml4j.core.model.CityGMLVersion;
import org.citygml4j.xml.schema.CityGMLSchemaHandler;
import org.xmlobjects.schema.SchemaHandlerException;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.xml.XMLConstants;
import javax.xml.namespace.QName;
import java.net.URI;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.Collectors;

public class XSDFrontEnd {
    private static final String CITYGML_3 = "http://www.opengis.net/citygml/3.0";
    private static final String CITYGML_2 = "http://www.opengis.net/citygml/2.0";
    private static final String CITYGML_NAMESPACE_PREFIX = "http://www.opengis.net/citygml/";
    private static final QName GML_ABSTRACT_OBJECT = new QName(ValueTypes.GML, "AbstractObject");
    private static final QName GML_3_1_OBJECT = new QName(ValueTypes.GML_3_1, "_Object");
    private static final String GML_FEATURE_MEMBER = "AbstractFeatureMemberType";
    private static final String GML_ASSOCIATION_ATTRIBUTES = "AssociationAttributeGroup";
    private static final String GML_REFERENCE = "ReferenceType";
    private static final String GML_TARGET_ELEMENT = "targetElement";
    private static final String HOOK_PREFIX_3 = "ADEOf";
    private static final String HOOK_PREFIX_2 = "_GenericApplicationPropertyOf";
    private static final String TAGGED_VALUE = "taggedValue";

    private final SupertypeResolver<QName> resolver;
    private final Report report;

    private XSSchemaSet schemaSet;
    private CityGMLVersion version;
    private final Set<String> adeNamespaces = new LinkedHashSet<>();
    private final Map<String, String> prefixes = new HashMap<>();
    private final Map<XSType, List<XSElementDecl>> elementsByType = new HashMap<>();

    private enum Kind {
        OBJECT,
        HOOK,
        PROPERTY,
        DATA
    }

    private record Target(XSElementDecl element, Association association, boolean repeated) {
    }

    private record Value(ValueRef ref, Association association) {
    }

    private static class Context {
        final String subject;
        int choices;

        Context(String subject) {
            this.subject = subject;
        }
    }

    public XSDFrontEnd(SupertypeResolver<QName> resolver, Report report) {
        this.resolver = Objects.requireNonNull(resolver, "The supertype resolver must not be null.");
        this.report = Objects.requireNonNull(report, "The report must not be null.");
    }

    public ADEModel read(Path schemaFile, String adeName) throws SchemaHandlerException {
        CityGMLSchemaHandler handler = CityGMLSchemaHandler.newInstance();
        Set<String> knownNamespaces = Set.copyOf(handler.getTargetNamespaces());
        // keeps annotations as DOM elements, needed for gml:targetElement
        handler.setAnnotationParserFactory(new DomAnnotationParserFactory());
        handler.parseSchema(schemaFile);

        SchemaHeader header = SchemaHeader.read(schemaFile.toUri());
        schemaSet = handler.getSchemaSet(header.targetNamespace());
        if (schemaSet == null) {
            throw new SchemaHandlerException("No schema found for the target namespace " +
                    header.targetNamespace() + ".");
        }

        if (schemaSet.getSchema(CITYGML_3) != null) {
            version = CityGMLVersion.v3_0;
        } else if (schemaSet.getSchema(CITYGML_2) != null) {
            version = CityGMLVersion.v2_0;
        } else {
            throw new SchemaHandlerException("The schema " + schemaFile + " does not import CityGML 2.0 or 3.0.");
        }

        adeNamespaces.clear();
        adeNamespaces.add(header.targetNamespace());
        schemaSet.getSchemas().stream()
                .map(XSSchema::getTargetNamespace)
                .filter(namespace -> !knownNamespaces.contains(namespace)
                        && !header.targetNamespace().equals(namespace)
                        && !XMLConstants.W3C_XML_SCHEMA_NS_URI.equals(namespace)
                        && !XMLConstants.XML_NS_URI.equals(namespace))
                .sorted()
                .forEach(namespace -> {
                    if (usesGMLOrCityGML(schemaSet.getSchema(namespace))) {
                        adeNamespaces.add(namespace);
                    } else {
                        report.note(namespace, "Not treated as ADE namespace because it does not use " +
                                "GML or CityGML types.");
                    }
                });

        elementsByType.clear();
        schemaSet.iterateElementDecls().forEachRemaining(element -> {
            if (!isHook2(element)) {
                elementsByType.computeIfAbsent(element.getType(), k -> new ArrayList<>()).add(element);
            }
        });

        prefixes.clear();
        List<ADENamespace> namespaces = new ArrayList<>();
        for (String namespace : adeNamespaces) {
            XSSchema schema = schemaSet.getSchema(namespace);
            URI source = namespace.equals(header.targetNamespace()) ?
                    schemaFile.toUri() :
                    URI.create(schema.getLocator().getSystemId());
            SchemaHeader schemaHeader = source.equals(schemaFile.toUri()) ? header : SchemaHeader.read(source);
            schemaHeader.prefixes().forEach(prefixes::putIfAbsent);

            // a missing prefix is handled by the binding, which can take one from the configuration file
            namespaces.add(new ADENamespace(namespace, schemaHeader.prefixes().get(namespace), source,
                    readTypes(schema)));
        }

        List<URI> schemaFiles = new SchemaFiles(knownNamespaces, report).collect(namespaces.stream()
                .map(ADENamespace::source)
                .toList());
        return new ADEModel(adeName, JavaNames.className(adeName), header.version(), version, namespaces,
                schemaFiles);
    }

    private List<TypeDef> readTypes(XSSchema schema) {
        Map<XSElementDecl, List<XSElementDecl>> hooks = new LinkedHashMap<>();
        schema.getElementDecls().values().stream()
                .sorted(Comparator.comparing((XSElementDecl element) -> element.getLocator().getSystemId())
                        .thenComparingInt(element -> element.getLocator().getLineNumber()))
                .forEach(element -> {
                    if (isHook2(element)) {
                        hooks.computeIfAbsent(head(element), k -> new ArrayList<>()).add(element);
                    } else if (element.getType().isLocal()) {
                        report.error(name(element), "Elements with an anonymous type are not supported.");
                    }
                });

        List<XSType> types = new ArrayList<>();
        types.addAll(schema.getComplexTypes().values());
        types.addAll(schema.getSimpleTypes().values());
        types.sort(Comparator.comparing((XSType type) -> type.getLocator().getSystemId())
                .thenComparingInt(type -> type.getLocator().getLineNumber()));

        List<TypeDef> typeDefs = new ArrayList<>();
        for (XSType type : types) {
            TypeDef typeDef = type.isComplexType() ?
                    readComplexType(type.asComplexType()) :
                    readSimpleType(type.asSimpleType());
            if (typeDef != null) {
                typeDefs.add(typeDef);
            }
        }

        Map<XSElementDecl, String> hookNames = hookNames(hooks.keySet());
        hooks.forEach((head, elements) -> typeDefs.add(readHook(head, hookNames.get(head), elements)));
        return typeDefs;
    }

    // CityGML 2.0: all hook elements of a namespace with the same head form one hook type
    private HookType readHook(XSElementDecl head, String name, List<XSElementDecl> elements) {
        Optional<CoreRef> target = resolver.resolveHook(qName(head));
        if (target.isEmpty()) {
            report.error(name(head), "No citygml4j ADE class found for the hook " + name(head) + ".");
        }

        List<PropertyDef> properties = new ArrayList<>();
        for (XSElementDecl element : elements) {
            PropertyDef property = readProperty(element, multiplicity(element), null, name(element));
            if (property != null) {
                properties.add(property);
            }
        }

        return new HookType(name, false, target.orElse(null), properties,
                List.of(new TypeEncoding.XML(null, null, qName(head), null)));
    }

    // <X>Properties without a leading Abstract, unless another hook gets the same name; hooks that still share a name
    // get the CityGML module of their head in front, for example BridgeBoundarySurfaceProperties
    private Map<XSElementDecl, String> hookNames(Collection<XSElementDecl> heads) {
        Map<XSElementDecl, String> names = new LinkedHashMap<>();
        for (XSElementDecl head : heads) {
            String owner = head.getName().substring(HOOK_PREFIX_2.length());
            names.put(head, (owner.startsWith("Abstract") ? owner.substring("Abstract".length()) : owner) +
                    "Properties");
        }

        Map<String, Long> counts = counts(names.values());
        names.replaceAll((head, name) -> {
            String owner = head.getName().substring(HOOK_PREFIX_2.length());
            return counts.get(name) > 1 && owner.startsWith("Abstract") ? owner + "Properties" : name;
        });

        Map<String, Long> remaining = counts(names.values());
        names.replaceAll((head, name) -> remaining.get(name) > 1 ? moduleName(head) + name : name);
        return names;
    }

    private Map<String, Long> counts(Collection<String> names) {
        return names.stream().collect(Collectors.groupingBy(name -> name, Collectors.counting()));
    }

    private String moduleName(XSElementDecl head) {
        String namespace = head.getTargetNamespace();
        String[] segments = namespace.startsWith(CITYGML_NAMESPACE_PREFIX) ?
                namespace.substring(CITYGML_NAMESPACE_PREFIX.length()).split("/") :
                new String[0];
        return segments.length > 1 ?
                Character.toUpperCase(segments[0].charAt(0)) + segments[0].substring(1) :
                "Core";
    }

    // hook elements cannot declare their multiplicity; ShapeChange writes it as tagged values
    private Multiplicity multiplicity(XSElementDecl element) {
        String minOccurs = taggedValue(element, "minOccurs");
        String maxOccurs = taggedValue(element, "maxOccurs");
        try {
            int min = minOccurs != null ? Integer.parseInt(minOccurs) : 0;
            int max = maxOccurs != null && !maxOccurs.equals("*") && !maxOccurs.equals("unbounded") ?
                    Integer.parseInt(maxOccurs) :
                    Multiplicity.UNBOUNDED;
            return new Multiplicity(min, max);
        } catch (IllegalArgumentException e) {
            report.warning(name(element), "Invalid multiplicity in the tagged values (minOccurs " + minOccurs +
                    ", maxOccurs " + maxOccurs + "). Using 0..*.");
            return new Multiplicity(0, Multiplicity.UNBOUNDED);
        }
    }

    private Integer lod(XSElementDecl element) {
        String lod = taggedValue(element, "lod");
        if (lod != null && !lod.matches("\\d")) {
            report.warning(name(element), "The tagged value lod is not valid and is ignored: " + lod + ".");
            return null;
        }

        return lod != null ? Integer.valueOf(lod) : null;
    }

    // some schemas do not use the ShapeChange namespace for the tagged values
    private String taggedValue(XSElementDecl element, String tag) {
        XSAnnotation annotation = element.getAnnotation();
        if (annotation == null || !(annotation.getAnnotation() instanceof Element root)) {
            return null;
        }

        NodeList nodes = root.getElementsByTagNameNS("*", TAGGED_VALUE);
        for (int i = 0; i < nodes.getLength(); i++) {
            Element node = (Element) nodes.item(i);
            if (tag.equals(node.getAttribute("tag"))) {
                return node.getTextContent().trim();
            }
        }

        return null;
    }

    private TypeDef readComplexType(XSComplexType type) {
        Kind kind = kind(type);
        if (kind == Kind.PROPERTY) {
            return null;
        }

        String subject = name(type);
        if (type.getContentType().asSimpleType() != null) {
            report.error(subject, "Complex types with simple content are not supported.");
            return null;
        } else if (type.getBaseType() != schemaSet.getAnyType() && type.getDerivationMethod() != XSType.EXTENSION) {
            report.error(subject, "Complex types derived by restriction are not supported.");
            return null;
        }

        if (!type.getDeclaredAttributeUses().isEmpty() || !type.getAttGroups().isEmpty()) {
            report.warning(subject, "XML attributes are not supported and are skipped.");
        }

        XSElementDecl element = element(type);
        XSType base = type.getBaseType();
        XSElementDecl baseElement = base != schemaSet.getAnyType() && !isADE(base) ? element(base) : null;
        List<TypeEncoding> encodings = List.of(new TypeEncoding.XML(
                element != null ? qName(element) : null,
                qName(type),
                element != null && element.getSubstAffiliation() != null ?
                        qName(element.getSubstAffiliation()) :
                        null,
                baseElement != null ? qName(baseElement) : null));

        List<PropertyDef> properties = readProperties(type, subject);
        // an abstract element cannot be written, even if its type is not abstract
        boolean isAbstract = type.isAbstract() || (element != null && element.isAbstract());
        if (kind == Kind.HOOK) {
            return new HookType(typeDefName(type), isAbstract, supertype(type, subject), properties, encodings);
        } else {
            return new ObjectType(typeDefName(type), isAbstract, supertype(type, subject), properties,
                    encodings, element != null && "true".equals(taggedValue(element, "topLevel")));
        }
    }

    private TypeDef readSimpleType(XSSimpleType type) {
        if (!isEnumeration(type)) {
            return null;
        }

        List<String> values = type.asRestriction().getDeclaredFacets(XSFacet.FACET_ENUMERATION).stream()
                .map(facet -> facet.getValue().value)
                .distinct()
                .toList();

        return new EnumType(typeDefName(type), values, List.of(new TypeEncoding.XML(null, qName(type), null, null)));
    }

    private SuperRef supertype(XSComplexType type, String subject) {
        XSType base = type.getBaseType();
        if (base == schemaSet.getAnyType()) {
            return resolveCore(version == CityGMLVersion.v2_0 ? GML_3_1_OBJECT : GML_ABSTRACT_OBJECT, subject);
        } else if (isADE(base)) {
            return new ADERef(base.getTargetNamespace(), typeDefName(base));
        } else {
            return resolveCore(element(base), subject);
        }
    }

    private CoreRef resolveCore(XSElementDecl element, String subject) {
        if (element == null) {
            report.error(subject, "The supertype has no unique global element.");
            return null;
        }

        return resolveCore(qName(element), subject);
    }

    private CoreRef resolveCore(QName element, String subject) {
        Optional<CoreRef> ref = resolver.resolve(element);
        if (ref.isEmpty()) {
            report.error(subject, "Failed to resolve " + name(element) + " to a citygml4j class.");
        }

        return ref.orElse(null);
    }

    private List<PropertyDef> readProperties(XSComplexType type, String subject) {
        XSContentType content = type.getBaseType() == schemaSet.getAnyType() ?
                type.getContentType() :
                type.getExplicitContent();

        List<PropertyDef> properties = new ArrayList<>();
        if (content != null && content.asParticle() != null) {
            collect(content.asParticle(), 1, 1, null, new Context(subject), properties);
        }

        return properties;
    }

    private void collect(XSParticle particle, int min, int max, ChoiceGroup choice, Context context,
                         List<PropertyDef> properties) {
        min = min * particle.getMinOccurs().intValue();
        max = multiply(max, particle.getMaxOccurs().intValue());

        XSTerm term = particle.getTerm();
        if (term.isElementDecl()) {
            XSElementDecl element = term.asElementDecl();
            String subject = context.subject + "/" + element.getName();
            if (element.isGlobal()) {
                report.error(subject, "Element references in object types are not supported.");
            } else {
                PropertyDef property = readProperty(element, new Multiplicity(min, max), choice, subject);
                if (property != null) {
                    properties.add(property);
                }
            }
        } else if (term.isModelGroupDecl()) {
            collect(term.asModelGroupDecl().getModelGroup(), min, max, choice, context, properties);
        } else if (term.isModelGroup()) {
            collect(term.asModelGroup(), min, max, choice, context, properties);
        } else {
            report.warning(context.subject, "Wildcards are not supported and are skipped.");
        }
    }

    private void collect(XSModelGroup group, int min, int max, ChoiceGroup choice, Context context,
                         List<PropertyDef> properties) {
        if (group.getCompositor() == XSModelGroup.Compositor.CHOICE && group.getSize() > 1) {
            if (choice != null) {
                report.error(context.subject, "Nested choices are not supported.");
            } else if (max == Multiplicity.UNBOUNDED || max > 1) {
                report.error(context.subject, "Repeating choices are not supported.");
            } else {
                String id = "choice" + (++context.choices);
                for (int i = 0; i < group.getSize(); i++) {
                    collect(group.getChild(i), 0, max, new ChoiceGroup(id, i), context, properties);
                }
            }
        } else {
            for (XSParticle child : group.getChildren()) {
                collect(child, min, max, choice, context, properties);
            }
        }
    }

    private PropertyDef readProperty(XSElementDecl element, Multiplicity multiplicity, ChoiceGroup choice,
                                     String subject) {
        XSType type = element.getType();
        Value value = !type.isLocal() && isGML(type, GML_REFERENCE) ?
                reference(element, subject) :
                value(type, subject);
        return value != null ?
                new PropertyDef(element.getName(), multiplicity, value.ref(), value.association(), choice, lod(element),
                        List.of(new PropertyEncoding.XML(qName(element), type.isLocal() ? null : qName(type)))) :
                null;
    }

    private Value value(XSType type, String subject) {
        if (type == schemaSet.getAnyType()) {
            return new Value(new ValueRef.Library(ValueTypes.GENERIC_ELEMENT), Association.NONE);
        } else if (!type.isLocal() && ValueTypes.library(qName(type)) != null) {
            return new Value(ValueTypes.library(qName(type)), Association.NONE);
        } else if (!type.isLocal() && ValueTypes.isUnitOfMeasure(qName(type))) {
            // the unit is held by the uom attribute of an empty element
            return new Value(new ValueRef.Simple(SimpleType.STRING), Association.NONE);
        } else if (type.isSimpleType()) {
            ValueRef ref = simpleValue(type.asSimpleType(), subject);
            return ref != null ? new Value(ref, Association.NONE) : null;
        }

        XSComplexType complexType = type.asComplexType();
        Kind kind = type.isLocal() || !isADE(type) ? Kind.PROPERTY : kind(complexType);
        switch (kind) {
            case OBJECT, DATA -> {
                return new Value(new ValueRef.ADE(new ADERef(type.getTargetNamespace(), typeDefName(type))),
                        Association.NONE);
            }
            case HOOK -> {
                report.error(subject, "Properties holding hook types are not supported.");
                return null;
            }
            default -> {
                Target target = target(complexType);
                if (target == null) {
                    report.error(subject, "The " + (type.isLocal() ? "anonymous property type" :
                            "property type " + name(type)) + " is not supported.");
                    return null;
                }

                if (target.repeated()) {
                    report.error(subject, "The " + (type.isLocal() ? "anonymous property type" :
                            "property type " + name(type)) + " has a repeating member element, as GML array " +
                            "properties do. This is not supported.");
                    return null;
                }

                ValueRef ref = targetValue(target.element(), subject);
                return ref != null ? new Value(ref, target.association()) : null;
            }
        }
    }

    private Value reference(XSElementDecl element, String subject) {
        Value untyped = new Value(ValueTypes.library(qName(element.getType())), Association.NONE);
        QName target = targetElement(element, subject);
        if (target == null) {
            return untyped;
        }

        XSElementDecl targetElement = schemaSet.getElementDecl(target.getNamespaceURI(), target.getLocalPart());
        if (targetElement == null) {
            report.warning(subject, "The target element " + name(target) + " is not declared. The property " +
                    "is mapped to an untyped reference.");
            return untyped;
        }

        ValueRef ref = targetValue(targetElement, subject);
        return ref != null ? new Value(ref, Association.BY_REFERENCE) : null;
    }

    private QName targetElement(XSElementDecl element, String subject) {
        XSAnnotation annotation = element.getAnnotation();
        if (annotation == null || !(annotation.getAnnotation() instanceof Element root)) {
            return null;
        }

        NodeList nodes = root.getElementsByTagNameNS(element.getType().getTargetNamespace(), GML_TARGET_ELEMENT);
        if (nodes.getLength() == 0) {
            return null;
        }

        Element node = (Element) nodes.item(0);
        String value = node.getTextContent().trim();
        int index = value.indexOf(':');
        String prefix = index > 0 ? value.substring(0, index) : null;
        String namespace = node.lookupNamespaceURI(prefix);
        if (namespace == null) {
            report.warning(subject, "The prefix of the target element " + value +
                    " is not declared. The property is mapped to an untyped reference.");
            return null;
        }

        return new QName(namespace, value.substring(index + 1));
    }

    private ValueRef targetValue(XSElementDecl element, String subject) {
        if (isADE(element)) {
            return new ValueRef.ADE(new ADERef(element.getTargetNamespace(), typeDefName(element.getType())));
        } else {
            CoreRef ref = resolveCore(qName(element), subject);
            return ref != null ? new ValueRef.Core(ref) : null;
        }
    }

    private ValueRef simpleValue(XSSimpleType type, String subject) {
        if (isEnumeration(type)) {
            if (type.isLocal() || !isADE(type)) {
                report.error(subject, "Enumerations without a global name in the ADE namespace are not supported.");
                return null;
            }

            return new ValueRef.ADE(new ADERef(type.getTargetNamespace(), typeDefName(type)));
        }

        for (XSSimpleType current = type; current != null; current = current.getSimpleBaseType()) {
            if (current.isList()) {
                SimpleType itemType = builtin(current.asList().getItemType());
                if (itemType != null) {
                    return new ValueRef.Simple(itemType, true);
                }

                break;
            } else if (current.isUnion()) {
                return new ValueRef.Simple(SimpleType.STRING);
            } else if (current == schemaSet.getAnySimpleType()) {
                break;
            } else if (current.isGlobal() && ValueTypes.builtin(qName(current)) != null) {
                return new ValueRef.Simple(ValueTypes.builtin(qName(current)));
            }
        }

        report.error(subject, "The simple type " + (type.isLocal() ? "" : name(type) + " ") + "is not supported.");
        return null;
    }

    private SimpleType builtin(XSSimpleType type) {
        for (XSSimpleType current = type; current != null && current.isRestriction();
             current = current.getSimpleBaseType()) {
            if (current.isGlobal() && ValueTypes.builtin(qName(current)) != null) {
                return ValueTypes.builtin(qName(current));
            } else if (current == schemaSet.getAnySimpleType()) {
                break;
            }
        }

        return null;
    }

    private Kind kind(XSComplexType type) {
        if (elementsByType.containsKey(type)) {
            XSType base = type.getBaseType();
            while (isADE(base)) {
                base = base.getBaseType();
            }

            return base.getName() != null && base.getName().startsWith(HOOK_PREFIX_3) ?
                    Kind.HOOK :
                    Kind.OBJECT;
        } else {
            return target(type) != null ? Kind.PROPERTY : Kind.DATA;
        }
    }

    private Target target(XSComplexType type) {
        XSContentType content = type.getDerivationMethod() == XSType.EXTENSION ?
                type.getExplicitContent() :
                type.getContentType();
        XSParticle particle = content != null ? content.asParticle() : null;
        XSElementDecl element = particle != null ? singleElement(particle) : null;
        if (element == null) {
            return null;
        }

        Association association = Association.INLINE;
        for (XSType current = type; current != schemaSet.getAnyType(); current = current.getBaseType()) {
            if (isGML(current, GML_FEATURE_MEMBER)) {
                association = Association.FEATURE;
                break;
            } else if (current.asComplexType().getAttGroups().stream()
                    .anyMatch(group -> isGML(group, GML_ASSOCIATION_ATTRIBUTES))) {
                association = Association.BY_VALUE_OR_REFERENCE;
            }
        }

        return new Target(element, association, repeats(particle));
    }

    private boolean repeats(XSParticle particle) {
        if (particle.isRepeated()) {
            return true;
        }

        XSTerm term = particle.getTerm();
        if (term.isElementDecl()) {
            return false;
        }

        XSModelGroup group = term.isModelGroupDecl() ? term.asModelGroupDecl().getModelGroup() : term.asModelGroup();
        return group != null && group.getSize() == 1 && repeats(group.getChild(0));
    }

    private XSElementDecl singleElement(XSParticle particle) {
        XSTerm term = particle.getTerm();
        if (term.isElementDecl()) {
            return term.asElementDecl().isGlobal() ? term.asElementDecl() : null;
        }

        XSModelGroup group = term.isModelGroupDecl() ? term.asModelGroupDecl().getModelGroup() : term.asModelGroup();
        return group != null && group.getSize() == 1 ? singleElement(group.getChild(0)) : null;
    }

    private XSElementDecl element(XSType type) {
        List<XSElementDecl> elements = elementsByType.get(type);
        return elements != null && elements.size() == 1 ? elements.get(0) : null;
    }

    private String typeDefName(XSType type) {
        List<XSElementDecl> elements = elementsByType.get(type);
        if (elements != null && !elements.isEmpty()) {
            if (elements.size() > 1) {
                report.warning(name(type), "The type is used by several elements: " + elements.stream()
                        .map(this::name)
                        .collect(Collectors.joining(", ")) + ". Using the first one.");
            }

            return elements.get(0).getName();
        }

        String name = type.getName();
        return name.endsWith("Type") && name.length() > 4 ? name.substring(0, name.length() - 4) : name;
    }

    private boolean isEnumeration(XSSimpleType type) {
        return type.isRestriction()
                && !type.asRestriction().getDeclaredFacets(XSFacet.FACET_ENUMERATION).isEmpty();
    }

    private boolean usesGMLOrCityGML(XSSchema schema) {
        return schema.getComplexTypes().values().stream()
                .anyMatch(type -> isGMLOrCityGML(type.getBaseType()))
                || schema.getElementDecls().values().stream()
                .anyMatch(element -> isGMLOrCityGML(element.getSubstAffiliation())
                        || isGMLOrCityGML(element.getType()));
    }

    private boolean isGMLOrCityGML(XSDeclaration declaration) {
        if (declaration == null) {
            return false;
        }

        String namespace = declaration.getTargetNamespace();
        return ValueTypes.GML.equals(namespace)
                || ValueTypes.GML_3_1.equals(namespace)
                || namespace.startsWith(CITYGML_NAMESPACE_PREFIX);
    }

    private boolean isHook2(XSElementDecl element) {
        return head(element) != null;
    }

    private XSElementDecl head(XSElementDecl element) {
        for (XSElementDecl head = element.getSubstAffiliation(); head != null; head = head.getSubstAffiliation()) {
            if (head.getName().startsWith(HOOK_PREFIX_2) && !isADE(head)) {
                return head;
            }
        }

        return null;
    }

    private boolean isADE(XSDeclaration declaration) {
        return adeNamespaces.contains(declaration.getTargetNamespace());
    }

    private boolean isGML(XSDeclaration declaration, String name) {
        return (ValueTypes.GML.equals(declaration.getTargetNamespace())
                || ValueTypes.GML_3_1.equals(declaration.getTargetNamespace()))
                && name.equals(declaration.getName());
    }

    private QName qName(XSDeclaration declaration) {
        return new QName(declaration.getTargetNamespace(), declaration.getName());
    }

    private String name(XSDeclaration declaration) {
        return name(qName(declaration));
    }

    private String name(QName name) {
        String prefix = prefixes.get(name.getNamespaceURI());
        return prefix != null ? prefix + ":" + name.getLocalPart() : name.toString();
    }

    private static int multiply(int a, int b) {
        if (a == 0 || b == 0) {
            return 0;
        } else if (a == Multiplicity.UNBOUNDED || b == Multiplicity.UNBOUNDED) {
            return Multiplicity.UNBOUNDED;
        } else {
            return a * b;
        }
    }
}
