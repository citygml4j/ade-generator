/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.roundtrip;

import org.citygml4j.core.model.ade.ADEProperty;
import org.citygml4j.core.model.bridge.Bridge;
import org.citygml4j.core.model.building.Building;
import org.citygml4j.core.model.core.AbstractCityObject;
import org.citygml4j.core.model.core.AbstractCityObjectProperty;
import org.citygml4j.core.model.core.AbstractFeature;
import org.citygml4j.core.model.core.AbstractFeatureProperty;
import org.citygml4j.core.model.core.CityModel;
import org.citygml4j.core.model.core.ExternalReference;
import org.citygml4j.core.model.generics.GenericUnoccupiedSpace;
import org.citygml4j.core.model.tunnel.Tunnel;
import org.citygml4j.xml.CityGMLContext;
import org.citygml4j.xml.reader.CityGMLReader;
import org.w3c.dom.Element;
import org.xmlobjects.gml.model.base.AbstractAssociation;
import org.xmlobjects.gml.model.base.AbstractGML;
import org.xmlobjects.gml.model.base.AbstractReference;
import org.xmlobjects.gml.model.base.Reference;
import org.xmlobjects.gml.model.basictypes.Code;
import org.xmlobjects.gml.model.basictypes.DoubleOrNilReason;
import org.xmlobjects.gml.model.common.GenericElement;
import org.xmlobjects.gml.model.geometry.AbstractGeometry;
import org.xmlobjects.gml.model.geometry.DirectPosition;
import org.xmlobjects.gml.model.geometry.DirectPositionList;
import org.xmlobjects.gml.model.geometry.aggregates.MultiCurve;
import org.xmlobjects.gml.model.geometry.aggregates.MultiPoint;
import org.xmlobjects.gml.model.geometry.aggregates.MultiSolid;
import org.xmlobjects.gml.model.geometry.aggregates.MultiSurface;
import org.xmlobjects.gml.model.geometry.complexes.CompositeCurve;
import org.xmlobjects.gml.model.geometry.complexes.CompositeSolid;
import org.xmlobjects.gml.model.geometry.complexes.CompositeSurface;
import org.xmlobjects.gml.model.geometry.complexes.GeometricComplexProperty;
import org.xmlobjects.gml.model.geometry.primitives.*;
import org.xmlobjects.gml.model.temporal.TimeIntervalLength;
import org.xmlobjects.gml.model.temporal.TimePeriod;
import org.xmlobjects.gml.model.temporal.TimePosition;
import org.xmlobjects.gml.model.valueobjects.QuantityExtent;
import tools.jackson.databind.json.JsonMapper;

import javax.xml.datatype.DatatypeFactory;
import javax.xml.datatype.Duration;
import javax.xml.namespace.QName;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.lang.reflect.*;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.*;
import java.util.function.Supplier;

// builds a city model holding every concrete class of a generated CityGML 2.0 ADE module; runs in the class loader
// of the module (see RoundTripRunner). The plan, written by SyntheticPlan, lists the classes with their fields,
// multiplicities, choices and element names; everything else is found by reflection. A class is filled with all
// its fields once per branch of its largest choice, later instances get only their required fields. Core objects
// that hold hooks, or that ADE properties point to, are read from small CityGML 2.0 snippets. CityGML 3.0 hooks name
// their target class, so their hosts are created directly.
class SyntheticData {
    // valid for xs:string, xs:anyURI and the UUID pattern of 3CIM
    static final String STRING = "5f2b8a1e-3c4d-4e5f-8a9b-0c1d2e3f4a5b";
    private static final String GML = "http://www.opengis.net/gml";
    private static final Map<String, String> PREFIXES = Map.ofEntries(
            Map.entry("http://www.opengis.net/citygml/2.0", "core"),
            Map.entry("http://www.opengis.net/citygml/building/2.0", "bldg"),
            Map.entry("http://www.opengis.net/citygml/bridge/2.0", "brid"),
            Map.entry("http://www.opengis.net/citygml/tunnel/2.0", "tun"),
            Map.entry("http://www.opengis.net/citygml/transportation/2.0", "tran"),
            Map.entry("http://www.opengis.net/citygml/cityfurniture/2.0", "frn"),
            Map.entry("http://www.opengis.net/citygml/vegetation/2.0", "veg"),
            Map.entry("http://www.opengis.net/citygml/waterbody/2.0", "wtr"),
            Map.entry("http://www.opengis.net/citygml/landuse/2.0", "luse"),
            Map.entry("http://www.opengis.net/citygml/cityobjectgroup/2.0", "grp"),
            Map.entry("http://www.opengis.net/citygml/generics/2.0", "gen"),
            Map.entry("http://www.opengis.net/citygml/relief/2.0", "dem"));

