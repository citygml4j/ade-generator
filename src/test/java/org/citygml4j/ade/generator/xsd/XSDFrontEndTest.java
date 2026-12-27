/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.xsd;

import org.citygml4j.ade.generator.TestResources;
import org.citygml4j.ade.generator.model.*;
import org.citygml4j.ade.generator.report.Report;
import org.citygml4j.ade.generator.resolve.SupertypeResolver;
import org.citygml4j.ade.generator.resolve.XMLObjectsSupertypeResolver;
import org.citygml4j.core.model.CityGMLVersion;
import org.junit.jupiter.api.Test;

import javax.xml.namespace.QName;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

import static org.citygml4j.ade.generator.xsd.TestADESchemaTest.TESTADE_NAMESPACE;
import static org.citygml4j.ade.generator.xsd.TestADESchemaTest.testADESchema;
import static org.junit.jupiter.api.Assertions.*;

class XSDFrontEndTest {
    private static final String CORE = "http://www.opengis.net/citygml/3.0";
    private static final String BLDG = "http://www.opengis.net/citygml/building/3.0";
    private static final String CON = "http://www.opengis.net/citygml/construction/3.0";
    private static final String GML = "http://www.opengis.net/gml/3.2";
    private static final String CONSTRUCTS = "http://example.org/ade/constructs";

    private static final Map<QName, String> CORE_CLASSES = Map.of(
            new QName(CORE, "AbstractOccupiedSpace"), "org.citygml4j.core.model.core.AbstractOccupiedSpace",
            new QName(CORE, "AbstractFeature"), "org.citygml4j.core.model.core.AbstractFeature",
            new QName(CORE, "Address"), "org.citygml4j.core.model.core.Address",
            new QName(BLDG, "ADEOfAbstractBuilding"), "org.citygml4j.core.model.building.ADEOfAbstractBuilding",
            new QName(BLDG, "Building"), "org.citygml4j.core.model.building.Building",
            new QName(BLDG, "BuildingPart"), "org.citygml4j.core.model.building.BuildingPart",
            new QName(CON, "OtherConstruction"), "org.citygml4j.core.model.construction.OtherConstruction",
            new QName(CON, "RoofSurface"), "org.citygml4j.core.model.construction.RoofSurface",
            new QName(GML, "AbstractObject"), "org.xmlobjects.gml.model.GMLObject",
            new QName(GML, "AbstractGML"), "org.xmlobjects.gml.model.base.AbstractGML");

    private static final SupertypeResolver<QName> RESOLVER =
            name -> Optional.ofNullable(CORE_CLASSES.get(name)).map(CoreRef::new);

