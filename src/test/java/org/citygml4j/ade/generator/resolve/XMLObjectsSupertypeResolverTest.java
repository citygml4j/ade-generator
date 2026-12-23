/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.resolve;

import org.citygml4j.ade.generator.model.CoreRef;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import javax.xml.namespace.QName;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

class XMLObjectsSupertypeResolverTest {
    private static final String CORE = "http://www.opengis.net/citygml/3.0";
    private static final String BLDG = "http://www.opengis.net/citygml/building/3.0";
    private static final String CON = "http://www.opengis.net/citygml/construction/3.0";
    private static final String GML = "http://www.opengis.net/gml/3.2";

    private static XMLObjectsSupertypeResolver resolver;

    @BeforeAll
    static void createResolver() throws Exception {
        resolver = XMLObjectsSupertypeResolver.newInstance();
    }

    @Test
    void resolvesConcreteElementsThroughBuilders() {
        assertResolves(BLDG, "Building", "org.citygml4j.core.model.building.Building");
        assertResolves(BLDG, "BuildingPart", "org.citygml4j.core.model.building.BuildingPart");
        assertResolves(CON, "OtherConstruction", "org.citygml4j.core.model.construction.OtherConstruction");
        assertResolves(CON, "RoofSurface", "org.citygml4j.core.model.construction.RoofSurface");
        assertResolves(CORE, "Address", "org.citygml4j.core.model.core.Address");
        assertResolves(GML, "MultiSurface", "org.xmlobjects.gml.model.geometry.aggregates.MultiSurface");
    }

    @Test
    void resolvesAbstractElementsThroughPackages() {
        assertResolves(CORE, "AbstractOccupiedSpace", "org.citygml4j.core.model.core.AbstractOccupiedSpace");
        assertResolves(CORE, "AbstractCityObject", "org.citygml4j.core.model.core.AbstractCityObject");
        assertResolves(CORE, "AbstractFeature", "org.citygml4j.core.model.core.AbstractFeature");
        assertResolves(BLDG, "ADEOfAbstractBuilding", "org.citygml4j.core.model.building.ADEOfAbstractBuilding");
        assertResolves(GML, "AbstractGeometry", "org.xmlobjects.gml.model.geometry.AbstractGeometry");
        assertResolves(GML, "AbstractSurface", "org.xmlobjects.gml.model.geometry.primitives.AbstractSurface");
    }

    @Test
    void resolvesGMLRoots() {
        assertResolves(GML, "AbstractObject", "org.xmlobjects.gml.model.GMLObject");
        assertResolves(GML, "AbstractGML", "org.xmlobjects.gml.model.base.AbstractGML");
        assertResolves(GML, "AbstractFeature", "org.xmlobjects.gml.model.feature.AbstractFeature");
    }

    @Test
    void resolvesCityGML2Elements() {
        String core = "http://www.opengis.net/citygml/2.0";
        String bldg = "http://www.opengis.net/citygml/building/2.0";
        String gml = "http://www.opengis.net/gml";
        assertResolves(bldg, "Building", "org.citygml4j.core.model.building.Building");
        assertResolves(bldg, "_AbstractBuilding", "org.citygml4j.core.model.building.AbstractBuilding");
        assertResolves(core, "_CityObject", "org.citygml4j.core.model.core.AbstractCityObject");
        assertResolves(gml, "_Geometry", "org.xmlobjects.gml.model.geometry.AbstractGeometry");
        assertResolves(gml, "_Feature", "org.citygml4j.core.model.core.AbstractFeature");
    }

    // abstract 2.0 elements without a 3.0 class of the same name resolve through the type bound of their adapter
    @Test
    void resolvesCityGML2ElementsThroughAdapters() {
        String core = "http://www.opengis.net/citygml/2.0";
        String bldg = "http://www.opengis.net/citygml/building/2.0";
        assertResolves(core, "_Site", "org.citygml4j.core.model.construction.AbstractConstruction");
        assertResolves(bldg, "_BoundarySurface", "org.citygml4j.core.model.core.AbstractThematicSurface");
        assertResolves(bldg, "_Opening", "org.citygml4j.core.model.construction.AbstractFillingSurface");
        assertResolves("http://www.opengis.net/citygml/transportation/2.0", "_TransportationObject",
                "org.citygml4j.core.model.transportation.AbstractTransportationSpace");
        assertResolves("http://www.opengis.net/citygml/waterbody/2.0", "_WaterBoundarySurface",
                "org.citygml4j.core.model.core.AbstractThematicSurface");
        assertResolves(bldg, "RoofSurface", "org.citygml4j.core.model.construction.RoofSurface");
    }

    @Test
    void resolvesCityGML2Hooks() {
        assertResolvesHook("building/2.0", "AbstractBuilding", "building.ADEOfAbstractBuilding");
        assertResolvesHook("2.0", "CityObject", "core.ADEOfAbstractCityObject");
        assertResolvesHook("2.0", "Site", "construction.ADEOfAbstractConstruction");
        assertResolvesHook("building/2.0", "BoundarySurface", "core.ADEOfAbstractThematicSurface");
        assertResolvesHook("building/2.0", "Window", "construction.ADEOfWindowSurface");
        assertResolvesHook("building/2.0", "IntBuildingInstallation", "building.ADEOfBuildingInstallation");
        assertResolvesHook("building/2.0", "Room", "building.ADEOfBuildingRoom");
        assertResolvesHook("transportation/2.0", "TransportationComplex",
                "deprecated.transportation.ADEOfTransportationComplex");
        assertResolvesHook("relief/2.0", "TinRelief", "relief.ADEOfTINRelief");
        assertResolvesHook("waterbody/2.0", "WaterObject", "waterbody.ADEOfWaterBody");
        assertResolvesHook("waterbody/2.0", "WaterClosureSurface", "core.ADEOfClosureSurface");
        assertEquals(Optional.empty(), resolver.resolveHook(hook("appearance/2.0", "TexCoordList")));
        assertEquals(Optional.empty(), resolver.resolveHook(new QName(BLDG, "ADEOfAbstractBuilding")));
    }

    @Test
    void doesNotResolveUnknownElements() {
        assertEquals(Optional.empty(), resolver.resolve(new QName(BLDG, "NoSuchElement")));
        assertEquals(Optional.empty(), resolver.resolve(new QName("http://example.org/unknown", "Building")));
    }

    private static void assertResolvesHook(String module, String owner, String className) {
        assertEquals(Optional.of(new CoreRef("org.citygml4j.core.model." + className)),
                resolver.resolveHook(hook(module, owner)), owner);
    }

    private static QName hook(String module, String owner) {
        return new QName("http://www.opengis.net/citygml/" + module, "_GenericApplicationPropertyOf" + owner);
    }

    private static void assertResolves(String namespace, String name, String className) {
        assertEquals(Optional.of(new CoreRef(className)), resolver.resolve(new QName(namespace, name)),
                namespace + " " + name);
    }
}