    private static final String RELIEF_FEATURE = "<dem:ReliefFeature%s><dem:lod>1</dem:lod><dem:reliefComponent>" +
            "<dem:MassPointRelief%s><dem:lod>1</dem:lod><dem:reliefPoints><gml:MultiPoint><gml:pointMember>" +
            "<gml:Point><gml:pos>1 2 3</gml:pos></gml:Point></gml:pointMember></gml:MultiPoint></dem:reliefPoints>" +
            "</dem:MassPointRelief></dem:reliefComponent></dem:ReliefFeature>";

    // objects holding hooks, by the hook's head; the object with the id "host" gets the hook
    private static final Map<String, String> HOSTS = Map.ofEntries(
            Map.entry("core:_GenericApplicationPropertyOfCityObject", "<bldg:Building gml:id=\"host\"/>"),
            Map.entry("bldg:_GenericApplicationPropertyOfAbstractBuilding", "<bldg:Building gml:id=\"host\"/>"),
            Map.entry("bldg:_GenericApplicationPropertyOfBuildingPart", "<bldg:Building><bldg:consistsOfBuildingPart>" +
                    "<bldg:BuildingPart gml:id=\"host\"/></bldg:consistsOfBuildingPart></bldg:Building>"),
            Map.entry("bldg:_GenericApplicationPropertyOfBoundarySurface", "<bldg:Building><bldg:boundedBy>" +
                    "<bldg:WallSurface gml:id=\"host\"/></bldg:boundedBy></bldg:Building>"),
            Map.entry("bldg:_GenericApplicationPropertyOfOpening", "<bldg:Building><bldg:boundedBy><bldg:WallSurface>" +
                    "<bldg:opening><bldg:Window gml:id=\"host\"/></bldg:opening></bldg:WallSurface></bldg:boundedBy>" +
                    "</bldg:Building>"),
            Map.entry("bldg:_GenericApplicationPropertyOfBuildingInstallation", "<bldg:Building>" +
                    "<bldg:outerBuildingInstallation><bldg:BuildingInstallation gml:id=\"host\"/>" +
                    "</bldg:outerBuildingInstallation></bldg:Building>"),
            Map.entry("bldg:_GenericApplicationPropertyOfIntBuildingInstallation", "<bldg:Building>" +
                    "<bldg:interiorBuildingInstallation><bldg:IntBuildingInstallation gml:id=\"host\"/>" +
                    "</bldg:interiorBuildingInstallation></bldg:Building>"),
            Map.entry("bldg:_GenericApplicationPropertyOfRoom", "<bldg:Building><bldg:interiorRoom>" +
                    "<bldg:Room gml:id=\"host\"/></bldg:interiorRoom></bldg:Building>"),
            Map.entry("bldg:_GenericApplicationPropertyOfBuildingFurniture", "<bldg:Building><bldg:interiorRoom>" +
                    "<bldg:Room><bldg:interiorFurniture><bldg:BuildingFurniture gml:id=\"host\"/>" +
                    "</bldg:interiorFurniture></bldg:Room></bldg:interiorRoom></bldg:Building>"),
            Map.entry("brid:_GenericApplicationPropertyOfAbstractBridge", "<brid:Bridge gml:id=\"host\"/>"),
            Map.entry("brid:_GenericApplicationPropertyOfBoundarySurface", "<brid:Bridge><brid:boundedBy>" +
                    "<brid:WallSurface gml:id=\"host\"/></brid:boundedBy></brid:Bridge>"),
            Map.entry("tun:_GenericApplicationPropertyOfAbstractTunnel", "<tun:Tunnel gml:id=\"host\"/>"),
            Map.entry("tun:_GenericApplicationPropertyOfBoundarySurface", "<tun:Tunnel><tun:boundedBy>" +
                    "<tun:WallSurface gml:id=\"host\"/></tun:boundedBy></tun:Tunnel>"),
            Map.entry("tun:_GenericApplicationPropertyOfInteriorWallSurface", "<tun:Tunnel><tun:interiorHollowSpace>" +
                    "<tun:HollowSpace><tun:boundedBy><tun:InteriorWallSurface gml:id=\"host\"/></tun:boundedBy>" +
                    "</tun:HollowSpace></tun:interiorHollowSpace></tun:Tunnel>"),
            Map.entry("veg:_GenericApplicationPropertyOfVegetationObject",
                    "<veg:SolitaryVegetationObject gml:id=\"host\"/>"),
            Map.entry("dem:_GenericApplicationPropertyOfReliefFeature",
                    RELIEF_FEATURE.formatted(" gml:id=\"host\"", "")),
            Map.entry("dem:_GenericApplicationPropertyOfReliefComponent",
                    RELIEF_FEATURE.formatted("", " gml:id=\"host\"")),
            Map.entry("tran:_GenericApplicationPropertyOfTransportationObject", "<tran:Road gml:id=\"host\"/>"),
            Map.entry("tran:_GenericApplicationPropertyOfTrafficArea", "<tran:Road><tran:trafficArea>" +
                    "<tran:TrafficArea gml:id=\"host\"/></tran:trafficArea></tran:Road>"));

