/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.roundtrip;

import org.citygml4j.ade.generator.binding.BoundNamespace;
import org.citygml4j.core.model.CityGMLVersion;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.w3c.dom.Document;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.File;
import java.io.StringReader;
import java.net.URI;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

// the CityGML 2.0 ADEs of milestone 3, generated from their schemas, and a schema with their constructs
@Execution(ExecutionMode.CONCURRENT)
class CorpusRoundTripTest {
    private static final Pattern NUMBER = Pattern.compile("[-+]?\\d+(\\.\\d+)?([eE][-+]?\\d+)?");
    private static final Pattern TIME_WITH_OFFSET = Pattern.compile("(.*\\d{2}:\\d{2}:\\d{2}(\\.\\d+)?)(Z|\\+00:00)");
    private static final Map<String, GeneratedModule> MODULES = new ConcurrentHashMap<>();
    private static final Map<GeneratedModule, IsolatedRunner> RUNNERS =
            Collections.synchronizedMap(new IdentityHashMap<>());
    private static final Map<String, Object> LOCKS = new ConcurrentHashMap<>();

    @TempDir
    static Path tmp;

    // withoutSubclass: abstract classes without a concrete one; unused: elements that no other element can hold
    record ADE(String name, CityGMLVersion version, Path schema, String mapping, List<Path> datasets,
               List<String> withoutSubclass, Set<String> unused) {
        ADE(String name, Path schema, String mapping, List<Path> datasets) {
            this(name, CityGMLVersion.v2_0, schema, mapping, datasets, List.of(), Set.of());
        }

        String basePackage() {
            return "generated." + name.toLowerCase(Locale.ROOT);
        }

        String adeClass() {
            return basePackage() + "." + name;
        }

        @Override
        public String toString() {
            return name;
        }
    }

    private static final ADE NOISE = new ADE("Noise", corpus("noise/schema/CityGML-NoiseADE.xsd"),
            "corpus/noise/config.json", List.of(corpus("noise/datasets")));
    private static final ADE ENERGY = new ADE("Energy", corpus("energy/schema/Energy_ADE_3.0_beta7.xsd"), null,
            List.of(corpus("energy/datasets"), corpus("energy/datasets-fme")));
    private static final ADE IUR = new ADE("IUR", corpus("iur/schema/UrbanRevitalizationADE.xsd"),
            "corpus/iur/config.json", List.of());
    private static final ADE IUR_32 = new ADE("IUR32", CityGMLVersion.v2_0, corpus("iur32/schema/iur-3.2.xsd"),
            "corpus/iur32/config.json",
            List.of(corpus("iur32/datasets"), corpus("iur32/datasets-fixture")), List.of("RoomAttribute"),
            Set.of("uro/3.2 IfcCoordinateReferenceSystemSelect", "urf/3.2 ItemRecordType",
                    "urf/3.2 NumberOfHouseholds", "urf/3.2 SummaryRecordType",
                    "urf/3.2 UrbanPlanningBasicSurveyTable", "urf/3.2 classCode", "urf/3.2 classLabel",
                    "urf/3.2 dataItemNumber", "urf/3.2 item", "urf/3.2 record", "urf/3.2 referenceDate",
                    "urf/3.2 tableName", "urf/3.2 unit"));
    private static final ADE CIM = new ADE("CIM", corpus("3cim/schema/CityGML-3CIM.xsd"), null, List.of());

    // the constructs of the corpus in one schema
    private static final ADE CONSTRUCTS = new ADE("Constructs", resource("schemas/constructs_v2.xsd"),
            "schemas/constructs_v2-config.json", List.of(resource("schemas/constructs_v2.gml")));

    private static final ADE IUR_40 = new ADE("IUR40", CityGMLVersion.v3_0, corpus("iur40/schema/iur-4.0.xsd"),
            "corpus/iur40/config.json", List.of(corpus("iur40/datasets")), List.of("RoomAttribute"),
            Set.of("urf/4.0 AccessControlledSpace", "urf/4.0 DisasterPreventionBlockImprovementZonePlan",
                    "urf/4.0 DistrictPlan", "urf/4.0 HistoricSceneryMaintenanceAndImprovementDistrictPlan",
                    "urf/4.0 NumberOfHouseholds", "urf/4.0 RoadsideDistrictPlan", "urf/4.0 RuralDistrictPlan",
                    "urf/4.0 Target", "urf/4.0 districtDevelopmentPlan", "urf/4.0 facilitiesAllocation",
                    "urf/4.0 facilityAllocation", "urf/4.0 landUsePolicy", "urf/4.0 level", "urf/4.0 objectives",
                    "urf/4.0 policy", "urf/4.0 promotionDistrict",
                    "urf/4.0 specifiedZonalDisasterPreventionFacilitiesAllocation",
                    "urf/4.0 zonalDisasterPreventionFacilities",
                    "urf/4.0 zonalDisasterPreventionFacilitiesAllocation",
                    "uro/4.0 IfcCoordinateReferenceSystemSelect", "uro/4.0 TrafficObjectUsecaseAttribute",
                    "uro/4.0 minWidth"));