    @Test
    void readsTestADE() throws Exception {
        Report report = new Report();
        ADEModel model = new XSDFrontEnd(XMLObjectsSupertypeResolver.newInstance(), report).read(testADESchema(), "TestADE");

        assertEquals(List.of(), report.getEntries());
        assertEquals("TestADE", model.name());
        assertEquals("2.0", model.version());
        assertEquals(CityGMLVersion.v3_0, model.cityGMLVersion());
        assertEquals(1, model.namespaces().size());

        ADENamespace namespace = model.namespaces().get(0);
        assertEquals(TESTADE_NAMESPACE, namespace.uri());
        assertEquals("test", namespace.prefix());
        assertEquals(testADESchema().toUri(), namespace.source());
        assertEquals(List.of("AbstractBuildingUnderground", "BuildingProperties", "BuildingUnderground",
                        "BuildingUndergroundPart", "ElectricalAppliance", "EnergyPerformanceCertification", "Facility",
                        "IndustrialBuilding", "IndustrialBuildingPart", "LightingFacility", "MovingConstruction",
                        "SolarRoofSurface"),
                namespace.types().stream().map(TypeDef::name).toList());

        ObjectType underground = objectType(namespace, "AbstractBuildingUnderground");
        assertTrue(underground.isAbstract());
        assertEquals(core("core.AbstractOccupiedSpace"), underground.supertype());
        assertEquals(List.of(
                property("class", 0, 1, gml("basictypes.Code"), Association.NONE, new QName(GML, "CodeType")),
                property("usage", 0, -1, gml("basictypes.Code"), Association.NONE, new QName(GML, "CodeType")),
                property("energyPerformanceCertification", 0, -1, ade("EnergyPerformanceCertification"),
                        Association.INLINE, test("EnergyPerformanceCertificationPropertyType")),
                property("lod0GenericGeometry", 0, 1,
                        new ValueRef.Core(new CoreRef("org.xmlobjects.gml.model.geometry.AbstractGeometry")),
                        Association.BY_VALUE_OR_REFERENCE,
                        new QName(GML, "GeometryPropertyType")),
                property("address", 0, -1, new ValueRef.Core(core("core.Address")),
                        Association.BY_VALUE_OR_REFERENCE, new QName(CORE, "AddressPropertyType")),
                property("equippedWith", 0, -1, ade("Facility"), Association.BY_VALUE_OR_REFERENCE, null),
                property("function", 0, -1, gml("basictypes.Code"), Association.NONE, new QName(GML, "CodeType"))),
                underground.properties());
        assertEquals(List.of(new TypeEncoding.XML(test("AbstractBuildingUnderground"),
                        test("AbstractBuildingUndergroundType"), new QName(CORE, "AbstractOccupiedSpace"),
                        new QName(CORE, "AbstractOccupiedSpace"))),
                underground.encodings());

        HookType hook = assertInstanceOf(HookType.class, type(namespace, "BuildingProperties"));
        assertEquals(core("building.ADEOfAbstractBuilding"), hook.supertype());
        assertFalse(hook.isAbstract());
        assertEquals(List.of(
                property("ownerName", 0, 1, new ValueRef.Simple(SimpleType.STRING), Association.NONE,
                        new QName("http://www.w3.org/2001/XMLSchema", "string")),
                property("energyPerformanceCertification", 1, 1, ade("EnergyPerformanceCertification"),
                        Association.INLINE, test("EnergyPerformanceCertificationPropertyType")),
                property("buildingUnderground", 0, -1, ade("BuildingUnderground"), Association.FEATURE, null),
                property("floorArea", 0, 1, gml("measures.Area"), Association.NONE, new QName(GML, "AreaType"))),
                hook.properties());

        ObjectType building = objectType(namespace, "BuildingUnderground");
        assertFalse(building.isAbstract());
        assertEquals(new ADERef(TESTADE_NAMESPACE, "AbstractBuildingUnderground"), building.supertype());
        assertEquals(List.of(property("consistsOf", 0, -1, ade("BuildingUndergroundPart"), Association.FEATURE,
                null)), building.properties());

        assertEquals(List.of(), objectType(namespace, "BuildingUndergroundPart").properties());
        assertEquals(new ADERef(TESTADE_NAMESPACE, "Facility"),
                objectType(namespace, "ElectricalAppliance").supertype());
        assertEquals(new ADERef(TESTADE_NAMESPACE, "Facility"),
                objectType(namespace, "LightingFacility").supertype());

        ObjectType certification = objectType(namespace, "EnergyPerformanceCertification");
        assertEquals(new CoreRef("org.xmlobjects.gml.model.GMLObject"), certification.supertype());
        assertEquals(List.of(new Multiplicity(1, -1), new Multiplicity(1, 1)),
                certification.properties().stream().map(PropertyDef::multiplicity).toList());

        ObjectType facility = objectType(namespace, "Facility");
        assertEquals(new CoreRef("org.xmlobjects.gml.model.base.AbstractGML"), facility.supertype());
        assertEquals(List.of(property("electricalPower", 1, 1, gml("basictypes.Measure"), Association.NONE,
                new QName(GML, "MeasureType"))), facility.properties());

        ObjectType industrialBuilding = objectType(namespace, "IndustrialBuilding");
        assertEquals(core("building.Building"), industrialBuilding.supertype());
        assertEquals(List.of(new TypeEncoding.XML(test("IndustrialBuilding"), test("IndustrialBuildingType"),
                new QName(BLDG, "Building"), new QName(BLDG, "Building"))), industrialBuilding.encodings());
        assertEquals(core("building.BuildingPart"), objectType(namespace, "IndustrialBuildingPart").supertype());

        ObjectType construction = objectType(namespace, "MovingConstruction");
        assertEquals(core("construction.OtherConstruction"), construction.supertype());
        assertEquals(List.of("remark", "coveredBy"),
                construction.properties().stream().map(PropertyDef::name).toList());
        assertEquals(new PropertyDef("coveredBy", new Multiplicity(0, -1), ade("SolarRoofSurface"),
                        Association.FEATURE, null, null, List.of(new PropertyEncoding.XML(test("coveredBy"), null))),
                construction.properties().get(1));
        assertEquals(core("construction.RoofSurface"), objectType(namespace, "SolarRoofSurface").supertype());
    }