    // objects holding CityGML 3.0 hooks of abstract classes
    private static final List<Class<? extends AbstractFeature>> HOSTS_3 = List.of(Building.class, Bridge.class,
            Tunnel.class);

    // core objects for properties of the ADE, tried in this order
    private static final List<String> CORE_SAMPLES = List.of(
            "<bldg:Building gml:id=\"host\"/>",
            "<bldg:Building><bldg:boundedBy><bldg:WallSurface gml:id=\"host\"/></bldg:boundedBy></bldg:Building>",
            "<bldg:Building><bldg:address><core:Address gml:id=\"host\"><core:xalAddress>" +
                    "<xAL:AddressDetails><xAL:Country><xAL:CountryName>" + STRING + "</xAL:CountryName>" +
                    "</xAL:Country></xAL:AddressDetails></core:xalAddress></core:Address></bldg:address>" +
                    "</bldg:Building>",
            "<frn:CityFurniture><frn:lod1ImplicitRepresentation><core:ImplicitGeometry gml:id=\"host\">" +
                    "<core:transformationMatrix>1 0 0 0 0 1 0 0 0 0 1 0 0 0 0 1</core:transformationMatrix>" +
                    "<core:relativeGMLGeometry><gml:Point><gml:pos>0 0 0</gml:pos></gml:Point>" +
                    "</core:relativeGMLGeometry><core:referencePoint><gml:Point><gml:pos>1 2 3</gml:pos>" +
                    "</gml:Point></core:referencePoint></core:ImplicitGeometry></frn:lod1ImplicitRepresentation>" +
                    "</frn:CityFurniture>");

    // core objects that only CityGML 3.0 has
    private static final List<Class<? extends AbstractFeature>> CORE_OBJECTS_3 = List.of(
            GenericUnoccupiedSpace.class);

