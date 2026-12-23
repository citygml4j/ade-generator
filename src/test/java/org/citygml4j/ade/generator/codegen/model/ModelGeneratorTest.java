/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.codegen.model;

import com.palantir.javapoet.JavaFile;
import org.citygml4j.ade.generator.binding.Binder;
import org.citygml4j.ade.generator.binding.Binding;
import org.citygml4j.ade.generator.codegen.SourceFormatter;
import org.citygml4j.ade.generator.config.ConfigFile;
import org.citygml4j.ade.generator.config.Mapping;
import org.citygml4j.ade.generator.model.*;
import org.citygml4j.ade.generator.report.Report;
import org.citygml4j.ade.generator.resolve.XMLObjectsSupertypeResolver;
import org.citygml4j.ade.generator.xsd.XSDFrontEnd;
import org.citygml4j.core.model.CityGMLVersion;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class ModelGeneratorTest {

    private static Path samplesDir() {
        String samplesDir = System.getProperty("citygml4j.samples.dir");
        assertNotNull(samplesDir, "System property citygml4j.samples.dir is not set.");
        return Path.of(samplesDir);
    }

    @Test
    void generatesTestADEModelLikeTheSample() throws Exception {
        Report report = new Report();
        ADEModel model = new XSDFrontEnd(XMLObjectsSupertypeResolver.newInstance(), report).read(samplesDir()
                .resolve("src/main/resources/org/citygml4j/ade/testade/schemas/testADE.xsd"), "TestADE");
        Binding binding = new Binder("implementing_ades", ConfigFile.read(Path.of(getClass()
                .getResource("/org/citygml4j/ade/generator/schemas/testADE-config.json").toURI())).mapping(), getClass().getClassLoader(), report).bind(model);
        assertFalse(report.hasErrors(), () -> report.getEntries().toString());

        Path sampleDir = samplesDir().resolve("src/main/java/implementing_ades/model");
        Map<String, String> differences = new TreeMap<>();
        Map<String, String> samples = new TreeMap<>();
        Set<String> generated = new TreeSet<>();
        for (JavaFile file : new ModelGenerator().generate(binding)) {
            String name = file.typeSpec().name() + ".java";
            generated.add(name);
            String expected = withoutHeader(Files.readString(sampleDir.resolve(name)));
            String actual = SourceFormatter.format(file);
            if (!expected.equals(actual)) {
                differences.put(name, actual);
                samples.put(name, expected);
            }
        }

        Set<String> sampleFiles = new TreeSet<>();
        try (var stream = Files.list(sampleDir)) {
            stream.forEach(path -> sampleFiles.add(path.getFileName().toString()));
        }

        assertEquals(sampleFiles, generated);

        // expected difference: fields are in schema order, the sample sometimes uses interface order
        for (String name : List.of("AbstractBuildingUnderground.java", "BuildingProperties.java")) {
            String actual = differences.remove(name);
            assertNotNull(actual, name);
            assertEquals(members(samples.get(name)), members(actual), name);
        }

        // expected difference: the sample's MovingConstruction lacks the accept override
        String movingConstruction = differences.remove("MovingConstruction.java");
        assertNotNull(movingConstruction);
        assertTrue(movingConstruction.contains("""
                    @Override
                    public void accept(ObjectVisitor visitor) {
                        visitor.visit((ADEObject) this);
                    }
                """));

        assertEquals(Map.of(), differences);
    }

    @Test
    void choiceSettersClearTheOtherAlternatives() {
        PropertyDef code = property("codeValue", new ValueRef.Library("org.xmlobjects.gml.model.basictypes.Code"),
                new ChoiceGroup("choice1", 0));
        PropertyDef string = property("stringValue", new ValueRef.Simple(SimpleType.STRING),
                new ChoiceGroup("choice1", 1));
        PropertyDef pos = new PropertyDef("pos", new Multiplicity(0, Multiplicity.UNBOUNDED),
                new ValueRef.Simple(SimpleType.DOUBLE), Association.NONE, new ChoiceGroup("choice2", 0), null,
                List.of());
        PropertyDef posList = property("posList", new ValueRef.Simple(SimpleType.STRING),
                new ChoiceGroup("choice2", 1));
        ObjectType type = new ObjectType("Thing", false, new CoreRef("org.xmlobjects.gml.model.base.AbstractGML"),
                List.of(code, string, pos, posList), List.of());

        String source = generate(type);
        assertTrue(source.contains("""
                    public void setCodeValue(Code codeValue) {
                        this.codeValue = asChild(codeValue);
                        this.stringValue = null;
                    }
                """), source);
        assertTrue(source.contains("""
                    public boolean isSetValue() {
                        return codeValue != null
                                || stringValue != null;
                    }
                """), source);
        assertTrue(source.contains("""
                    public void unsetValue() {
                        codeValue = null;
                        stringValue = null;
                    }
                """), source);
        assertTrue(source.contains("""
                    public void setPoses(List<Double> poses) {
                        this.poses = poses;
                        this.posList = null;
                    }
                """), source);
        assertTrue(source.contains("public void unsetChoice2() {"), source);
        assertTrue(source.contains("poses = new ArrayList<>();"), source);
    }

    @Test
    void choiceGroupNameComesFromTheMappingFile() throws Exception {
        Report report = new Report();
        ADEModel model = new XSDFrontEnd(XMLObjectsSupertypeResolver.newInstance(), report).read(Path.of(getClass()
                .getResource("/org/citygml4j/ade/generator/schemas/values.xsd").toURI()), "Values");
        Binding binding = new Binder("org.example", new Mapping(Map.of(), Map.of("val:ValuesType/stringValue",
                new Mapping.PropertyMapping(null, null, null, "content"))), getClass().getClassLoader(), report)
                .bind(model);
        assertFalse(report.hasErrors(), () -> report.getEntries().toString());

        String source = new ModelGenerator().generate(binding).stream()
                .filter(file -> file.typeSpec().name().equals("Values"))
                .map(SourceFormatter::format)
                .findFirst()
                .orElseThrow();
        assertTrue(source.contains("public boolean isSetContent() {"), source);
        assertTrue(source.contains("public void unsetContent() {"), source);
        assertFalse(source.contains("unsetValue"), source);
    }

    @Test
    void generatesEnumsLikeTheCoreModel() {
        EnumType type = new EnumType("SurfaceSide", List.of("inside", "outside"), List.of());
        String source = generate(type);
        assertEquals("""
                package org.example.model;

                public enum SurfaceSide {
                    INSIDE("inside"),
                    OUTSIDE("outside");

                    private final String value;

                    SurfaceSide(String value) {
                        this.value = value;
                    }

                    public String toValue() {
                        return value;
                    }

                    public static SurfaceSide fromValue(String value) {
                        for (SurfaceSide v : SurfaceSide.values()) {
                            if (v.value.equals(value)) {
                                return v;
                            }
                        }

                        return null;
                    }

                    @Override
                    public String toString() {
                        return value;
                    }
                }
                """, source);
    }

    @Test
    void generatesReferenceClasses() throws Exception {
        Report report = new Report();
        ADEModel model = new XSDFrontEnd(XMLObjectsSupertypeResolver.newInstance(), report).read(
                Path.of(getClass().getResource("/org/citygml4j/ade/generator/schemas/references.xsd").toURI()),
                "References");
        Report bindingReport = new Report();
        Binding binding = new Binder("org.example", Mapping.empty(), getClass().getClassLoader(), bindingReport)
                .bind(model);

        assertEquals(List.of(new Report.Entry(Report.Level.WARNING, "ex:ThingType/space",
                "No reference class found for org.citygml4j.core.model.core.AbstractSpace. The property is " +
                        "mapped to an untyped reference.")), bindingReport.getEntries());

        Map<String, String> sources = new HashMap<>();
        new ModelGenerator().generate(binding).forEach(file ->
                sources.put(file.typeSpec().name(), SourceFormatter.format(file)));

        assertEquals("""
                package org.example.model;

                import org.citygml4j.core.model.ade.ADEObject;
                import org.xmlobjects.gml.model.base.AbstractReference;
                import org.xmlobjects.gml.model.base.AssociationAttributes;

                public class OtherReference extends AbstractReference<Other> implements ADEObject {

                    public OtherReference() {
                    }

                    public OtherReference(String href) {
                        super(href);
                    }

                    public OtherReference(Other object) {
                        super(object);
                    }

                    public OtherReference(AssociationAttributes reference) {
                        super(reference);
                    }

                    @Override
                    public Class<Other> getTargetType() {
                        return Other.class;
                    }
                }
                """, sources.get("OtherReference"));

        String thing = sources.get("Thing");
        assertTrue(thing.contains("""
                    private List<AbstractCityObjectReference> relatedTo;
                    private OtherReference other;
                    private Reference space;
                    private Reference plain;
                """), thing);
    }

    private PropertyDef property(String name, ValueRef value, ChoiceGroup choice) {
        return new PropertyDef(name, new Multiplicity(0, 1), value, Association.NONE, choice, null, List.of());
    }

    private String generate(TypeDef type) {
        Report report = new Report();
        Binding binding = new Binder("org.example", Mapping.empty(), getClass().getClassLoader(), report)
                .bind(new ADEModel("Test", "1.0", CityGMLVersion.v3_0,List.of(
                        new ADENamespace("urn:test", "test", null, List.of(type)))));
        assertFalse(report.hasErrors(), () -> report.getEntries().toString());
        return SourceFormatter.format(new ModelGenerator().generate(binding).getFirst());
    }

    private static List<String> members(String source) {
        List<String> members = new ArrayList<>();
        source = source.strip();
        if (source.endsWith("\n}")) {
            source = source.substring(0, source.length() - 2);
            members.add("}");
        }

        for (String block : source.split("\n\n")) {
            List<String> lines = block.lines().toList();
            StringBuilder rest = new StringBuilder();
            for (int i = 0; i < lines.size(); i++) {
                int field = i;
                while (field < lines.size() && isMember(lines.get(field)) && lines.get(field).strip().startsWith("@")) {
                    field++;
                }

                if (field < lines.size() && isMember(lines.get(field)) && lines.get(field).endsWith(";")) {
                    members.add(String.join("\n", lines.subList(i, field + 1)));
                    i = field;
                } else {
                    rest.append(lines.get(i)).append('\n');
                }
            }

            members.add(rest.toString());
        }

        Collections.sort(members);
        return members;
    }

    private static boolean isMember(String line) {
        return line.startsWith("    ") && !line.startsWith("     ");
    }

    private static String withoutHeader(String source) throws IOException {
        source = source.replace("\r\n", "\n");
        return source.startsWith("/*") ? source.substring(source.indexOf("*/") + 2).stripLeading() : source;
    }
}