    private static final ADE UTILITY = new ADE("Utility", CityGMLVersion.v3_0,
            corpus("utility/schema/CityGML3.0_UtilityNetworkADE.xsd"), null, List.of(), List.of(), Set.of());

    private static final ADE UTILITY_20 = new ADE("Utility20", CityGMLVersion.v2_0,
            corpus("utility20/schema/CityGML_UtilityNetworkADE.xsd"), null, List.of(corpus("utility20/datasets")),
            List.of(), Set.of());

    // CityGML 3.0 hooks with subtypes, over two namespaces
    private static final ADE HOOKS = new ADE("Hooks", CityGMLVersion.v3_0, resource("schemas/hooks/hooks.xsd"), null,
            List.of(resource("schemas/hooks/hooks.gml")), List.of(), Set.of());

    static Stream<ADE> ades() {
        return Stream.of(CONSTRUCTS, HOOKS, NOISE, ENERGY, IUR, IUR_32, IUR_40, CIM, UTILITY, UTILITY_20);
    }

    static Stream<Arguments> datasets() throws Exception {
        List<Arguments> arguments = new ArrayList<>();
        for (ADE ade : ades().toList()) {
            for (Path dir : ade.datasets()) {
                if (Files.isRegularFile(dir)) {
                    arguments.add(Arguments.of(ade, dir));
                } else if (Files.isDirectory(dir)) {
                    try (Stream<Path> files = Files.list(dir)) {
                        files.filter(file -> file.toString().matches(".*\\.(gml|xml)"))
                                .sorted()
                                .forEach(file -> arguments.add(Arguments.of(ade, file)));
                    }
                }
            }
        }

        return arguments.stream();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("ades")
    void generatedModuleKeepsTheContract(ADE ade) throws Exception {
        GeneratedModule module = module(ade);
        try (URLClassLoader loader = new URLClassLoader(new URL[]{module.jar().toUri().toURL()},
                getClass().getClassLoader())) {
            ModelContract contract = new ModelContract(module.binding(), loader);
            assertEquals(ade.withoutSubclass().stream()
                    .map(name -> name + ": no concrete class to check it on")
                    .toList(), contract.check());
            assertTrue(contract.checks() > 0);
        }
    }

    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("datasets")
    void generatedModuleReadsAndWritesTheDataset(ADE ade, Path dataset) throws Exception {
        GeneratedModule module = module(ade);
        Map<String, Object> result = check(module, ade, dataset);
        String output = (String) result.get("output");
        String input = Files.readString(dataset);

        // CityGML 2.0 hook elements may come in any order and are written in schema order, so the elements are
        // compared as multisets
        for (BoundNamespace namespace : module.binding().namespaces()) {
            String uri = namespace.namespace().uri();
            assertEquals(sorted(adeContent(input, uri, true)), sorted(adeContent(output, uri, true)),
                    dataset.toString());
        }

        assertEquals(List.of(), result.get("inputErrors"));
        assertEquals(List.of(), result.get("outputErrors"));
        assertEquals(List.of(), result.get("violations"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("ades")
    void syntheticDatasetUsesEveryElementAndRoundTrips(ADE ade) throws Exception {
        GeneratedModule module = module(ade);
        String synthetic = (String) run(module, "synthesize", ade.adeClass(), SyntheticPlan.of(module.binding()),
                ade.version().name());
        Path input = tmp.resolve(ade.name() + "-synthetic.gml");
        Files.writeString(input, synthetic);

        Set<String> elements = new TreeSet<>();
        Set<String> schemaElements = new TreeSet<>();
        for (BoundNamespace namespace : module.binding().namespaces()) {
            String uri = namespace.namespace().uri();
            adeContent(synthetic, uri, false).forEach(entry -> elements.add(uri + " " + entry.split("\\[")[0]));
            schemaElements.addAll(schemaElements(namespace));
        }

        Set<String> missing = new TreeSet<>(schemaElements);
        missing.removeAll(elements);
        missing.removeIf(element -> ade.unused().stream().anyMatch(element::endsWith));
        Set<String> unknown = new TreeSet<>(elements);
        unknown.removeAll(schemaElements);
        assertEquals(Set.of(), missing, "elements missing from the synthetic dataset");
        assertEquals(Set.of(), unknown, "elements not declared by the schema");

        Map<String, Object> result = check(module, ade, input);
        String output = (String) result.get("output");
        for (BoundNamespace namespace : module.binding().namespaces()) {
            String uri = namespace.namespace().uri();
            assertEquals(adeContent(synthetic, uri, false), adeContent(output, uri, false));
        }

        assertEquals(List.of(), result.get("inputErrors"), synthetic);
        assertEquals(List.of(), result.get("outputErrors"));
        assertEquals(List.of(), result.get("violations"));
        assertTrue((int) result.get("checks") > 0);
    }

    private static Path corpus(String name) {
        return resource("corpus/" + name);
    }

    private static Path resource(String name) {
        try {
            return Path.of(CorpusRoundTripTest.class.getResource("/org/citygml4j/ade/generator/" + name).toURI());
        } catch (Exception e) {
            throw new IllegalStateException("Missing test resource " + name, e);
        }
    }

    private static GeneratedModule module(ADE ade) throws Exception {
        synchronized (LOCKS.computeIfAbsent(ade.name(), k -> new Object())) {
            GeneratedModule module = MODULES.get(ade.name());
            if (module == null) {
                Path mapping = ade.mapping() != null ? resource(ade.mapping()) : null;
                module = GeneratedModule.generate(ade.schema(), mapping, ade.name(), ade.basePackage(),
                        tmp.resolve(ade.name()));
                MODULES.put(ade.name(), module);
            }

            return module;
        }
    }

    // the package covers namespaces with a package of their own outside the base package
    @SuppressWarnings("unchecked")
    private Map<String, Object> check(GeneratedModule module, ADE ade, Path input) throws Exception {
        return (Map<String, Object>) run(module, "check", ade.adeClass(), input.toString(),
                ade.version().name(), "generated");
    }

    // the global and local elements the schema and its included files declare in the namespace, except abstract ones
    private Set<String> schemaElements(BoundNamespace namespace) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        Set<String> elements = new TreeSet<>();
        Set<URI> visited = new HashSet<>();
        Deque<URI> pending = new ArrayDeque<>(List.of(namespace.namespace().source()));
        while (!pending.isEmpty()) {
            URI file = pending.pop();
            if (!visited.add(file)) {
                continue;
            }

            Document schema = factory.newDocumentBuilder().parse(new File(file));
            NodeList includes = schema.getElementsByTagNameNS(XMLConstants.W3C_XML_SCHEMA_NS_URI, "include");
            for (int i = 0; i < includes.getLength(); i++) {
                pending.add(file.resolve(((org.w3c.dom.Element) includes.item(i)).getAttribute("schemaLocation")));
            }

            NodeList nodes = schema.getElementsByTagNameNS(XMLConstants.W3C_XML_SCHEMA_NS_URI, "element");
            for (int i = 0; i < nodes.getLength(); i++) {
                org.w3c.dom.Element element = (org.w3c.dom.Element) nodes.item(i);
                if (element.hasAttribute("name") && !"true".equals(element.getAttribute("abstract"))) {
                    elements.add(namespace.namespace().uri() + " " + element.getAttribute("name"));
                }
            }
        }

        return elements;
    }

    // the ADE elements in document order, with their attributes and text; by value: numbers and booleans are
    // compared as numbers, and a time zone of UTC equals no time zone, since times without one are read as UTC
    private List<String> adeContent(String document, String namespace, boolean byValue) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        Document dom = factory.newDocumentBuilder().parse(new InputSource(new StringReader(document)));
        List<String> content = new ArrayList<>();
        NodeList elements = dom.getElementsByTagNameNS(namespace, "*");
        for (int i = 0; i < elements.getLength(); i++) {
            org.w3c.dom.Element element = (org.w3c.dom.Element) elements.item(i);
            StringBuilder entry = new StringBuilder(element.getLocalName());
            NamedNodeMap attributes = element.getAttributes();
            List<String> values = new ArrayList<>();
            for (int j = 0; j < attributes.getLength(); j++) {
                Node attribute = attributes.item(j);
                if (!XMLConstants.XMLNS_ATTRIBUTE_NS_URI.equals(attribute.getNamespaceURI())) {
                    values.add(attribute.getLocalName() + "=" + attribute.getNodeValue());
                }
            }

            Collections.sort(values);
            entry.append(values);
            if (element.getElementsByTagName("*").getLength() == 0) {
                String text = element.getTextContent().strip();
                entry.append(" ").append(byValue ? normalize(text) : text);
            }

            content.add(entry.toString());
        }

        return content;
    }

    private List<String> sorted(List<String> content) {
        List<String> sorted = new ArrayList<>(content);
        Collections.sort(sorted);
        return sorted;
    }

    private String normalize(String text) {
        List<String> tokens = new ArrayList<>();
        for (String token : text.split("\\s+")) {
            if (token.equals("true") || token.equals("false")) {
                token = token.equals("true") ? "1" : "0";
            }

            if (NUMBER.matcher(token).matches()) {
                token = Double.toString(Double.parseDouble(token));
            } else {
                var matcher = TIME_WITH_OFFSET.matcher(token);
                if (matcher.matches()) {
                    token = matcher.group(1);
                }
            }

            tokens.add(token);
        }

        return String.join(" ", tokens);
    }

    // the ADEs run in parallel, but a runner is used by one thread at a time
    private Object run(GeneratedModule module, String method, String... arguments) throws Exception {
        synchronized (module) {
            IsolatedRunner runner = RUNNERS.get(module);
            if (runner == null) {
                runner = new IsolatedRunner(module.jar());
                RUNNERS.put(module, runner);
            }

            return runner.run(method, arguments);
        }
    }

    @AfterAll
    static void closeRunners() throws Exception {
        for (IsolatedRunner runner : RUNNERS.values()) {
            runner.close();
        }
    }
}