    private static final List<Supplier<?>> GML_OBJECTS = List.of(
            () -> new Solid(new Shell(List.of(new SurfaceProperty(polygon())))),
            () -> new CompositeSolid(List.of(new SolidProperty(new Solid(new Shell(List.of(
                    new SurfaceProperty(polygon()))))))),
            () -> new MultiSolid(List.of(new SolidProperty(new Solid(new Shell(List.of(
                    new SurfaceProperty(polygon()))))))),
            () -> new MultiSurface(List.of(new SurfaceProperty(polygon()))),
            () -> new CompositeSurface(List.of(new SurfaceProperty(polygon()))),
            SyntheticData::polygon,
            () -> new MultiCurve(List.of(new CurveProperty(lineString()))),
            () -> new CompositeCurve(List.of(new CurveProperty(lineString()))),
            SyntheticData::lineString,
            () -> new MultiPoint(List.of(new PointProperty(new Point(new DirectPosition(1, 2, 3))))),
            () -> new Point(new DirectPosition(1, 2, 3)),
            () -> new PolygonPatch(new AbstractRingProperty(new LinearRing(new DirectPositionList(0, 0, 0, 1, 0, 0,
                    1, 1, 0, 0, 0, 0)))),
            () -> new ExternalReference(STRING),
            () -> new TimePeriod(new TimePosition("2020-01-01"), new TimePosition("2020-12-31")));

    private final CityGMLContext context;
    private final List<ClassPlan> plans = new ArrayList<>();
    private final Map<Class<?>, ClassPlan> byClass = new LinkedHashMap<>();
    private final Map<Class<?>, Integer> fullFills = new HashMap<>();
    private final Deque<Class<?>> path = new ArrayDeque<>();
    private final Map<Class<?>, Set<Class<?>>> reachable = new HashMap<>();
    private final CityModel cityModel = new CityModel();
    private Set<Class<?>> unfilled = Set.of();

    // listContent: a list of simple values in one element, for example gml:integerList
    record FieldPlan(String name, String getter, String setter, boolean list, boolean listContent, int min,
                     String choice, int branch, String element) {
    }

    record ClassPlan(String className, String hookHead, List<FieldPlan> fields) {
    }

    record Plan(List<ClassPlan> classes) {
    }

    SyntheticData(CityGMLContext context, String plan) throws Exception {
        this.context = context;
        ClassLoader loader = SyntheticData.class.getClassLoader();
        for (ClassPlan classPlan : JsonMapper.builder().build().readValue(plan, Plan.class).classes()) {
            plans.add(classPlan);
            byClass.put(loader.loadClass(classPlan.className()), classPlan);
        }
    }

    AbstractFeature build() throws Exception {
        for (ClassPlan classPlan : plans) {
            Class<?> type = SyntheticData.class.getClassLoader().loadClass(classPlan.className());
            if (Modifier.isAbstract(type.getModifiers())) {
                continue;
            }

            while (fullFills.getOrDefault(type, 0) < needed(type)) {
                if (!add(classPlan, type)) {
                    // only reachable through properties of other classes
                    break;
                }
            }
        }

        // a property with one value holds one subclass or branch at a time, so its owners are created again
        for (ClassPlan classPlan : plans) {
            Class<?> type = SyntheticData.class.getClassLoader().loadClass(classPlan.className());
            for (int i = 0; i < 20 && !Modifier.isAbstract(type.getModifiers()); i++) {
                unfilled = unfilled();
                if (!reachesUnfilled(type) || !add(classPlan, type)) {
                    break;
                }
            }
        }

        return cityModel;
    }

    private boolean add(ClassPlan classPlan, Class<?> type) throws Exception {
        if (classPlan.hookHead() != null) {
            Object hook = create(type);
            AbstractFeature host = host(classPlan.hookHead());
            host.addADEProperty((ADEProperty) hook);
        } else if (ADEProperty.class.isAssignableFrom(type)) {
            ADEProperty hook = (ADEProperty) create(type);
            AbstractFeature host = host(hook.getTargetType());
            host.addADEProperty(hook);
            if (host instanceof AbstractCityObject cityObject) {
                cityModel.getCityObjectMembers().add(new AbstractCityObjectProperty(cityObject));
            } else {
                cityModel.getFeatureMembers().add(new AbstractFeatureProperty(host));
            }
        } else if (AbstractCityObject.class.isAssignableFrom(type)) {
            cityModel.getCityObjectMembers().add(new AbstractCityObjectProperty((AbstractCityObject) create(type)));
        } else if (AbstractFeature.class.isAssignableFrom(type)) {
            cityModel.getFeatureMembers().add(new AbstractFeatureProperty((AbstractFeature) create(type)));
        } else {
            return false;
        }

        return true;
    }

