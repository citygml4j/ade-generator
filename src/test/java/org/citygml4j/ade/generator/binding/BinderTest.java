/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.binding;

import com.palantir.javapoet.ClassName;
import org.citygml4j.ade.generator.TestResources;
import org.citygml4j.ade.generator.config.ConfigFile;
import org.citygml4j.ade.generator.config.Mapping;
import org.citygml4j.ade.generator.model.*;
import org.citygml4j.ade.generator.report.Report;
import org.citygml4j.ade.generator.resolve.XMLObjectsSupertypeResolver;
import org.citygml4j.ade.generator.xsd.XSDFrontEnd;
import org.citygml4j.core.model.common.TopLevelFeature;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.xmlobjects.gml.model.geometry.primitives.PolygonPatch;

import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class BinderTest {
    private static final String TESTADE = "http://www.citygml.org/ade/TestADE/2.0";

    private static ADEModel model;

    @BeforeAll
    static void readSchema() throws Exception {
        Report report = new Report();
        model = new XSDFrontEnd(XMLObjectsSupertypeResolver.newInstance(), report).read(testADESchema(), "TestADE");
        assertFalse(report.hasErrors(), () -> report.getEntries().toString());
    }

    static Path testADESchema() {
        return TestResources.path("schemas/testADE.xsd");
    }

    private static Binding bind(Mapping mapping, Report report) {
        return new Binder("org.example.testade", mapping, BinderTest.class.getClassLoader(), report).bind(model);
    }

    static Mapping testADEMapping() throws Exception {
        return ConfigFile.read(Path.of(BinderTest.class.getResource(
                "/org/citygml4j/ade/generator/schemas/testADE-config.json").toURI())).mapping();
    }

    @Test
    void bindsTestADE() throws Exception {
        Report report = new Report();
        Binding binding = bind(testADEMapping(), report);
        assertEquals(List.of(), report.getEntries());

        BoundNamespace namespace = binding.namespaces().get(0);
        assertEquals("org.example.testade", namespace.basePackage());

        Set<String> classes = new TreeSet<>();
        Map<String, Set<String>> fields = new TreeMap<>();
        Set<String> accept = new TreeSet<>();
        Set<String> boundaries = new TreeSet<>();
        for (BoundType type : namespace.types()) {
            BoundClass boundClass = assertInstanceOf(BoundClass.class, type);
            String name = boundClass.className().simpleName();
            classes.add((boundClass.isAbstract() ? "abstract " : "") + name
                    + " extends " + boundClass.superclass().simpleName()
                    + boundClass.interfaces().stream().map(ClassName::simpleName).sorted()
                    .map(i -> " " + i).collect(Collectors.joining()));
            assertEquals(List.of(), boundClass.stubs(), name);

            for (BoundField field : boundClass.fields()) {
                fields.computeIfAbsent(name, k -> new TreeSet<>()).add(
                        field.fieldType().toString().replaceAll("[a-z0-9]+\\.", "") + " " + field.name()
                                + (field.lod() != null ? " lod" + field.lod() : "")
                                + (field.overrides() ? " override" : ""));
            }

            if (boundClass.overridesAccept()) {
                accept.add(name);
            }

            if (boundClass.boundaries() != null) {
                boundaries.add(name);
            }
        }

        assertEquals(new TreeSet<>(Set.of(
                "abstract AbstractBuildingUnderground extends AbstractOccupiedSpace ADEObject StandardObjectClassifier",
                "BuildingProperties extends ADEOfAbstractBuilding",
                "BuildingUnderground extends AbstractBuildingUnderground",
                "BuildingUndergroundPart extends AbstractBuildingUnderground",
                "ElectricalAppliance extends Facility",
                "EnergyPerformanceCertification extends GMLObject ADEObject",
                "Facility extends AbstractGML ADEObject",
                "IndustrialBuilding extends Building ADEObject",
                "IndustrialBuildingPart extends BuildingPart ADEObject",
                "LightingFacility extends Facility",
                "MovingConstruction extends OtherConstruction ADEObject",
                "SolarRoofSurface extends RoofSurface ADEObject")), classes);

        assertEquals(new TreeMap<>(Map.of(
                "AbstractBuildingUnderground", Set.of("Code classifier override", "List<Code> functions override",
                        "List<Code> usages override",
                        "List<EnergyPerformanceCertificationProperty> energyPerformanceCertifications",
                        "GeometryProperty<?> lod0GenericGeometry lod0", "List<AddressProperty> addresses",
                        "List<FacilityProperty> equippedWith"),
                "BuildingProperties", Set.of("String ownerName", "Area floorArea",
                        "EnergyPerformanceCertificationProperty energyPerformanceCertification",
                        "List<BuildingUndergroundProperty> buildingUndergrounds"),
                "EnergyPerformanceCertification", Set.of("List<String> certificationNames", "String certificationId"),
                "MovingConstruction", Set.of("String remark", "List<SolarRoofSurfaceProperty> coveredBy"),
                "BuildingUnderground", Set.of("List<BuildingUndergroundPartProperty> consistsOf"),
                "Facility", Set.of("Measure electricalPower"),
                "IndustrialBuilding", Set.of("String remark"),
                "IndustrialBuildingPart", Set.of("String remark"),
                "SolarRoofSurface", Set.of("String remark"))), fields);

        assertEquals(Set.of("IndustrialBuilding", "IndustrialBuildingPart", "MovingConstruction", "SolarRoofSurface"),
                accept);
        assertEquals(Set.of("AbstractBuildingUnderground"), boundaries);

        assertEquals(Set.of(
                "BuildingUndergroundPartProperty FEATURE BuildingUndergroundPart",
                "BuildingUndergroundProperty FEATURE BuildingUnderground",
                "EnergyPerformanceCertificationProperty INLINE EnergyPerformanceCertification",
                "FacilityProperty BY_VALUE_OR_REFERENCE Facility",
                "SolarRoofSurfaceProperty FEATURE SolarRoofSurface"),
                namespace.propertyClasses().stream()
                        .map(p -> p.className().simpleName() + " " + p.association() + " " + p.target().simpleName())
                        .collect(Collectors.toSet()));
    }

    @Test
    void mappingFileSetsLod(@org.junit.jupiter.api.io.TempDir Path dir) throws Exception {
        Path file = dir.resolve("config.json");
        Files.writeString(file, """
                {
                  "mapping": {
                    "properties": {
                      "test:AbstractBuildingUndergroundType/lod0GenericGeometry": { "lod": 2 },
                      "test:AbstractBuildingUndergroundType/usage": { "lod": 1 },
                      "test:NoSuchType/foo": { "lod": 1 }
                    }
                  }
                }""");

        Report report = new Report();
        Binding binding = bind(ConfigFile.read(file).mapping(), report);

        BoundClass type = (BoundClass) binding.namespaces().get(0).types().stream()
                .filter(t -> t.className().simpleName().equals("AbstractBuildingUnderground"))
                .findFirst().orElseThrow();
        BoundField geometry = type.fields().stream()
                .filter(f -> f.name().equals("lod0GenericGeometry"))
                .findFirst().orElseThrow();
        assertEquals(2, geometry.lod());

        assertTrue(report.getEntries().contains(new Report.Entry(Report.Level.WARNING,
                "test:AbstractBuildingUndergroundType/usage",
                "The LoD from the configuration file is ignored because the property is not a geometry property.")));
        assertTrue(report.getEntries().contains(new Report.Entry(Report.Level.ERROR, "test:NoSuchType/foo",
                "The configuration file entry matches no property of the schema.")));
    }

    @Test
    void mappingFileRejectsUnknownKeys(@org.junit.jupiter.api.io.TempDir Path dir) throws Exception {
        Path file = dir.resolve("config.json");
        Files.writeString(file, """
                { "mapping": { "properties": { "test:FacilityType/electricalPower": { "lood": 2 } } } }""");
        assertThrows(java.io.IOException.class, () -> ConfigFile.read(file));
    }

    @Test
    void bindsSeveralNamespacesToSeparatePackages() {
        PropertyDef name = new PropertyDef("name", new Multiplicity(0, 1), new ValueRef.Simple(SimpleType.STRING),
                Association.NONE, null, null, List.of());
        ObjectType a = new ObjectType("Thing", false, new CoreRef("org.xmlobjects.gml.model.base.AbstractGML"),
                List.of(name), List.of());
        ADEModel twoNamespaces = new ADEModel("Two", "1.0", model.cityGMLVersion(), List.of(
                new ADENamespace("urn:a", "a", null, List.of(a)),
                new ADENamespace("urn:b", "b", null, List.of(a))));

        Report report = new Report();
        Binding binding = new Binder("org.example", Mapping.empty(), getClass().getClassLoader(), report)
                .bind(twoNamespaces);

        assertFalse(report.hasErrors(), () -> report.getEntries().toString());
        assertEquals("org.example.a.model.Thing", binding.namespaces().get(0).types().get(0).className().reflectionName());
        assertEquals("org.example.b.model.Thing", binding.namespaces().get(1).types().get(0).className().reflectionName());
    }

    @Test
    void namespaceWithoutTypesNeedsNoPrefix() {
        PropertyDef name = new PropertyDef("name", new Multiplicity(0, 1), new ValueRef.Simple(SimpleType.STRING),
                Association.NONE, null, null, List.of());
        ObjectType a = new ObjectType("Thing", false, new CoreRef("org.xmlobjects.gml.model.base.AbstractGML"),
                List.of(name), List.of());
        ADEModel entrySchema = new ADEModel("Two", "1.0", model.cityGMLVersion(), List.of(
                new ADENamespace("urn:entry", null, null, List.of()),
                new ADENamespace("urn:a", "a", null, List.of(a)),
                new ADENamespace("urn:b", "b", null, List.of(a))));

        Report report = new Report();
        new Binder("org.example", Mapping.empty(), getClass().getClassLoader(), report).bind(entrySchema);
        assertEquals(List.of(), report.getEntries());
    }

    @Test
    void prefixComesFromTheMappingFileOrTheADEName() throws Exception {
        ADEModel constructs = constructs();
        Report report = new Report();
        Binding binding = new Binder("org.example", constructsMapping(null), getClass().getClassLoader(), report)
                .bind(constructs);
        assertEquals("constructs", binding.namespaces().get(0).namespace().prefix());
        assertEquals("constructs", binding.model().namespaces().get(0).prefix());
        assertTrue(report.getEntries().contains(new Report.Entry(Report.Level.WARNING,
                "http://example.org/ade/constructs/2.0", "The schema declares no prefix for its target namespace. " +
                "Using constructs; set another one with \"namespaces\" in the configuration file.")));

        Report mapped = new Report();
        binding = new Binder("org.example", constructsMapping("c"), getClass().getClassLoader(), mapped)
                .bind(constructs);
        assertEquals("c", binding.namespaces().get(0).namespace().prefix());
        assertFalse(mapped.hasErrors(), () -> mapped.getEntries().toString());

        Report unknown = new Report();
        new Binder("org.example", new Mapping(Map.of("urn:none", new Mapping.NamespaceMapping("n", null)), Map.of()),
                getClass().getClassLoader(), unknown).bind(constructs);
        assertTrue(unknown.getEntries().contains(new Report.Entry(Report.Level.ERROR, "urn:none",
                "The configuration file entry matches no namespace of the schema.")));
    }

    private static Binding bindNamespaces(Map<String, String> prefixes, Map<String, String> packages, Report report) {
        List<ADENamespace> namespaces = new ArrayList<>();
        namespaces.add(new ADENamespace("urn:empty", null, null, List.of()));
        new TreeMap<>(prefixes).forEach((uri, prefix) -> namespaces.add(new ADENamespace(uri, prefix, null,
                List.of(new EnumType("Kind", List.of("a"), List.of())))));
        Map<String, Mapping.NamespaceMapping> mappings = new HashMap<>();
        packages.forEach((uri, name) -> mappings.put(uri, new Mapping.NamespaceMapping(null, name)));
        return new Binder("org.example", new Mapping(mappings, Map.of()), BinderTest.class.getClassLoader(), report)
                .bind(new ADEModel("Test", "1.0", model.cityGMLVersion(), namespaces));
    }

    private static List<String> modelPackages(Binding binding) {
        return binding.namespaces().stream()
                .flatMap(namespace -> namespace.types().stream())
                .map(type -> type.className().packageName())
                .toList();
    }

    @Test
    void mappingFileSetsThePackageOfANamespace() {
        Map<String, String> prefixes = Map.of("urn:a", "a", "urn:b", "b");
        Report report = new Report();
        assertEquals(List.of("org.example.a.model", "org.example.b.model"),
                modelPackages(bindNamespaces(prefixes, Map.of(), report)));
        Binding binding = bindNamespaces(prefixes, Map.of("urn:b", "com.other"), report);
        assertEquals(List.of("org.example.a.model", "com.other.model"), modelPackages(binding));
        assertEquals("com.other", binding.namespaces().get(2).basePackage());
        assertEquals("b", binding.namespaces().get(2).namespace().prefix());

        assertEquals(List.of("org.example.model", "org.example.b.model"),
                modelPackages(bindNamespaces(prefixes, Map.of("urn:a", "org.example"), report)));
        assertEquals(List.of(), report.getEntries());
    }

    @Test
    void mappingFileSetsThePackageOfASingleNamespace() throws Exception {
        Report report = new Report();
        Binding binding = new Binder("org.example", new Mapping(Map.of("http://example.org/ade/constructs/2.0",
                new Mapping.NamespaceMapping("constructs", "com.other")), constructsMapping(null).properties()),
                getClass().getClassLoader(), report).bind(constructs());
        assertFalse(report.hasErrors(), () -> report.getEntries().toString());
        assertEquals(Set.of("com.other.model"), Set.copyOf(modelPackages(binding)));
    }

    @Test
    void reportsUnusablePackagesOfNamespaces() {
        Map<String, String> prefixes = Map.of("urn:a", "a", "urn:b", "b");
        Report invalid = new Report();
        bindNamespaces(prefixes, Map.of("urn:a", "org.new.a"), invalid);
        assertEquals(List.of(new Report.Entry(Report.Level.ERROR, "urn:a", "The package org.new.a from the " +
                "configuration file is not a valid Java package name.")), invalid.getEntries());

        Report duplicate = new Report();
        bindNamespaces(prefixes, Map.of("urn:b", "org.example.A"), duplicate);
        assertEquals(List.of(new Report.Entry(Report.Level.ERROR, "urn:b", "The Java package org.example.A is already " +
                "used for the namespace urn:a. Set another one with \"package\" in the configuration file.")),
                duplicate.getEntries());

        Report defaults = new Report();
        bindNamespaces(Map.of("urn:a", "a-b", "urn:b", "aB"), Map.of(), defaults);
        assertEquals(1, errors(defaults).size());

        Report empty = new Report();
        bindNamespaces(prefixes, Map.of("urn:empty", "com.other"), empty);
        assertEquals(List.of(new Report.Entry(Report.Level.WARNING, "urn:empty", "The package com.other from the " +
                "configuration file is not used, because the namespace has no content.")), empty.getEntries());
    }

    @Test
    void mappingFileSetsMaxOccursOfHookPropertiesOnly() throws Exception {
        ADEModel constructs = constructs();
        Report report = new Report();
        new Binder("org.example", Mapping.empty(), getClass().getClassLoader(), report).bind(constructs);
        assertTrue(report.getEntries().contains(new Report.Entry(Report.Level.ERROR,
                "constructs:immissionPoints", "Repeated list values are not supported.")),
                report.getEntries()::toString);

        Report mapped = new Report();
        Binding binding = new Binder("org.example", constructsMapping("c"), getClass().getClassLoader(), mapped)
                .bind(constructs);
        assertFalse(mapped.hasErrors(), () -> mapped.getEntries().toString());
        BoundField immissionPoints = ((BoundClass) binding.namespaces().get(0).types().stream()
                .filter(type -> type.className().simpleName().equals("BuildingProperties"))
                .findFirst().orElseThrow()).fields().get(0);
        assertEquals("immissionPoints", immissionPoints.name());
        assertEquals(new Multiplicity(0, 1), immissionPoints.def().multiplicity());

        Report nonHook = new Report();
        new Binder("org.example", new Mapping(Map.of(), Map.of("constructs:FacilityType/height",
                new Mapping.PropertyMapping(null, null, 1))), getClass().getClassLoader(), nonHook).bind(constructs);
        assertTrue(nonHook.getEntries().contains(new Report.Entry(Report.Level.ERROR,
                "constructs:FacilityType/height", "maxOccurs in the configuration file is only allowed for hook " +
                "properties; the schema declares the multiplicity of this property.")),
                nonHook.getEntries()::toString);
    }

    private static ADEModel constructs() throws Exception {
        Report report = new Report();
        ADEModel constructs = new XSDFrontEnd(XMLObjectsSupertypeResolver.newInstance(), report).read(
                Path.of(BinderTest.class.getResource("/org/citygml4j/ade/generator/schemas/constructs_v2.xsd")
                        .toURI()), "Constructs");
        assertFalse(report.hasErrors(), () -> report.getEntries().toString());
        return constructs;
    }

    private static Mapping constructsMapping(String prefix) {
        return new Mapping(prefix != null ?
                Map.of("http://example.org/ade/constructs/2.0", new Mapping.NamespaceMapping(prefix, null)) :
                Map.of(),
                Map.of((prefix != null ? prefix : "constructs") + ":immissionPoints",
                        new Mapping.PropertyMapping(null, null, 1)));
    }

    @Test
    void abstractCoreClassesNeedNoStubs() throws Exception {
        Set<Class<?>> abstractClasses = new TreeSet<>(Comparator.comparing(Class::getName));
        org.citygml4j.xml.CityGMLContext.newInstance(getClass().getClassLoader()).getXMLObjects().getObjectTypes()
                .keySet().forEach(type -> {
                    for (Class<?> current = type; current != null; current = current.getSuperclass()) {
                        if (Modifier.isAbstract(current.getModifiers())
                                && current.getName().startsWith("org.citygml4j.core.model.")
                                && !current.getName().contains(".ade.")) {
                            abstractClasses.add(current);
                        }
                    }
                });

        List<TypeDef> types = new ArrayList<>();
        for (Class<?> type : abstractClasses) {
            types.add(new ObjectType("ADE" + type.getSimpleName() + types.size(), false, new CoreRef(type.getName()),
                    List.of(), List.of()));
        }

        Report report = new Report();
        Binding binding = new Binder("org.example", Mapping.empty(), getClass().getClassLoader(), report)
                .bind(new ADEModel("All", "1.0", model.cityGMLVersion(),
                        List.of(new ADENamespace("urn:all", "all", null, types))));

        assertTrue(abstractClasses.size() > 20, () -> "Only " + abstractClasses.size() + " abstract classes.");
        assertFalse(report.hasErrors(), () -> report.getEntries().toString());
        Set<String> messages = report.getEntries().stream()
                .map(Report.Entry::message)
                .collect(Collectors.toCollection(TreeSet::new));
        assertEquals(Set.of("isValidBoundary accepts ClosureSurface, GenericThematicSurface and the boundaries of " +
                "every ADE. Set the boundaries with \"types\" in the configuration file."), messages);

        Set<String> open = new TreeSet<>();
        for (BoundType type : binding.namespaces().getFirst().types()) {
            BoundClass boundClass = (BoundClass) type;
            assertEquals(List.of(), boundClass.stubs(), boundClass.className().simpleName());
            if (boundClass.boundaries() != null) {
                open.add(boundClass.superclass().simpleName());
            }
        }

        assertEquals(Set.of("AbstractBuildingSubdivision", "AbstractFillingElement", "AbstractLogicalSpace",
                "AbstractOccupiedSpace", "AbstractPhysicalSpace", "AbstractSpace", "AbstractUnoccupiedSpace"), open);
    }

    private static BoundClass boundClass(Binding binding, String simpleName) {
        return binding.namespaces().stream()
                .flatMap(namespace -> namespace.types().stream())
                .filter(type -> type.className().simpleName().equals(simpleName))
                .map(BoundClass.class::cast)
                .findFirst()
                .orElseThrow();
    }

    private static List<String> simpleNames(List<ClassName> classNames) {
        return classNames != null ? classNames.stream().map(ClassName::simpleName).toList() : null;
    }

    @Test
    void mappingFileSetsTheBoundariesOfSpaces() {
        Report report = new Report();
        Binding binding = bind(new Mapping(Map.of(), Map.of(
                "test:AbstractBuildingUndergroundType", new Mapping.TypeMapping(List.of("con:WallSurfaceType",
                        "test:SolarRoofSurfaceType", "con:WallSurfaceType")),
                "test:IndustrialBuildingType", new Mapping.TypeMapping(List.of("core:ClosureSurfaceType"))),
                Map.of()), report);

        assertEquals(List.of(), report.getEntries());
        assertEquals(List.of("WallSurface", "SolarRoofSurface"),
                simpleNames(boundClass(binding, "AbstractBuildingUnderground").boundaries()));
        assertEquals(List.of("ClosureSurface"), simpleNames(boundClass(binding, "IndustrialBuilding").boundaries()));
        assertNull(boundClass(binding, "BuildingUnderground").boundaries());
        assertNull(boundClass(binding, "IndustrialBuildingPart").boundaries());
    }

    @Test
    void mappingFileRejectsBoundariesThatAreNoSpaceBoundaries() {
        Report report = new Report();
        Binding binding = bind(new Mapping(Map.of(), Map.of(
                "test:AbstractBuildingUndergroundType", new Mapping.TypeMapping(List.of("WallSurfaceType",
                        "con:WallSurface", "xyz:WallSurfaceType", "con:UnknownType", "bldg:BuildingRoomType",
                        "test:FacilityType", "bldg:WallSurfaceType")),
                "test:EnergyPerformanceCertificationType", new Mapping.TypeMapping(List.of("core:ClosureSurfaceType")),
                "test:BuildingPropertiesType", new Mapping.TypeMapping(List.of("core:ClosureSurfaceType")),
                "test:UnknownType", new Mapping.TypeMapping(List.of())),
                Map.of()), report);

        String space = "test:AbstractBuildingUndergroundType";
        assertEquals(Set.of(
                new Report.Entry(Report.Level.ERROR, space, "The boundary WallSurfaceType from the configuration file is " +
                        "not a type name of the form <prefix>:<TypeName>."),
                new Report.Entry(Report.Level.ERROR, space, "The boundary con:WallSurface from the configuration file is " +
                        "not a type name of the form <prefix>:<TypeName>."),
                new Report.Entry(Report.Level.ERROR, space, "The boundary xyz:WallSurfaceType from the configuration " +
                        "file is not a type of the schema or of CityGML 3.0."),
                new Report.Entry(Report.Level.ERROR, space, "The boundary con:UnknownType from the configuration file " +
                        "is not a type of the schema or of CityGML 3.0."),
                new Report.Entry(Report.Level.ERROR, space, "The boundary bldg:WallSurfaceType from the configuration " +
                        "file is not a type of the schema or of CityGML 3.0."),
                new Report.Entry(Report.Level.ERROR, space, "The boundary bldg:BuildingRoomType from the configuration " +
                        "file is not a space boundary type."),
                new Report.Entry(Report.Level.ERROR, space, "The boundary test:FacilityType from the configuration file " +
                        "is not a space boundary type."),
                new Report.Entry(Report.Level.ERROR, "test:EnergyPerformanceCertificationType", "boundaries in " +
                        "the configuration file is only allowed for space types."),
                new Report.Entry(Report.Level.ERROR, "test:BuildingPropertiesType", "boundaries in the configuration " +
                        "file is only allowed for space types."),
                new Report.Entry(Report.Level.ERROR, "test:UnknownType", "The configuration file entry matches no type " +
                        "of the schema.")), new HashSet<>(report.getEntries()));
        assertEquals(10, report.getEntries().size(), () -> report.getEntries().toString());
        assertEquals(List.of(), boundClass(binding, "AbstractBuildingUnderground").boundaries());
    }

    @Test
    void schemaMarksTopLevelFeatures() throws Exception {
        ADEModel testADE2 = new XSDFrontEnd(XMLObjectsSupertypeResolver.newInstance(), new Report())
                .read(TestResources.sample("testade/schema/CityGML-TestADE.xsd"), "TestADE");
        Report report = new Report();
        Binding binding = new Binder("org.example", new Mapping(Map.of(), Map.of(
                "TestADE:OtherConstructionType", new Mapping.TypeMapping(null, false),
                "TestADE:FacilitiesType", new Mapping.TypeMapping(null, true)), Map.of(
                "TestADE:OtherConstructionType/boundedBy",
                new Mapping.PropertyMapping(null, "boundedBySurface", null))),
                getClass().getClassLoader(), report).bind(testADE2);

        assertEquals(List.of(), errors(report));
        assertTrue(isTopLevel(binding, "IndustrialBuilding"));
        assertFalse(isTopLevel(binding, "IndustrialBuildingPart"));
        assertFalse(isTopLevel(binding, "OtherConstruction"));
        assertTrue(isTopLevel(binding, "Facilities"));
    }

    @Test
    void topLevelIsOnlySetOnceAndForFeatures() {
        Report report = new Report();
        Binding binding = bind(new Mapping(Map.of(), Map.of(
                "test:AbstractBuildingUndergroundType", new Mapping.TypeMapping(null, true),
                "test:BuildingUndergroundType", new Mapping.TypeMapping(null, false),
                "test:EnergyPerformanceCertificationType", new Mapping.TypeMapping(null, true),
                "test:BuildingPropertiesType", new Mapping.TypeMapping(null, true)), Map.of()), report);

        String onlyFeatures = "topLevel in the configuration file is only allowed for feature types.";
        assertEquals(Set.of(
                new Report.Entry(Report.Level.ERROR, "test:BuildingUndergroundType", "topLevel in the configuration " +
                        "file cannot be false because the superclass is a top-level feature."),
                new Report.Entry(Report.Level.ERROR, "test:EnergyPerformanceCertificationType", onlyFeatures),
                new Report.Entry(Report.Level.ERROR, "test:BuildingPropertiesType", onlyFeatures)),
                new HashSet<>(errors(report)));
        assertTrue(isTopLevel(binding, "AbstractBuildingUnderground"));
        assertFalse(isTopLevel(binding, "BuildingUnderground"));
    }

    @Test
    void configurationOverridesTaggedValues(@org.junit.jupiter.api.io.TempDir Path dir) throws Exception {
        String element = """
                <element name="%s" type="gml:GeometryPropertyType">
                  <annotation><appinfo><taggedValue tag="lod">%s</taggedValue></appinfo></annotation>
                </element>
                """;
        Path schema = Files.writeString(dir.resolve("lods.xsd"), """
                <schema xmlns="http://www.w3.org/2001/XMLSchema" xmlns:l="http://example.org/lods"
                        xmlns:gml="http://www.opengis.net/gml/3.2" xmlns:core="http://www.opengis.net/citygml/3.0"
                        targetNamespace="http://example.org/lods" elementFormDefault="qualified">
                  <import namespace="http://www.opengis.net/gml/3.2"
                          schemaLocation="http://schemas.opengis.net/gml/3.2.1/gml.xsd"/>
                  <import namespace="http://www.opengis.net/citygml/3.0"
                          schemaLocation="http://schemas.opengis.net/citygml/3.0/core.xsd"/>
                  <element name="Shapes" type="l:ShapesType" substitutionGroup="gml:AbstractObject"/>
                  <complexType name="ShapesType">
                    <sequence>
                      <element name="lod1Name" type="gml:GeometryPropertyType"/>
                      %s
                    </sequence>
                  </complexType>
                </schema>
                """.formatted(element.formatted("lod1Tag", "2") + element.formatted("lod1Config", "2") +
                element.formatted("lod1Invalid", "high") + element.formatted("tagOnly", "3")));

        Report report = new Report();
        ADEModel lods = new XSDFrontEnd(XMLObjectsSupertypeResolver.newInstance(), report).read(schema, "LoDs");
        Binding binding = new Binder("org.example", new Mapping(Map.of(), Map.of(
                "l:ShapesType/lod1Config", new Mapping.PropertyMapping(0, null, null))),
                getClass().getClassLoader(), report).bind(lods);

        assertEquals(List.of(1, 2, 0, 1, 3), boundClass(binding, "Shapes").fields().stream()
                .map(BoundField::lod)
                .toList());
        assertEquals(List.of("The tagged value lod is not valid and is ignored: high."), report.getEntries().stream()
                .map(Report.Entry::message)
                .toList());
    }

    @Test
    void configurationOverridesTheTaggedMaxOccurs() throws Exception {
        ADEModel energy = new XSDFrontEnd(XMLObjectsSupertypeResolver.newInstance(), new Report())
                .read(TestResources.sample("energy/schema/Energy_ADE_3.0_beta7.xsd"), "Energy");
        Report report = new Report();
        Binding binding = new Binder("org.example", new Mapping(Map.of(), Map.of(
                "nrg3:bdgType", new Mapping.PropertyMapping(null, null, 2),
                "nrg3:thermalZone", new Mapping.PropertyMapping(null, null, 1))),
                getClass().getClassLoader(), report).bind(energy);

        assertEquals(List.of(), errors(report));
        Map<String, Boolean> lists = new HashMap<>();
        boundClass(binding, "BuildingProperties").fields().forEach(field ->
                lists.put(field.def().name(), field.list()));
        assertFalse(lists.get("bdgIsProtected"));
        assertTrue(lists.get("bdgType"));
        assertFalse(lists.get("thermalZone"));
        assertTrue(lists.get("usageZone"));
    }

    private static boolean isTopLevel(Binding binding, String simpleName) {
        return boundClass(binding, simpleName).interfaces().contains(ClassName.get(TopLevelFeature.class));
    }

    private static Binding bindValues(Map<String, Mapping.PropertyMapping> properties, Report report)
            throws Exception {
        Report frontEnd = new Report();
        ADEModel values = new XSDFrontEnd(XMLObjectsSupertypeResolver.newInstance(), frontEnd).read(Path.of(
                BinderTest.class.getResource("/org/citygml4j/ade/generator/schemas/values.xsd").toURI()), "Values");
        assertFalse(frontEnd.hasErrors(), () -> frontEnd.getEntries().toString());
        return new Binder("org.example", new Mapping(Map.of(), properties), BinderTest.class.getClassLoader(),
                report).bind(values);
    }

    private static Binding bindPatches(Path dir, String secondAttributes, Report report) throws Exception {
        Path schema = dir.resolve("patches.xsd");
        Files.writeString(schema, """
                <schema xmlns="http://www.w3.org/2001/XMLSchema" xmlns:p="http://example.org/patches"
                        xmlns:gml="http://www.opengis.net/gml/3.2" xmlns:core="http://www.opengis.net/citygml/3.0"
                        targetNamespace="http://example.org/patches" elementFormDefault="qualified">
                  <import namespace="http://www.opengis.net/gml/3.2"
                          schemaLocation="http://schemas.opengis.net/gml/3.2.1/gml.xsd"/>
                  <import namespace="http://www.opengis.net/citygml/3.0"
                          schemaLocation="http://schemas.opengis.net/citygml/3.0/core.xsd"/>
                  <element name="Patches" type="p:PatchesType" substitutionGroup="gml:AbstractObject"/>
                  <complexType name="PatchesType">
                    <sequence>
                      <element name="first">
                        <complexType>
                          <sequence><element ref="gml:PolygonPatch"/></sequence>
                        </complexType>
                      </element>
                      <element name="second">
                        <complexType>
                          <sequence minOccurs="0"><element ref="gml:PolygonPatch"/></sequence>
                          %s
                        </complexType>
                      </element>
                    </sequence>
                  </complexType>
                </schema>
                """.formatted(secondAttributes));
        Report frontEnd = new Report();
        ADEModel patches = new XSDFrontEnd(XMLObjectsSupertypeResolver.newInstance(), frontEnd).read(schema, "Patches");
        assertFalse(frontEnd.hasErrors(), () -> frontEnd.getEntries().toString());
        return new Binder("org.example", new Mapping(Map.of(), Map.of()), BinderTest.class.getClassLoader(), report)
                .bind(patches);
    }

    @Test
    void libraryClassWithoutPropertyClassGetsOne(@org.junit.jupiter.api.io.TempDir Path dir) throws Exception {
        Report report = new Report();
        Binding binding = bindPatches(dir, "", report);
        assertEquals(List.of(), errors(report));
        ClassName property = ClassName.get("org.example.model", "PolygonPatchProperty");
        assertEquals(List.of(new PropertyClass(property, ClassName.get(PolygonPatch.class), Association.INLINE)),
                binding.namespaces().get(0).propertyClasses());
        assertEquals(List.of(property, property), boundClass(binding, "Patches").fields().stream()
                .map(BoundField::type)
                .toList());
    }

    @Test
    void reportsLibraryClassUsedWithSeveralKindsOfProperty(@org.junit.jupiter.api.io.TempDir Path dir)
            throws Exception {
        Report report = new Report();
        bindPatches(dir, "<attributeGroup ref=\"gml:AssociationAttributeGroup\"/>", report);
        assertEquals(List.of(new Report.Entry(Report.Level.ERROR, "p:PatchesType/second", "The property class " +
                "PolygonPatchProperty is already generated for " + PolygonPatch.class.getName() + " with the " +
                "association INLINE. It cannot be used for " + PolygonPatch.class.getName() + " with the association " +
                "BY_VALUE_OR_REFERENCE.")), errors(report));
    }

    private static List<Report.Entry> errors(Report report) {
        return report.getEntries().stream().filter(entry -> entry.level() == Report.Level.ERROR).toList();
    }

    private static Mapping.PropertyMapping group(String group) {
        return new Mapping.PropertyMapping(null, null, null, group);
    }

    @Test
    void mappingFileNamesChoiceGroups() throws Exception {
        Report report = new Report();
        Binding binding = bindValues(Map.of("val:ValuesType/codeValue", group("content"),
                "val:ValuesType/stringValue", group("Content")), report);
        assertEquals(List.of(), errors(report));
        assertEquals(List.of("Content"), List.copyOf(boundClass(binding, "Values").groupNames().values()));
    }

    @Test
    void mappingFileRejectsInvalidChoiceGroups() throws Exception {
        Map<Map<String, Mapping.PropertyMapping>, Report.Entry> cases = Map.of(
                Map.of("val:ValuesType/text", group("content")),
                new Report.Entry(Report.Level.ERROR, "val:ValuesType/text", "group in the configuration file is only " +
                        "allowed for the alternatives of a choice."),
                Map.of("val:ValuesType/codeValue", group("content"), "val:ValuesType/stringValue", group("other")),
                new Report.Entry(Report.Level.ERROR, "val:ValuesType/stringValue", "The configuration file gives the " +
                        "choice the group names Content and Other."),
                Map.of("val:ValuesType/codeValue", group("a-b")),
                new Report.Entry(Report.Level.ERROR, "val:ValuesType/codeValue", "The group name a-b from the " +
                        "configuration file is not valid in a Java method name."),
                Map.of("val:ValuesType/codeValue", group("text")),
                new Report.Entry(Report.Level.ERROR, "val:ValuesType", "The group name Text from the configuration file " +
                        "clashes with another method of the class."));

        for (Map.Entry<Map<String, Mapping.PropertyMapping>, Report.Entry> entry : cases.entrySet()) {
            Report report = new Report();
            bindValues(entry.getKey(), report);
            assertEquals(List.of(entry.getValue()), errors(report));
        }
    }
}