    @Test
    void readsChoicesAndEnumerations() throws Exception {
        Report report = new Report();
        ADEModel model = new XSDFrontEnd(RESOLVER, report)
                .read(Path.of(getClass().getResource("/org/citygml4j/ade/generator/schemas/constructs.xsd").toURI()),
                        "Constructs");

        assertEquals("0.1", model.version());
        ADENamespace namespace = model.namespaces().get(0);
        assertEquals("ex", namespace.prefix());

        EnumType status = assertInstanceOf(EnumType.class, type(namespace, "Status"));
        assertEquals(List.of("isOnlyHeated", "unknown"), status.values());

        ObjectType thing = objectType(namespace, "Thing");
        assertEquals(core("core.AbstractFeature"), thing.supertype());

        ChoiceGroup first = new ChoiceGroup("choice1", 0);
        ChoiceGroup second = new ChoiceGroup("choice1", 1);
        assertEquals(List.of("status", "stringValue", "intValue", "uom", "tag"),
                thing.properties().stream().map(PropertyDef::name).toList());
        assertEquals(new ValueRef.ADE(new ADERef(CONSTRUCTS, "Status")), thing.properties().get(0).value());
        assertEquals(List.of(new Multiplicity(0, 1), new Multiplicity(0, 1), new Multiplicity(0, 1),
                        new Multiplicity(0, 1), new Multiplicity(0, -1)),
                thing.properties().stream().map(PropertyDef::multiplicity).toList());
        assertEquals(java.util.Arrays.asList(null, first, second, second, null),
                thing.properties().stream().map(PropertyDef::choice).toList());
        assertEquals(new ValueRef.Simple(SimpleType.INTEGER), thing.properties().get(2).value());
        assertEquals(new ValueRef.Simple(SimpleType.URI), thing.properties().get(3).value());

        assertEquals(List.of(
                        new Report.Entry(Report.Level.WARNING, "ex:ThingType",
                                "XML attributes are not supported and are skipped."),
                        new Report.Entry(Report.Level.ERROR, "ex:ThingType",
                                "Repeating choices are not supported."),
                        new Report.Entry(Report.Level.ERROR, "ex:ThingType/cityObject",
                                "Failed to resolve core:AbstractCityObject to a citygml4j class.")),
                report.getEntries());
    }