    private Set<Class<?>> unfilled() {
        Set<Class<?>> result = new HashSet<>();
        for (Class<?> type : byClass.keySet()) {
            if (!Modifier.isAbstract(type.getModifiers()) && fullFills.getOrDefault(type, 0) < needed(type)) {
                result.add(type);
            }
        }

        return result;
    }

    private boolean reachesUnfilled(Class<?> type) throws Exception {
        return !unfilled.isEmpty() && !Collections.disjoint(reachable(type), unfilled);
    }

    // the concrete classes an object can hold, directly or through other objects
    private Set<Class<?>> reachable(Class<?> type) throws Exception {
        Set<Class<?>> result = reachable.get(type);
        if (result == null) {
            result = new HashSet<>();
            Deque<Class<?>> queue = new ArrayDeque<>(List.of(type));
            while (!queue.isEmpty()) {
                for (Class<?> current = queue.pop(); byClass.containsKey(current); current = current.getSuperclass()) {
                    for (FieldPlan field : byClass.get(current).fields()) {
                        Class<?> target = adeTarget(valueType(current.getMethod(field.getter()), field));
                        for (Class<?> subclass : target != null ? subclasses(target) : List.<Class<?>>of()) {
                            if (result.add(subclass)) {
                                queue.push(subclass);
                            }
                        }
                    }
                }
            }

            reachable.put(type, result);
        }

        return result;
    }

    private Type valueType(Method getter, FieldPlan field) {
        return field.list() ?
                ((ParameterizedType) getter.getGenericReturnType()).getActualTypeArguments()[0] :
                getter.getGenericReturnType();
    }

    // a hook is held by its host, which is added to the city model as the snippet's top-level object
    private AbstractFeature host(String headName) throws Exception {
        QName name = QName.valueOf(headName);
        String prefix = PREFIXES.get(name.getNamespaceURI());
        if (prefix == null) {
            throw new IllegalStateException("No CityGML 2.0 module for the hook head " + headName);
        }

        String snippet = HOSTS.get(prefix + ":" + name.getLocalPart());
        if (snippet == null) {
            // _GenericApplicationPropertyOf<X> of a concrete top-level object
            String owner = name.getLocalPart().substring("_GenericApplicationPropertyOf".length());
            snippet = "<" + prefix + ":" + owner + " gml:id=\"host\"/>";
        }

        Object[] read = readSnippet(snippet);
        cityModel.getCityObjectMembers().add(new AbstractCityObjectProperty((AbstractCityObject) read[0]));
        return (AbstractFeature) read[1];
    }

