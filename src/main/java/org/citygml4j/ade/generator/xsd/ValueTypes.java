/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.xsd;

import org.citygml4j.ade.generator.model.SimpleType;
import org.citygml4j.ade.generator.model.ValueRef;

import javax.xml.XMLConstants;
import javax.xml.namespace.QName;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

public final class ValueTypes {
    static final String GML = "http://www.opengis.net/gml/3.2";
    static final String GML_3_1 = "http://www.opengis.net/gml";
    private static final String GML_MODEL = "org.xmlobjects.gml.model.";
    private static final String GML_ADAPTER = "org.xmlobjects.gml.adapter.";
    private static final String APPEARANCE_MODEL = "org.citygml4j.core.model.appearance.";
    private static final String CORE_MODEL = "org.citygml4j.core.model.core.";
    private static final String CORE_ADAPTER = "org.citygml4j.xml.adapter.core.";
    private static final String UNIT_OF_MEASURE = "UnitOfMeasureType";
    static final String GENERIC_ELEMENT = GML_MODEL + "common.GenericElement";

    enum Encoding {
        ADAPTER,
        ENUM,
        DOUBLE_LIST
    }

    record LibraryType(String className, Encoding encoding) {
        String adapterClassName() {
            return encoding == Encoding.ADAPTER ?
                    className.replace(CORE_MODEL, CORE_ADAPTER).replace(GML_MODEL, GML_ADAPTER) + "Adapter" :
                    null;
        }
    }

    private static final Map<QName, LibraryType> LIBRARY_TYPES = new HashMap<>();
    private static final Map<String, SimpleType> BUILTIN_TYPES = Map.ofEntries(
            Map.entry("string", SimpleType.STRING),
            Map.entry("boolean", SimpleType.BOOLEAN),
            Map.entry("integer", SimpleType.INTEGER),
            Map.entry("decimal", SimpleType.DOUBLE),
            Map.entry("double", SimpleType.DOUBLE),
            Map.entry("float", SimpleType.DOUBLE),
            Map.entry("date", SimpleType.DATE),
            Map.entry("dateTime", SimpleType.DATE_TIME),
            Map.entry("time", SimpleType.TIME),
            Map.entry("duration", SimpleType.DURATION),
            Map.entry("gYear", SimpleType.G_YEAR),
            Map.entry("gYearMonth", SimpleType.G_YEAR_MONTH),
            Map.entry("gMonthDay", SimpleType.G_MONTH_DAY),
            Map.entry("gMonth", SimpleType.G_MONTH),
            Map.entry("gDay", SimpleType.G_DAY),
            Map.entry("anyURI", SimpleType.URI));

    static {
        gml("CodeType", "basictypes.Code");
        gml("CodeWithAuthorityType", "basictypes.CodeWithAuthority");
        gml("MeasureType", "basictypes.Measure");
        gml("MeasureListType", "basictypes.MeasureList");
        gml("LengthType", "measures.Length");
        gml("AreaType", "measures.Area");
        gml("VolumeType", "measures.Volume");
        gml("AngleType", "measures.Angle");
        gml("ScaleType", "measures.Scale");
        gml("SpeedType", "measures.Speed");
        gml("TimeType", "measures.Time");
        gml("GridLengthType", "measures.GridLength");
        gml("TimeIntervalLengthType", "temporal.TimeIntervalLength");
        gml("ReferenceType", "base.Reference");
        gml("StringOrRefType", "deprecated.StringOrRef");
        gml("DirectPositionType", "geometry.DirectPosition");
        gml("GeometricComplexPropertyType", "geometry.complexes.GeometricComplexProperty");
        gml("QuantityExtentType", "valueobjects.QuantityExtent");
        gml("SignType", "basictypes.Sign", Encoding.ENUM);

        doubleList("http://www.opengis.net/citygml/appearance/2.0", "Color", "Color");
        doubleList("http://www.opengis.net/citygml/appearance/2.0", "ColorPlusOpacity", "ColorPlusOpacity");
        doubleList("http://www.opengis.net/citygml/appearance/3.0", "ColorType", "Color");
        doubleList("http://www.opengis.net/citygml/appearance/3.0", "ColorPlusOpacityType", "ColorPlusOpacity");

        core("ExternalReferenceType", "ExternalReference");
    }

    private ValueTypes() {
    }

    static ValueRef library(QName type) {
        LibraryType libraryType = LIBRARY_TYPES.get(type);
        return libraryType != null ? new ValueRef.Library(libraryType.className()) : null;
    }

    public static boolean isUnitOfMeasure(QName type) {
        return type != null && UNIT_OF_MEASURE.equals(type.getLocalPart())
                && (GML.equals(type.getNamespaceURI()) || GML_3_1.equals(type.getNamespaceURI()));
    }

    static SimpleType builtin(QName type) {
        return XMLConstants.W3C_XML_SCHEMA_NS_URI.equals(type.getNamespaceURI()) ?
                BUILTIN_TYPES.get(type.getLocalPart()) :
                null;
    }

    static Map<QName, LibraryType> libraryTypes() {
        return Collections.unmodifiableMap(LIBRARY_TYPES);
    }

    private static void gml(String type, String className) {
        gml(type, className, Encoding.ADAPTER);
    }

    private static void gml(String type, String className, Encoding encoding) {
        LibraryType libraryType = new LibraryType(GML_MODEL + className, encoding);
        LIBRARY_TYPES.put(new QName(GML, type), libraryType);
        LIBRARY_TYPES.put(new QName(GML_3_1, type), libraryType);
    }

    private static void core(String type, String className) {
        LibraryType libraryType = new LibraryType(CORE_MODEL + className, Encoding.ADAPTER);
        LIBRARY_TYPES.put(new QName("http://www.opengis.net/citygml/2.0", type), libraryType);
        LIBRARY_TYPES.put(new QName("http://www.opengis.net/citygml/3.0", type), libraryType);
    }

    private static void doubleList(String namespace, String type, String className) {
        LIBRARY_TYPES.put(new QName(namespace, type), new LibraryType(APPEARANCE_MODEL + className,
                Encoding.DOUBLE_LIST));
    }
}