    @Test
    void readsHooksWithSubtypes() throws Exception {
        Report report = new Report();
        ADEModel model = new XSDFrontEnd(XMLObjectsSupertypeResolver.newInstance(), report)
                .read(Path.of(getClass().getResource("/org/citygml4j/ade/generator/schemas/hooks/hooks.xsd").toURI()),
                        "Hooks");
        assertEquals(List.of(), report.getEntries());

        String hooks = "http://example.org/ade/hooks";
        String base = "http://example.org/ade/hooks/base";
        assertEquals(List.of(hooks, base), model.namespaces().stream().map(ADENamespace::uri).toList());

        assertHook(model.namespaces().get(1), "Risk", true, core("core.ADEOfAbstractCityObject"));
        assertHook(model.namespaces().get(1), "FloodRisk", false, new ADERef(base, "Risk"));
        assertHook(model.namespaces().get(0), "TsunamiRisk", false, new ADERef(base, "FloodRisk"));
        assertHook(model.namespaces().get(0), "DamageRisk", true, new ADERef(base, "Risk"));
        assertHook(model.namespaces().get(0), "FireRisk", false, new ADERef(hooks, "DamageRisk"));
        assertHook(model.namespaces().get(0), "InstallationRisk", false, core("building.ADEOfBuildingInstallation"));
        assertEquals(new ValueRef.ADE(new ADERef(base, "FloodRisk")),
                objectType(model.namespaces().get(0), "Shelter").properties().getFirst().value());
    }

    private void assertHook(ADENamespace namespace, String name, boolean isAbstract, SuperRef supertype) {
        HookType hook = assertInstanceOf(HookType.class, type(namespace, name));
        assertEquals(isAbstract, hook.isAbstract(), name);
        assertEquals(supertype, hook.supertype(), name);
    }

    @Test
    void readsTaggedValuesWithoutTheShapeChangeNamespace() throws Exception {
        ADEModel model = new XSDFrontEnd(XMLObjectsSupertypeResolver.newInstance(), new Report())
                .read(TestResources.sample("energy/schema/Energy_ADE_3.0_beta7.xsd"), "Energy");
        ADENamespace namespace = model.namespaces().get(0);

        assertTrue(objectType(namespace, "WeatherStation").topLevel());
        assertFalse(objectType(namespace, "AbstractLibrary").topLevel());

        HookType hook = assertInstanceOf(HookType.class, type(namespace, "BuildingProperties"));
        Map<String, Multiplicity> multiplicities = hook.properties().stream()
                .collect(Collectors.toMap(PropertyDef::name, PropertyDef::multiplicity));
        assertEquals(new Multiplicity(0, 1), multiplicities.get("bdgIsProtected"));
        assertEquals(List.of(1, 2, 3, 2, 3), namespace.types().stream()
                .filter(ObjectType.class::isInstance)
                .flatMap(type -> ((ObjectType) type).properties().stream())
                .map(PropertyDef::lod)
                .filter(Objects::nonNull)
                .toList());
        assertEquals(new Multiplicity(0, -1), multiplicities.get("thermalZone"));
    }

    @Test
    void readsTheConstructsOfTheCityGML2Corpus() throws Exception {
        Report report = new Report();
        ADEModel model = new XSDFrontEnd(XMLObjectsSupertypeResolver.newInstance(), report)
                .read(Path.of(getClass().getResource("/org/citygml4j/ade/generator/schemas/constructs_v2.xsd").toURI()),
                        "Constructs");
        assertEquals(List.of(), report.getEntries());

        ADENamespace namespace = model.namespaces().get(0);
        assertNull(namespace.prefix());

        // hooks on the boundary surfaces of two modules get the module in front
        assertEquals(List.of("Facility", "Kind", "AbstractConstruction", "Tower", "_Plant", "Plant", "PowerPlant",
                        "Hazard", "FloodHazard", "CityObjectProperties", "BuildingProperties",
                        "BridgeBoundarySurfaceProperties", "TunnelBoundarySurfaceProperties"),
                namespace.types().stream().map(TypeDef::name).toList());
        assertEquals(new CoreRef("org.citygml4j.core.model.core.ADEOfAbstractThematicSurface"),
                ((HookType) type(namespace, "BridgeBoundarySurfaceProperties")).supertype());

        ObjectType facility = objectType(namespace, "Facility");
        assertEquals(new ValueRef.Simple(SimpleType.STRING), facility.properties().get(0).value());
        assertEquals(new ValueRef.Library("org.xmlobjects.gml.model.common.GenericElement"),
                facility.properties().get(1).value());
        assertEquals(new Multiplicity(0, -1), facility.properties().get(1).multiplicity());
        assertEquals(List.of(gml("deprecated.StringOrRef"), gml("geometry.DirectPosition"),
                        gml("geometry.complexes.GeometricComplexProperty")),
                facility.properties().subList(3, 6).stream().map(PropertyDef::value).toList());

        // only the element is abstract, not its type
        assertTrue(objectType(namespace, "Hazard").isAbstract());
        assertFalse(objectType(namespace, "FloodHazard").isAbstract());

        assertEquals(List.of("NOTDEFINED", "USERDEFINED"), ((EnumType) type(namespace, "Kind")).values());
    }