    private AbstractFeature host(Class<? extends AbstractFeature> target) throws Exception {
        Class<? extends AbstractFeature> type = !Modifier.isAbstract(target.getModifiers()) ? target : HOSTS_3.stream()
                .filter(target::isAssignableFrom)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("No host for hooks of " + target.getName()));
        return type.getConstructor().newInstance();
    }

    private int needed(Class<?> type) {
        ClassPlan plan = byClass.get(type);
        if (plan == null) {
            return 0;
        }

        Map<String, Set<Integer>> branches = new HashMap<>();
        for (Class<?> current = type; byClass.containsKey(current); current = current.getSuperclass()) {
            for (FieldPlan field : byClass.get(current).fields()) {
                if (field.choice() != null) {
                    branches.computeIfAbsent(current.getName() + "#" + field.choice(), k -> new HashSet<>())
                            .add(field.branch());
                }
            }
        }

        return Math.max(1, branches.values().stream().mapToInt(Set::size).max().orElse(1));
    }

    private Object create(Class<?> type) throws Exception {
        type = concrete(type);
        if (path.size() > 100) {
            throw new IllegalStateException("The required properties of " + type.getName() + " nest too deeply: " +
                    path);
        }

        Object object = type.getConstructor().newInstance();
        int fill = fullFills.getOrDefault(type, 0);
        boolean full = fill < needed(type) || reachesUnfilled(type);
        if (full) {
            fullFills.put(type, fill + 1);
        }

        path.push(type);
        try {
            List<Class<?>> chain = new ArrayList<>();
            for (Class<?> current = type; byClass.containsKey(current); current = current.getSuperclass()) {
                chain.addFirst(current);
            }

            for (Class<?> current : chain) {
                fill(object, current, byClass.get(current), full, fill);
            }
        } finally {
            path.pop();
        }

        return object;
    }

    private void fill(Object object, Class<?> type, ClassPlan plan, boolean full, int fill) throws Exception {
        Map<String, Integer> branchCounts = new HashMap<>();
        for (FieldPlan field : plan.fields()) {
            if (field.choice() != null) {
                branchCounts.merge(field.choice(), field.branch() + 1, Math::max);
            }
        }

        for (FieldPlan field : plan.fields()) {
            boolean required = field.min() > 0;
            if (field.choice() != null) {
                // one branch of each choice, a different one on each full fill
                int branch = (full ? fill : 0) % branchCounts.get(field.choice());
                if (field.branch() != branch) {
                    continue;
                }

                required = true;
            }

            if (!full && !required) {
                continue;
            }

            Method getter = type.getMethod(field.getter());
            Type valueType = valueType(getter, field);
            Class<?> target = adeTarget(valueType);
            boolean byReference = false;
            if (!required && target != null && path.contains(concrete(target))) {
                // a property of the object's own type is written as a reference, if it can be one
                if (!byReference(raw(valueType))) {
                    continue;
                }

                byReference = true;
            }

            if (field.list() && !field.listContent()) {
                @SuppressWarnings("unchecked")
                List<Object> list = (List<Object>) getter.invoke(object);
                int items = Math.max(1, field.min());
                if (target != null) {
                    // one item for each full fill still needed by the target's classes
                    items = Math.max(items, subclasses(target).stream()
                            .filter(subclass -> !path.contains(subclass))
                            .mapToInt(subclass -> Math.max(0, needed(subclass) - fullFills.getOrDefault(subclass, 0)))
                            .sum());
                }

                for (int i = 0; i < items; i++) {
                    list.add(byReference ? reference(valueType) : value(valueType, field));
                }
            } else {
                Object value = byReference ? reference(valueType) : value(valueType, field);
                value = field.list() ? List.of(value) : value;
                type.getMethod(field.setter(), getter.getReturnType()).invoke(object, value);
            }
        }
    }

    private Object value(Type valueType, FieldPlan field) throws Exception {
        Class<?> type = raw(valueType);
        if (type == String.class) {
            return STRING;
        } else if (type == Integer.class) {
            return 1;
        } else if (type == Double.class) {
            return 0.5;
        } else if (type == Boolean.class) {
            return Boolean.TRUE;
        } else if (type == LocalDate.class) {
            return LocalDate.of(2020, 1, 1);
        } else if (type == OffsetDateTime.class) {
            return OffsetDateTime.of(2020, 1, 1, 12, 0, 0, 0, ZoneOffset.UTC);
        } else if (type == Duration.class) {
            return DatatypeFactory.newInstance().newDuration("P1D");
        } else if (type.isEnum()) {
            return type.getEnumConstants()[0];
        } else if (type == GenericElement.class) {
            QName name = QName.valueOf(field.element());
            Element element = DocumentBuilderFactory.newInstance().newDocumentBuilder().newDocument()
                    .createElementNS(name.getNamespaceURI(), "ade:" + name.getLocalPart());
            element.setTextContent(STRING);
            return GenericElement.of(element);
        } else if (byClass.containsKey(type)) {
            return create(type);
        } else if (AbstractReference.class.isAssignableFrom(type) || type == Reference.class) {
            return type.getConstructor(String.class).newInstance("#" + STRING);
        } else if (type == Code.class) {
            return new Code(STRING);
        } else if (type == DirectPosition.class) {
            return new DirectPosition(1, 2, 3);
        } else if (type == GeometricComplexProperty.class) {
            return new GeometricComplexProperty(new CompositeCurve(List.of(new CurveProperty(lineString()))));
        } else if (type == QuantityExtent.class) {
            return new QuantityExtent(List.of(new DoubleOrNilReason(0.5), new DoubleOrNilReason(1.5)), "m");
        } else if (type == TimeIntervalLength.class) {
            return new TimeIntervalLength(1.0, "day");
        } else if (AbstractGeometry.class.isAssignableFrom(type)) {
            return geometry(type);
        }

        // property classes hold their object
        for (Constructor<?> constructor : type.getConstructors()) {
            Class<?>[] parameters = constructor.getParameterTypes();
            if (parameters.length == 2 && parameters[0] == Double.class && parameters[1] == String.class) {
                return constructor.newInstance(0.5, "m");
            } else if (parameters.length == 2 && parameters[0] == List.class && parameters[1] == String.class) {
                return constructor.newInstance(List.of(0.5), "m");
            }
        }

        for (Constructor<?> constructor : type.getConstructors()) {
            Class<?>[] parameters = constructor.getParameterTypes();
            if (parameters.length == 1 && parameters[0] != String.class && !parameters[0].isPrimitive()
                    && !parameters[0].isInterface() && !isAttributes(parameters[0])) {
                Object object = object(constructor.getGenericParameterTypes()[0], field);
                if (object != null) {
                    return constructor.newInstance(object);
                }
            }
        }

        for (Constructor<?> constructor : type.getConstructors()) {
            if (constructor.getParameterCount() == 1 && constructor.getParameterTypes()[0] == String.class
                    && !AbstractAssociation.class.isAssignableFrom(type)) {
                return constructor.newInstance(STRING);
            }
        }

        try {
            Method fromList = type.getMethod("fromList", List.class);
            return fromList.invoke(null, List.of(0.5, 0.5, 0.5, 0.5).subList(0,
                    type.getSimpleName().contains("Opacity") ? 4 : 3));
        } catch (NoSuchMethodException e) {
            throw new IllegalStateException("No sample value for " + type.getName() + " (" + field.name() + ")");
        }
    }

    private boolean byReference(Class<?> type) {
        try {
            type.getConstructor(String.class);
            return AbstractAssociation.class.isAssignableFrom(type);
        } catch (NoSuchMethodException e) {
            return false;
        }
    }

    private Object reference(Type valueType) throws Exception {
        return raw(valueType).getConstructor(String.class).newInstance("#" + STRING);
    }

    private boolean isAttributes(Class<?> type) {
        return type.getSimpleName().equals("AssociationAttributes");
    }

    // the object of a property: an ADE object, a geometry, a time object or a core object; null if there is no
    // sample, so that another constructor of the property can be tried
    private Object object(Type type, FieldPlan field) throws Exception {
        Class<?> raw = raw(type);
        if (byClass.containsKey(raw)) {
            return create(raw);
        }

        for (Supplier<?> supplier : GML_OBJECTS) {
            Object object = supplier.get();
            if (raw.isInstance(object)) {
                return object;
            }
        }

        for (String snippet : CORE_SAMPLES) {
            Object[] read = readSnippet(snippet);
            if (raw.isInstance(read[1])) {
                return read[1];
            }
        }

        for (Class<? extends AbstractFeature> core : CORE_OBJECTS_3) {
            if (raw.isAssignableFrom(core)) {
                return core.getConstructor().newInstance();
            }
        }

        return null;
    }

    private Object geometry(Class<?> type) {
        for (Supplier<?> supplier : GML_OBJECTS) {
            Object geometry = supplier.get();
            if (type.isInstance(geometry)) {
                return geometry;
            }
        }

        throw new IllegalStateException("No sample geometry for " + type.getName());
    }

    // the top-level object of the snippet and the object with the id "host"
    private Object[] readSnippet(String snippet) throws Exception {
        StringBuilder document = new StringBuilder("<core:CityModel");
        PREFIXES.forEach((namespace, prefix) -> document.append(" xmlns:").append(prefix).append("=\"")
                .append(namespace).append('"'));
        document.append(" xmlns:gml=\"").append(GML).append('"')
                .append(" xmlns:xAL=\"urn:oasis:names:tc:ciq:xsdschema:xAL:2.0\"><core:cityObjectMember>")
                .append(snippet)
                .append("</core:cityObjectMember></core:CityModel>");

        CityModel model;
        try (CityGMLReader reader = context.createCityGMLInputFactory().createCityGMLReader(
                new ByteArrayInputStream(document.toString().getBytes(StandardCharsets.UTF_8)))) {
            model = (CityModel) reader.next();
        }

        AbstractCityObject top = model.getCityObjectMembers().getFirst().getObject();
        AbstractGML host = find(top, Collections.newSetFromMap(new IdentityHashMap<>()));
        if (host == null) {
            throw new IllegalStateException("No object with the id host in " + snippet);
        }

        host.setId(null);

        return new Object[]{top, host};
    }

    private AbstractGML find(Object object, Set<Object> visited) throws IllegalAccessException {
        if (object == null || !visited.add(object)) {
            return null;
        } else if (object instanceof AbstractGML gml && "host".equals(gml.getId())) {
            return gml;
        } else if (object instanceof Collection<?> collection) {
            for (Object element : collection) {
                AbstractGML found = find(element, visited);
                if (found != null) {
                    return found;
                }
            }

            return null;
        } else if (!object.getClass().getName().startsWith("org.")) {
            return null;
        }

        for (Class<?> type = object.getClass(); type != null && type.getName().startsWith("org.");
             type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) {
                if (!Modifier.isStatic(field.getModifiers()) && !field.getName().equals("parent")) {
                    field.setAccessible(true);
                    AbstractGML found = find(field.get(object), visited);
                    if (found != null) {
                        return found;
                    }
                }
            }
        }

        return null;
    }

    // the ADE class whose object the value holds; references hold none
    private Class<?> adeTarget(Type valueType) {
        Class<?> type = raw(valueType);
        if (byClass.containsKey(type)) {
            return type;
        } else if (AbstractReference.class.isAssignableFrom(type)) {
            return null;
        }

        for (Constructor<?> constructor : type.getConstructors()) {
            Class<?>[] parameters = constructor.getParameterTypes();
            if (parameters.length == 1 && byClass.containsKey(parameters[0])) {
                return parameters[0];
            }
        }

        return null;
    }

    private List<Class<?>> subclasses(Class<?> type) {
        return byClass.keySet().stream()
                .filter(candidate -> type.isAssignableFrom(candidate)
                        && !Modifier.isAbstract(candidate.getModifiers()))
                .toList();
    }

    // the concrete class to create: one that still needs a full fill, else one that holds such a class, else the type
    // itself or its first subclass; subclasses of a concrete type are only used once the other classes are filled
    private Class<?> concrete(Class<?> type) throws Exception {
        boolean isAbstract = Modifier.isAbstract(type.getModifiers());
        if (!isAbstract && unfilled.isEmpty()) {
            return type;
        }

        List<Class<?>> subclasses = subclasses(type);
        if (subclasses.isEmpty()) {
            throw new IllegalStateException("No concrete subclass of " + type.getName());
        }

        for (Class<?> subclass : subclasses) {
            if (fullFills.getOrDefault(subclass, 0) < needed(subclass) && !path.contains(subclass)) {
                return subclass;
            }
        }

        for (Class<?> subclass : subclasses) {
            if (reachesUnfilled(subclass) && !path.contains(subclass)) {
                return subclass;
            }
        }

        return isAbstract ? subclasses.getFirst() : type;
    }

    private static Class<?> raw(Type type) {
        return switch (type) {
            case Class<?> c -> c;
            case ParameterizedType p -> (Class<?>) p.getRawType();
            case WildcardType w -> raw(w.getUpperBounds()[0]);
            case TypeVariable<?> v -> raw(v.getBounds()[0]);
            default -> throw new IllegalArgumentException("Unsupported type " + type);
        };
    }

    private static Polygon polygon() {
        return new Polygon(new LinearRing(new DirectPositionList(0, 0, 0, 1, 0, 0, 1, 1, 0, 0, 0, 0)));
    }

    private static LineString lineString() {
        return new LineString(new DirectPositionList(0, 0, 0, 1, 1, 1));
    }
}
