/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.binding;

import com.palantir.javapoet.ClassName;
import org.citygml4j.ade.generator.config.Mapping;
import org.citygml4j.ade.generator.model.*;
import org.citygml4j.ade.generator.report.Report;
import org.citygml4j.ade.generator.resolve.XmlObjectsSupertypeResolver;
import org.citygml4j.ade.generator.xsd.XsdFrontEnd;
import org.citygml4j.core.model.common.LevelOfDetail;
import org.citygml4j.core.visitor.ObjectVisitor;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class BinderTest {
    private static final String TESTADE = "http://www.citygml.org/ade/TestADE/2.0";

    private static AdeModel model;

    @BeforeAll
    static void readSchema() throws Exception {
        Report report = new Report();
        model = new XsdFrontEnd(XmlObjectsSupertypeResolver.newInstance(), report).read(testADESchema(), "TestADE");
        assertFalse(report.hasErrors(), () -> report.getEntries().toString());
    }

    static Path testADESchema() {
        String samplesDir = System.getProperty("citygml4j.samples.dir");
        assertNotNull(samplesDir, "System property citygml4j.samples.dir is not set.");
        return Path.of(samplesDir, "src/main/resources/org/citygml4j/ade/testade/schemas/testADE.xsd");
    }

    private static Binding bind(Mapping mapping, Report report) {
        return new Binder("implementing_ades", mapping, BinderTest.class.getClassLoader(), report).bind(model);
    }

    @Test
    void bindsTestADELikeTheSample() throws Exception {
        Report report = new Report();
        Binding binding = bind(Mapping.empty(), report);
        assertFalse(report.hasErrors(), () -> report.getEntries().toString());
        assertEquals(List.of(new Report.Entry(Report.Level.NOTE, "test:AbstractBuildingUndergroundType",
                "The method isValidBoundary inherited from org.citygml4j.core.model.core.AbstractSpace gets a " +
                        "stub; edit it by hand.")), report.getEntries());

        BoundNamespace namespace = binding.namespaces().get(0);
        assertEquals("implementing_ades", namespace.basePackage());

        Set<String> classes = new TreeSet<>();
        for (BoundType type : namespace.types()) {
            BoundClass boundClass = assertInstanceOf(BoundClass.class, type);
            Class<?> sample = Class.forName(boundClass.className().reflectionName());
            classes.add(sample.getSimpleName());
            String subject = sample.getSimpleName();

            assertEquals(sample.getSuperclass().getName(), boundClass.superclass().reflectionName(), subject);
            assertEquals(Modifier.isAbstract(sample.getModifiers()), boundClass.isAbstract(), subject);
            assertEquals(Arrays.stream(sample.getInterfaces()).map(Class::getName).collect(Collectors.toSet()),
                    boundClass.interfaces().stream().map(ClassName::reflectionName).collect(Collectors.toSet()),
                    subject);

            Map<String, String> expectedFields = new LinkedHashMap<>();
            Map<String, Integer> expectedLods = new HashMap<>();
            for (Field field : sample.getDeclaredFields()) {
                expectedFields.put(field.getName(), field.getGenericType().getTypeName());
                if (field.isAnnotationPresent(LevelOfDetail.class)) {
                    expectedLods.put(field.getName(), field.getAnnotation(LevelOfDetail.class).value());
                }
            }

            Map<String, String> fields = new LinkedHashMap<>();
            Map<String, Integer> lods = new HashMap<>();
            for (BoundField field : boundClass.fields()) {
                fields.put(field.name(), field.fieldType().toString());
                if (field.lod() != null) {
                    lods.put(field.name(), field.lod());
                }

                // the sample declares the classifier methods with @Override
                Method getter = sample.getDeclaredMethod(field.getter());
                assertEquals(field.overrides(), isInterfaceMethod(sample, getter), subject + "." + field.name());
            }

            // fields are in schema order, the sample sometimes uses interface order
            assertEquals(new TreeMap<>(expectedFields), new TreeMap<>(fields), subject);
            assertEquals(expectedLods, lods, subject);

            // expected difference: the sample's MovingConstruction lacks the accept override
            boolean sampleAccept = declares(sample, "accept", ObjectVisitor.class);
            assertEquals(sample.getSimpleName().equals("MovingConstruction") || sampleAccept,
                    boundClass.overridesAccept(), subject);

            for (Method stub : boundClass.stubs()) {
                assertTrue(declares(sample, stub.getName(), stub.getParameterTypes()), subject + "." + stub.getName());
            }
        }

        assertEquals(new TreeSet<>(List.of("AbstractBuildingUnderground", "BuildingProperties",
                "BuildingUnderground", "BuildingUndergroundPart", "ElectricalAppliance",
                "EnergyPerformanceCertification", "Facility", "IndustrialBuilding", "IndustrialBuildingPart",
                "LightingFacility", "MovingConstruction", "SolarRoofSurface")), classes);

        Set<String> properties = new TreeSet<>();
        for (PropertyClass property : namespace.propertyClasses()) {
            Class<?> sample = Class.forName(property.className().reflectionName());
            properties.add(sample.getSimpleName());
            ParameterizedType superclass = (ParameterizedType) sample.getGenericSuperclass();
            assertEquals(superclass.getRawType().getTypeName(), switch (property.association()) {
                case INLINE -> "org.xmlobjects.gml.model.base.AbstractInlineProperty";
                case BY_VALUE_OR_REFERENCE -> "org.xmlobjects.gml.model.base.AbstractProperty";
                case FEATURE -> "org.xmlobjects.gml.model.feature.FeatureProperty";
                case BY_REFERENCE -> "org.xmlobjects.gml.model.base.AbstractReference";
                case NONE -> fail();
            }, sample.getSimpleName());
            assertEquals(superclass.getActualTypeArguments()[0].getTypeName(), property.target().reflectionName());
        }

        // unused property types such as IndustrialBuildingPropertyType produce no class
        assertEquals(new TreeSet<>(List.of("BuildingUndergroundPartProperty", "BuildingUndergroundProperty",
                "EnergyPerformanceCertificationProperty", "FacilityProperty", "SolarRoofSurfaceProperty")),
                properties);
    }

    @Test
    void mappingFileSetsLod(@org.junit.jupiter.api.io.TempDir Path dir) throws Exception {
        Path file = dir.resolve("mapping.json");
        Files.writeString(file, """
                {
                  "properties": {
                    "test:AbstractBuildingUndergroundType/lod0GenericGeometry": { "lod": 2 },
                    "test:AbstractBuildingUndergroundType/usage": { "lod": 1 },
                    "test:NoSuchType/foo": { "lod": 1 }
                  }
                }""");

        Report report = new Report();
        Binding binding = bind(Mapping.read(file), report);

        BoundClass type = (BoundClass) binding.namespaces().get(0).types().stream()
                .filter(t -> t.className().simpleName().equals("AbstractBuildingUnderground"))
                .findFirst().orElseThrow();
        BoundField geometry = type.fields().stream()
                .filter(f -> f.name().equals("lod0GenericGeometry"))
                .findFirst().orElseThrow();
        assertEquals(2, geometry.lod());

        assertTrue(report.getEntries().contains(new Report.Entry(Report.Level.WARNING,
                "test:AbstractBuildingUndergroundType/usage",
                "The LoD from the mapping file is ignored because the property is not a geometry property.")));
        assertTrue(report.getEntries().contains(new Report.Entry(Report.Level.ERROR, "test:NoSuchType/foo",
                "The mapping file entry matches no property of the schema.")));
    }

    @Test
    void mappingFileRejectsUnknownKeys(@org.junit.jupiter.api.io.TempDir Path dir) throws Exception {
        Path file = dir.resolve("mapping.json");
        Files.writeString(file, """
                { "properties": { "test:FacilityType/electricalPower": { "lood": 2 } } }""");
        assertThrows(java.io.IOException.class, () -> Mapping.read(file));
    }

    @Test
    void bindsSeveralNamespacesToSeparatePackages() {
        PropertyDef name = new PropertyDef("name", new Multiplicity(0, 1), new ValueRef.Simple(SimpleType.STRING),
                Association.NONE, null, null, List.of());
        ObjectType a = new ObjectType("Thing", false, new CoreRef("org.xmlobjects.gml.model.base.AbstractGML"),
                List.of(name), List.of());
        AdeModel twoNamespaces = new AdeModel("Two", "1.0", model.cityGMLVersion(), List.of(
                new AdeNamespace("urn:a", "a", null, List.of(a)),
                new AdeNamespace("urn:b", "b", null, List.of(a))));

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
        AdeModel entrySchema = new AdeModel("Two", "1.0", model.cityGMLVersion(), List.of(
                new AdeNamespace("urn:entry", null, null, List.of()),
                new AdeNamespace("urn:a", "a", null, List.of(a)),
                new AdeNamespace("urn:b", "b", null, List.of(a))));

        Report report = new Report();
        new Binder("org.example", Mapping.empty(), getClass().getClassLoader(), report).bind(entrySchema);
        assertEquals(List.of(), report.getEntries());
    }

    @Test
    void prefixComesFromTheMappingFileOrTheAdeName() throws Exception {
        AdeModel constructs = constructs();
        Report report = new Report();
        Binding binding = new Binder("org.example", constructsMapping(null), getClass().getClassLoader(), report)
                .bind(constructs);
        assertEquals("constructs", binding.namespaces().get(0).namespace().prefix());
        assertEquals("constructs", binding.model().namespaces().get(0).prefix());
        assertTrue(report.getEntries().contains(new Report.Entry(Report.Level.WARNING,
                "http://example.org/ade/constructs/2.0", "The schema declares no prefix for its target namespace. " +
                "Using constructs; set another one with \"namespaces\" in the mapping file.")));

        Report mapped = new Report();
        binding = new Binder("org.example", constructsMapping("c"), getClass().getClassLoader(), mapped)
                .bind(constructs);
        assertEquals("c", binding.namespaces().get(0).namespace().prefix());
        assertFalse(mapped.hasErrors(), () -> mapped.getEntries().toString());

        Report unknown = new Report();
        new Binder("org.example", new Mapping(Map.of("urn:none", new Mapping.NamespaceMapping("n")), Map.of()),
                getClass().getClassLoader(), unknown).bind(constructs);
        assertTrue(unknown.getEntries().contains(new Report.Entry(Report.Level.ERROR, "urn:none",
                "The mapping file entry matches no namespace of the schema.")));
    }

    @Test
    void mappingFileSetsMaxOccursOfHookPropertiesOnly() throws Exception {
        AdeModel constructs = constructs();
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
                "constructs:FacilityType/height", "maxOccurs in the mapping file is only allowed for hook " +
                "properties; the schema declares the multiplicity of this property.")),
                nonHook.getEntries()::toString);
    }

    private static AdeModel constructs() throws Exception {
        Report report = new Report();
        AdeModel constructs = new XsdFrontEnd(XmlObjectsSupertypeResolver.newInstance(), report).read(
                Path.of(BinderTest.class.getResource("/org/citygml4j/ade/generator/codegen/constructs_v2.xsd")
                        .toURI()), "Constructs");
        assertFalse(report.hasErrors(), () -> report.getEntries().toString());
        return constructs;
    }

    private static Mapping constructsMapping(String prefix) {
        return new Mapping(prefix != null ?
                Map.of("http://example.org/ade/constructs/2.0", new Mapping.NamespaceMapping(prefix)) :
                Map.of(),
                Map.of((prefix != null ? prefix : "constructs") + ":immissionPoints",
                        new Mapping.PropertyMapping(null, null, 1)));
    }

    @Test
    void stubsOnlyIsValidBoundaryForAbstractCoreClasses() throws Exception {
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
            types.add(new ObjectType("Ade" + type.getSimpleName() + types.size(), false, new CoreRef(type.getName()),
                    List.of(), List.of()));
        }

        Report report = new Report();
        new Binder("org.example", Mapping.empty(), getClass().getClassLoader(), report).bind(new AdeModel("All",
                "1.0", model.cityGMLVersion(), List.of(new AdeNamespace("urn:all", "all", null, types))));

        assertTrue(abstractClasses.size() > 20, () -> "Only " + abstractClasses.size() + " abstract classes.");
        assertFalse(report.hasErrors(), () -> report.getEntries().toString());
        Set<String> messages = report.getEntries().stream()
                .map(Report.Entry::message)
                .collect(Collectors.toCollection(TreeSet::new));
        assertEquals(Set.of("The method isValidBoundary inherited from org.citygml4j.core.model.core.AbstractSpace " +
                "gets a stub; edit it by hand."), messages);
    }

    private static boolean declares(Class<?> type, String name, Class<?>... parameterTypes) {
        try {
            type.getDeclaredMethod(name, parameterTypes);
            return true;
        } catch (NoSuchMethodException e) {
            return false;
        }
    }

    private static boolean isInterfaceMethod(Class<?> type, Method method) {
        for (Class<?> iface : type.getInterfaces()) {
            if (declares(iface, method.getName(), method.getParameterTypes())) {
                return true;
            }
        }

        return false;
    }
}