    @Test
    void readsReferencesAndRejectsArrays() throws Exception {
        Report report = new Report();
        ADEModel model = new XSDFrontEnd(XMLObjectsSupertypeResolver.newInstance(), report)
                .read(Path.of(getClass().getResource("/org/citygml4j/ade/generator/schemas/references.xsd").toURI()),
                        "References");

        String references = "http://example.org/ade/references";
        ADENamespace namespace = model.namespaces().get(0);
        assertEquals(List.of("Thing", "Other"), namespace.types().stream().map(TypeDef::name).toList());

        ObjectType thing = objectType(namespace, "Thing");
        assertEquals(List.of("relatedTo", "other", "space", "plain"),
                thing.properties().stream().map(PropertyDef::name).toList());
        assertEquals(List.of(
                        new ValueRef.Core(core("core.AbstractCityObject")),
                        new ValueRef.ADE(new ADERef(references, "Other")),
                        new ValueRef.Core(core("core.AbstractSpace")),
                        gml("base.Reference")),
                thing.properties().stream().map(PropertyDef::value).toList());
        assertEquals(List.of(Association.BY_REFERENCE, Association.BY_REFERENCE, Association.BY_REFERENCE,
                        Association.NONE),
                thing.properties().stream().map(PropertyDef::association).toList());
        assertEquals(new Multiplicity(0, -1), thing.properties().get(0).multiplicity());

        assertEquals(List.of(
                        new Report.Entry(Report.Level.ERROR, "ex:ThingType/surfaces",
                                "The property type gml:SurfaceArrayPropertyType has a repeating member element, " +
                                        "as GML array properties do. This is not supported."),
                        new Report.Entry(Report.Level.ERROR, "ex:ThingType/others",
                                "The property type ex:OtherArrayPropertyType has a repeating member element, " +
                                        "as GML array properties do. This is not supported.")),
                report.getEntries());
    }

    private static TypeDef type(ADENamespace namespace, String name) {
        return namespace.types().stream()
                .filter(type -> type.name().equals(name))
                .findFirst()
                .orElseThrow(() -> new AssertionError("No type " + name + "."));
    }

    private static ObjectType objectType(ADENamespace namespace, String name) {
        return assertInstanceOf(ObjectType.class, type(namespace, name));
    }

    private static PropertyDef property(String name, int min, int max, ValueRef value, Association association,
                                        QName type) {
        return new PropertyDef(name, new Multiplicity(min, max), value, association, null, null,
                List.of(new PropertyEncoding.XML(test(name), type)));
    }

    private static CoreRef core(String className) {
        return new CoreRef("org.citygml4j.core.model." + className);
    }

    private static ValueRef gml(String className) {
        return new ValueRef.Library("org.xmlobjects.gml.model." + className);
    }

    private static ValueRef ade(String name) {
        return new ValueRef.ADE(new ADERef(TESTADE_NAMESPACE, name));
    }

    private static QName test(String name) {
        return new QName(TESTADE_NAMESPACE, name);
    }
}
