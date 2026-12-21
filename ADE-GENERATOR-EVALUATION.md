# Evaluation: generating citygml4j ADE modules from XML Schema

Date: 2026-12-21

## Question

Can a tool take a CityGML ADE XML Schema and generate:

- citygml4j ADE model classes that integrate with the core data model, and
- xml-objects adapter classes for reading and writing the ADE from and to XML,

reusing existing adapters for referenced types and supertypes, for both CityGML 3.0 and CityGML 2.0 ADEs?

The reference for the expected output is the hand-written CityGML 3.0 TestADE in
`citygml4j-samples/src/main/java/implementing_ades` (the only full ADE example for citygml4j 4.x).

## Verdict

It is doable. Most of a generator would be mechanical, and almost all the information it needs is already
in citygml4j and xml-objects. A few modelling choices in the hand-written sample cannot be read from an XSD,
so the tool needs heuristics plus a small override file for those.

## Why it is doable

### 1. The schemas are very regular

The 2.0 ADE schemas available locally were profiled: TestADE, Energy ADE 3.0, Noise, 3CIM and the four i-UR
files (8 files in total, all from ShapeChange or close to it).

Energy ADE 3.0 (beta 7) is an ADE for CityGML 2.0: the "3.0" is the version of the ADE, and the schema imports
only CityGML 2.0 namespaces. Its header says it was generated with ShapeChange 3.10 and then edited by hand.
With 109 global elements and 147 complex types it is the largest schema in the set.

- They have 2 `xs:choice` in total, both in i-UR.
- They have no attributes except `gml:AssociationAttributeGroup`.
- They have 6 enumeration types (31 values), all in Energy ADE 3.0, and 2 restricted string types in 3CIM.
- There is no `xs:any`. The only open content is 1 element typed `xs:anyType`, in i-UR.

The generator would mainly map extensions, sequences, element references and property types. That is a small,
well-defined subset of XSD.

| Schema | Location |
|---|---|
| TestADE (2.0) | `C:\devel\java\extension-test-ade\resources\schema\CityGML-TestADE.xsd` |
| Energy ADE 3.0 (beta 7) | `C:\devel\vcs\Energy_ADE\xsd\Energy_ADE_3.0_beta7.xsd` |
| Noise ADE | `C:\devel\java\noise-ade-citygml4j\src\main\resources\org\citygml\ade\noise\schema\xml\CityGML-NoiseADE.xsd` |
| 3CIM | `C:\devel\java\citygml-ade-3cim\resources\schema\CityGML-3CIM.xsd` |
| i-UR 1.4 | `C:\devel\java\iur-ade-citygml4j\resources\ade-xjc\schemas\*.xsd` |

### 2. Existing adapters can be found automatically

- **XSD parsing:** XSOM is already on the classpath through xml-objects' `SchemaHandler`, which resolves the
  CityGML and GML schemas offline.
- **Supertypes:** for any element the ADE extends or substitutes, the generator can ask a loaded `XMLObjects`
  instance for the builder and object type at generation time. That gives the Java superclass and the adapter
  to extend, for 2.0 (through the `adapter/deprecated/...` classes) and for 3.0.
- **Extend or wrap:** reflection shows whether the base adapter is a generic abstract class or a concrete one.
  `AbstractOccupiedSpaceAdapter<T>` would be extended directly, while `BuildingAdapter` would go through
  `CompositeObjectAdapter`. That is the same rule the sample follows.
- **Value and property types** (`gml:CodeType`, the measure types, geometry properties,
  `core:AddressPropertyType`, `xs:*`) have no global element, so they need a hand-written lookup table. The
  profiled schemas use 36 distinct such types. gml-objects already has adapters for all of them except
  `gml:UnitOfMeasureType`, used 3 times in Energy ADE 3.0. `gml:integerList` is a plain list and can be handled
  through `TextContent`.

### 3. Everything in `implementing_ades` follows fixed templates

That covers the model classes, the `…Property` classes, the adapters, the module, the `CityGMLADE` class and
the walker. Whether a property class extends `FeatureProperty`, `AbstractProperty` or `AbstractInlineProperty`
can be read from the XSD: it depends on whether the property derives from `AbstractFeatureMemberType` and
whether `AssociationAttributeGroup` is present.

## XSD parsing library: XSOM

Use XSOM (`org.glassfish.jaxb:xsom`). xml-objects already depends on it (version 4.0.9), so it adds nothing
new.

- **The CityGML and GML schemas are already handled.** `CityGMLContext.getDefaultSchemaHandler()` returns a
  `CityGMLSchemaHandler` that resolves the CityGML, GML and xAL schemas offline. The generator registers the
  ADE schema with `parseSchema(...)` and gets one `XSSchemaSet` covering the ADE and the schemas it imports.
  That also avoids broken import URLs such as `ttp://schemas.opengis.net/...` in the sample's 3.0 XSD.
- **It already finds substitution groups.** `ADEBuilderHelper.substitutes()` follows `getSubstAffiliation()`
  up to the head of the group. The generator needs exactly that to tell a 2.0 hook element
  (`_GenericApplicationPropertyOf…`) from an ordinary global element.
- **Its model fits the job.** It resolves type derivation (`getBaseType()`, extension vs. restriction),
  abstract types, anonymous complex types and `minOccurs`/`maxOccurs` on particles. Those are the inputs for
  choosing the superclass, the property class and whether a field is a single value or a list.
- **It can read annotations, which matters for 2.0 ADEs.** Elements in a substitution group cannot declare
  `maxOccurs`, so ShapeChange puts it in `appinfo` instead, as
  `<taggedValue tag="maxOccurs">1</taggedValue>`. The 2.0 TestADE does this on `ownerName`, `floorArea` and
  `energyPerformanceCertification`. These tagged values decide whether a 2.0 hook becomes a single field or a
  list. `SchemaHandler.setAnnotationParserFactory(...)` gives a way to capture them.
  Energy ADE 3.0 uses more tagged values from the 3DCityDB ADE Manager conventions: `maxOccurs` (21),
  `relationType` (39), `topLevel` (5) and `lod` (5). `lod` sits on 5 geometry properties (`lod1Solid`,
  `lod2Solid`, `lod3Solid`, `lod2MultiSurface`, `lod3MultiSurface`). Their names already give the LoD, but the
  tag is a source for `@LevelOfDetail` where a name does not.

Alternatives not chosen:

- **Apache XmlSchema** works but is a second schema library and does not share the schema resolution that
  `CityGMLSchemaHandler` already does.
- **Xerces' `XSModel`** depends on internal Xerces APIs, which are awkward on modern JDKs.
- **JAXB/xjc** builds on XSOM anyway, and its generated classes are not what is needed here. The citygml4j
  2.x ADE modules show that path: JAXB binding classes plus a hand-written model and marshaller.

## CityGML 2.0 vs 3.0

- **3.0 is the simple case.** Hooks are `ADEOf<X>` container types, which map one-to-one to the
  `BuildingProperties` pattern of the sample.
- **2.0 hooks are separate elements**, each in a `_GenericApplicationPropertyOf<X>` substitution group, and
  citygml4j 4 already supports this:
  - **Reading:** in `ADEBuilderHelper`, an `ADEProperty` builder annotated with `@XMLElements` is treated as a
    singleton. All the ADE's hook elements for one parent then fill a single `ADEOf<X>` object.
  - **Writing:** `ADESerializerHelper` passes `null` as the wrapper element for 2.0. `XMLWriter` then writes
    only the child elements when `createElement` returns `null`, which is what 2.0 output needs
    (xml-objects `XMLWriter.java:209-221`).
  - The generator would group all hooks for one parent into one generated `ADEOf<X>` subclass.
  - The mapping from 2.0 hook names to `ADEOf*` classes already exists in the adapters' private
    `substitutionGroups` arrays. It is not exposed in a usable way, so it would be one more lookup table of
    about 100 entries.
- **2.0 supertypes without a clean 3.0 equivalent** may not resolve; for example, 3CIM extends
  `tran:TransportationComplexType`. The registry lookup would detect this, and the generator should report it
  rather than guess.

## What needs heuristics or configuration

The sample makes some choices that the XSD alone does not determine:

- **Code properties:** `class`, `function` and `usage` became `StandardObjectClassifier`, and `class` was
  renamed `classifier`. A heuristic can detect this pattern.
- **LoD geometry:** `lod0GenericGeometry` carries `@LevelOfDetail(0)`, which can be derived from the name.
- **Space boundaries:** `isValidBoundary(...)` on `AbstractSpace` subclasses is not expressed in the XSD. It
  needs a default plus an override.
- **Plural names for lists:** `usage` became `usages`, but `equippedWith` and `consistsOf` stayed as they are.
  This needs a pluralisation rule plus overrides.
- **Names of the grouped 2.0 hook classes:** for example, what to call the class holding all
  `AbstractBuilding` hooks.
- **The rare constructs:** choices (see "Mapping `xs:choice`"), `anyType` (which could fall back to a DOM `Element`) and the missing
  `UnitOfMeasure` adapter.

## Mapping `xs:choice`

### What occurs in practice

Only one choice appears in the profiled schemas, and it appears twice: the value union in i-UR's
`KeyValuePairType` (`statisticalGrid.xsd:302`, `urbanObject.xsd:91`). It occurs exactly once and has seven
single-element alternatives (`stringValue`, `intValue`, `doubleValue`, `codeValue`, `measuredValue`,
`dateValue`, `uriValue`).

### Existing precedent

- **gml-objects `GeometricPositionList`** models the GML choice between `posList` and a list of
  `pos`/`pointProperty` elements as two fields. `setPosList(...)` clears `geometricPositions`.
- **The hand-written i-UR module for citygml4j 2.x** (`AbstractKeyValuePair`) does the same for
  `KeyValuePair`: one typed field per alternative, each `setXxxValue(...)` calls `unsetValue()` first, plus
  `isSetValue()`/`unsetValue()` for the whole group and factory methods such as `ofStringValue(key, value)`.

### Generated code

1. **Fields:** one typed field per alternative, named and typed exactly like a normal optional element.
2. **Setters:** each setter clears the other alternatives of the same choice. For a choice between sequences
   (the `posList` vs. `pos*` case), the setters of one branch clear all fields of the other branches.
3. **Group methods:** `isSet<Group>()` and `unset<Group>()` for the choice as a whole. The group name comes
   from the common suffix of the alternatives ("Value" for i-UR), falls back to `choice`, and can be
   overridden in the mapping file.
4. **Adapters:** no special logic. Reading handles one `case` per element name, as usual. Writing is an `if`
   chain in schema order; at most one alternative is set, so the output stays valid.

### Why not a single `Object` field or a sealed interface with records

- **The reflection defaults keep working unchanged.** `ADEEnvelopeBuilder` and `ADEGeometryInfoBuilder` scan
  typed fields, so a geometry alternative is found and its LoD derived from its name, like any other property.
- **The API stays typed and matches the rest of citygml4j.** Users get `getCodeValue()` instead of an
  `Object` to cast, and no wrapper types for simple values.

### Repeating choices

A choice with `maxOccurs` > 1, whose alternatives can appear mixed in any order, cannot be mapped to separate
lists without losing the order between alternatives. For that case the generator would emit a small item
class with the exclusive fields above and store a `List<Item>`, which keeps the order. This case does not
occur in any of the profiled schemas, so a first version can stop with a clear error message instead.

## Envelope and geometry info: rely on the defaults

citygml4j features provide `updateEnvelope(Envelope, EnvelopeOptions)` and `updateGeometryInfo(GeometryInfo)`.
For ADE classes that do not override them, `AbstractFeature` falls back to reflection-based defaults
(`ADEEnvelopeBuilder`, `ADEGeometryInfoBuilder` in `citygml4j-core/.../model/core`). The same applies to
`ADEProperty` subclasses. The defaults scan all fields of the ADE class and of its ADE superclasses.

- **Envelope:** follows geometries, features, inline and by-reference properties, array properties, nested ADE
  `GMLObject`s, collections, arrays and maps, with a visited set against cycles.
- **Geometry info:** collects `GeometryProperty` and `ImplicitGeometryProperty` fields, including those in
  collections, arrays and maps. The LoD comes from `@LevelOfDetail` if present, otherwise from the field name
  (`CityGMLPatterns.LOD_FROM_PROPERTY_NAME`, `^lod(-?\d+).*`), otherwise `Integer.MIN_VALUE`.

Consequences for the generator:

- It does not need to generate `updateEnvelope` or `updateGeometryInfo` overrides. Generating them would
  even switch off the defaults, because the defaults only run when the class does not declare the method.
- It only has to store every ADE property as an instance field, which the templates do anyway.
- `@LevelOfDetail` is only needed when a geometry property's LoD is known but its name does not start with
  `lod<N>`. The XSD rarely expresses that, so the generator would normally emit no annotation (or take the
  LoD from the override file). On `lod0GenericGeometry` in the sample, the annotation is redundant.
- The geometry-info default only collects geometry properties held directly by the ADE class. It does not
  descend into nested objects reached through properties. This is intended and matches the core model: none
  of the 33 `updateGeometryInfo` implementations in `citygml4j-core` follows a property to its object; each
  adds only the feature's own geometry properties (for example `AbstractSpace`, `AbstractThematicSurface`).
  Nested features are covered by `getGeometryInfo(true)`, which visits every feature. The envelope, in
  contrast, does include nested objects, in the core model (for example `AbstractBuilding` includes its
  installations and constructive elements) as well as in the ADE default.

## Visitor dispatch: `accept` overrides

ADE classes whose superclass declares `accept(ObjectVisitor)` must override it with
`visitor.visit((ADEObject) this)`. Otherwise visitors dispatch the object as the core superclass, the ADE
walker's `visit` method for it never runs, and properties only the ADE walker knows about are not walked. That
also hides nested features from `getGeometryInfo(true)`. The generator rule is mechanical: override `accept`
whenever any superclass declares it.

The hand-written sample shows how easy this is to miss. `IndustrialBuilding`, `IndustrialBuildingPart` and
`SolarRoofSurface` have the override, because `Building`, `BuildingPart` and `RoofSurface` declare `accept`.
`MovingConstruction` extends `OtherConstruction`, which also declares `accept` (`OtherConstruction.java:68`),
but has no override. As a result, `TestADEWalker.visit(MovingConstruction)` is never called and the
`coveredBy` solar roof surfaces are not walked. This was found by reading the code; it has not been confirmed
by running it.

## ADE walker: generated

Decided: the generator emits an `ADEWalker` subclass, although walking would work without one.

`ObjectWalker.visit(ADEObject)` has a reflection default, like envelope and geometry info. If no walker has a
`visit` method for an ADE class, it calls the `visit` method of the nearest superclass and then walks all fields
of the ADE classes below it (`ADEWalkerHelper.visitFields`). The default is not enough for users who write their
own algorithm, though. The documented pattern (`processing_citygml/ADEObjectWalker.java` in the samples) is to
subclass the ADE walker, override `visit(BuildingUnderground)`, and call `super.visit(...)` to continue walking.
A user could also declare `visit(BuildingUnderground)` in an `ObjectWalker` subclass, but once such a method
exists, the field walk is skipped for that class, and `visitFields` is package-private, so there is nothing to
call to continue. The generated walker provides that continuation.

Rules:

1. One `visit(X)` method per ADE class: abstract and concrete object types, and hook types such as
   `BuildingProperties`.
2. Each method first walks the supertype: `visit((AbstractBuildingUnderground) x)` for an ADE supertype,
   `walker.visit((AbstractOccupiedSpace) x)` for a core supertype.
3. It then walks every property declared by that class that can hold objects: properties, geometries and
   nested ADE objects. Simple values (`String`, numbers, enums) are skipped.

Walking therefore gives the same result whether the generated walker is loaded or not. The hand-written
`TestADEWalker` walks less than the reflection default: it skips `lod0GenericGeometry` and
`energyPerformanceCertifications`. The generated walker walks them.

## Proposed approach

A separate module, usable as a CLI, using JavaPoet with an optional mapping file for overrides. It generates
once (see question 1), so a Gradle plugin is not needed. Milestones that each prove something:

1. Generate the 3.0 TestADE and compare the result with `citygml4j-samples/.../implementing_ades`. Then
   round-trip a sample dataset.
2. Generate the 2.0 TestADE and round-trip `TestLod2OtherConstructions.gml` and
   `TestLod4IndustrialBuildings.gml` from `extension-test-ade/resources/datasets`.
3. Run Noise ADE (the smallest real one), then Energy ADE 3.0, i-UR and 3CIM as stress tests. Energy ADE 3.0
   comes with 20 `.gml` test datasets in `C:\devel\vcs\Energy_ADE\test_data` and `FME\input_citygml`
   (for example `Alderaan_Energy_ADE_All.gml`), which can be used for round-trip tests.

## Milestone 1 design

Agreed 2026-12-21.

### Module

Gradle module `citygml4j-ade-generator`, a CLI tool (`application` plugin), not published. Dependencies:
`citygml4j-xml` (XSOM, `CityGMLSchemaHandler`, adapters, `XMLObjects` registry), Palantir JavaPoet, and Jackson for
the optional JSON mapping file. Base package `org.citygml4j.ade.generator`:

| Package | Content |
|---|---|
| (root) | `AdeGenerator`, the CLI entry point |
| `config` | generator configuration and mapping file |
| `model` | intermediate model: records only, no XSOM, JavaPoet or XML types |
| `xsd` | XSD front end: XSOM through `CityGMLSchemaHandler`, tagged values, value-type table |
| `resolve` | `SupertypeResolver` interface and its `XMLObjects` implementation |
| `binding` | Java binding: names, plurals, property classes, heuristics, overrides |
| `codegen.model` | model classes, property classes, enums |
| `codegen.xml` | adapters, `ADEModule`, `CityGMLADE` class, walker, schema copy |
| `report` | warnings for unresolved supertypes, name clashes and skipped constructs |

Pipeline: front end → intermediate model → Java binding → back ends. The binding sits between model and back ends
because the model back end, the XML back end and later a CityJSON back end need the same Java names. Mapping-file
overrides apply there.

### Intermediate model

- `AdeModel` (name, version, CityGML version) holds `AdeNamespace`s (URI, prefix, schema source), which hold
  `TypeDef`s.
- `TypeDef` is one of `ObjectType` (abstract flag, supertype, properties), `HookType` (the `ADEOf<X>` core class
  it extends, properties) and `EnumType` (values).
- Supertypes are an `AdeRef` (namespace, name) or a `CoreRef` (citygml4j model class name). Core classes are shared
  by all encodings, so a model class name is format-neutral.
- `PropertyDef`: name, multiplicity, value, association, optional choice group, optional LoD (from tagged values),
  encodings. Values are a simple type, a library model class (`Code`, `Area`, `GeometryProperty`, …), an ADE type,
  a core type or an ADE enum. Association is `NONE`, `INLINE` (`AbstractInlineProperty`), `BY_VALUE_OR_REFERENCE`
  (`AbstractProperty`) or `FEATURE` (`FeatureProperty`).
- Element names, type names and substitution heads are attached only as XML encoding records.
- Property classes are not modelled. The binding derives one `<Target>Property` class per target and association
  that is used, so unused property types such as `IndustrialBuildingPropertyType` produce no code.

### Supertype resolution

The `XMLObjects` registry only knows concrete elements. Concrete supertypes (`bldg:Building`) resolve through the
builder registered for the element and the type argument of its `ObjectBuilder<T>`. Abstract supertypes
(`core:AbstractOccupiedSpace`) resolve through a namespace → package table to
`org.citygml4j.core.model.<module>.<Name>`, and their adapter to `org.citygml4j.xml.adapter.<module>.<Name>Adapter`
if that exists. A small table covers the GML roots (`gml:AbstractGML`, `gml:AbstractObject` or no base type →
`GMLObject`). `ADEOf*` types have a model class but no adapter.

Adapter superclass: the supertype's generic abstract adapter if there is one; `CompositeObjectAdapter` if it only
has a concrete adapter; otherwise the adapter implements `ObjectBuilder` and `ObjectSerializer` itself. A concrete
ADE type with ADE subtypes gets `Abstract<Name>Adapter<T>` plus `<Name>Adapter`, as `Facility` in the sample.

### Binding rules for TestADE

- List fields get plural names (`usage` → `usages`, `address` → `addresses`), except names ending in a preposition
  (`With`, `Of`, `By`, `In`, `On`, `To`, `For`, `From`, `At`).
- `class` 0..1, `function` 0..* and `usage` 0..* of type `gml:CodeType` make the class implement
  `StandardObjectClassifier`. `class` is always named `classifier`.
- `accept(ObjectVisitor)` is overridden whenever a superclass declares it.
- Abstract methods left open by the core superclass get a stub; `isValidBoundary` returns `false` and is reported
  for hand editing.
- Lists of simple values use `ArrayList`, lists of objects `ChildList` with `asChild`.
- With a single namespace, packages are `<base>.model`, `<base>.adapter`, `<base>.module` and `<base>.walker`,
  without a prefix segment.

### Checks

- Generate with base package `implementing_ades` and `diff -r` against the sample. Each difference is classified
  as a generator rule to fix, a sample choice that needs an override, or a sample bug.
- Round trip: compile the generated code in a test source set, read, write, compare the XML and validate it
  against the schema. `test_ade_objects_v3.gml` lacks `consistsOf`, `BuildingUndergroundPart`,
  `IndustrialBuilding(Part)`, `ElectricalAppliance`, `class`/`function`/`usage` and `address`, so a second dataset
  covering every ADE element is added.

Expected differences from the sample:

1. `MovingConstruction` gets the `accept` override (see "Visitor dispatch").
2. `BuildingUnderground.getConsistsOf()` in the sample returns `new ChildList<>(this)` without assigning it to the
   field, so parts added through the getter, including everything the adapter reads, are lost. Found by reading
   the code; the round trip should confirm it.
3. Fields are declared in schema order; the sample sometimes uses interface order. Write order is the same.
4. No `@LevelOfDetail(0)` on `lod0GenericGeometry` (see "Envelope and geometry info").
5. The walker also walks `lod0GenericGeometry` and `energyPerformanceCertifications` (see "ADE walker").

## One model for both versions

### Shared model for two existing schemas: not in v1

citygml4j already supports one model class with a 2.0 and a 3.0 adapter. Serializers are looked up by class
and namespace (xml-objects `XMLObjects.getSerializer(Class, Namespaces)`), and `CityGMLADELoader` registers
ADE modules by CityGML version and namespace. The core model works this way.

The generator cannot derive how two existing schemas correspond, though. The 2.0 and 3.0 TestADE are the only
pair available, and the 3.0 version is a redesign, not a port:

| 2.0 | 3.0 |
|---|---|
| `BuildingUnit`, `BuildingUnitPart` | `BuildingUnderground`, `BuildingUndergroundPart` |
| `Facilities`, `DHWFacilities`, `LightingFacilities` | `Facility`, `ElectricalAppliance`, `LightingFacility` |
| `OtherConstruction` (extends `core:_Site`) | `MovingConstruction` (extends `con:OtherConstruction`) |
| `IndustrialBuildingRoofSurface` (extends `bldg:RoofSurface`) | `SolarRoofSurface` (extends `con:RoofSurface`) |
| `certificationid` | `certificationId` |
| 4 hook elements on `_AbstractBuilding` | one `BuildingProperties` container |

Only `IndustrialBuilding`, `IndustrialBuildingPart`, `EnergyPerformanceCertification` and `LightingFacility`
match by name, and even those have different supertypes. A shared model would need a hand-written
correspondence file, and there is no test case for it. v1 therefore generates one model per schema. Model
package and class names should not contain the CityGML version, so that a shared model can be added later
without renaming.

Locally, i-UR is only available as a 2.0 ADE (the four schemas listed above), so TestADE is the only
confirmed pair.

### Writing to the other CityGML version: no generator work

An ADE module belongs to one CityGML version, and its objects are written only when the target is that version.
This is correct by design and matches the core model. The generator emits adapters only for the version of the
input schema.

### Follow-up: deriving a 3.0 ADE from a 2.0 ADE

A way to get a shared model without a correspondence file: derive the 3.0 schema from a 2.0 ADE schema. The
correspondence is then known by construction, and the generator produces one model with a 2.0 and a 3.0 adapter
set. Only this direction is planned; 3.0 → 2.0 is not needed.

2.0 → 3.0 is the easier direction, because CityGML 3.0 covers most of 2.0 and the citygml4j model already
follows 3.0 (for example, 2.0 `bldg:RoofSurface` is read into `con:RoofSurface`).

- **Mechanical parts:** all `_GenericApplicationPropertyOf<X>` hooks for one parent become one `ADEOf<X>`
  container, which is the grouping the generator does for the model anyway. Their `maxOccurs` tagged values
  become `maxOccurs` on the container's elements. GML 3.1.1 property types with `AssociationAttributeGroup`
  become the GML 3.2 forms (for example `AbstractFeatureMemberType`). The derived schema gets its own
  namespace, set by the user.
- **Gaps:** 2.0 supertypes without a clean 3.0 counterpart, such as `tran:TransportationComplexType` in 3CIM
  and `core:_Site` in the 2.0 TestADE. For each gap the generator either refuses to derive the type or needs
  an override.
- **Round trips:** within one version always lossless. Across versions, ADE content is lossless where the
  derivation maps a construct one-to-one. Core content behaves as citygml4j already does for core objects
  without an ADE.
- **The derived schema is unofficial.** Data written with it is only valid against that schema, and other tools
  know it only if the user publishes it. Where an official 3.0 schema already exists (as for TestADE), the
  derived one will differ from it. The feature is for ADEs that exist only for 2.0.

Not in v1, but it shapes one v1 decision: the generator should read the XSD into an intermediate model of the
ADE (types, properties, multiplicities, supertypes, hooks) and generate code only from that model, not straight
from XSOM. Deriving the 3.0 version is then a transformation of the intermediate model plus an XSD writer, and
the existing code generation produces both adapter sets.

## ADEs with several namespaces

### What i-UR looks like

i-UR 1.4 is the only multi-namespace ADE in the corpus.

- Its four namespaces `uro`, `urf`, `urg` and `urt` do not reference each other. Each schema imports only GML
  and CityGML schemas and refers only to its own types.
- `UrbanRevitalizationADE.xsd` has a fifth namespace (`iur/1.4`) but no content: it only imports the four
  schemas and serves as the entry point.
- The hand-written module for citygml4j 2.13 uses one context with four `ADEModule`s
  (`UrbanRevitalizationADEContext.java:45`) and one model package per namespace (`model/uro`, `model/urf`, …),
  plus a `model/common` package with abstract superclasses for duplicated types (`AbstractKeyValuePair`,
  `AbstractDataType`).

Seven type names occur in more than one namespace (`KeyValuePairType`, `KeyValuePairPropertyType`,
`LandUseDiversionType`, `LandUseDiversionPropertyType`, `NumberOfHouseholdsType`,
`NumberOfHouseholdsPropertyType`, `TargetPropertyType`). They are of two kinds:

- **Identical copies:** `KeyValuePairType` in `urg` and `uro` (`key` plus the 7-way value choice), and
  `NumberOfHouseholdsType` in `urg` and `urf` (`class` plus `number`). These are what the 2.13 module merges
  into `common` classes.
- **Same name, different type:** `LandUseDiversionType` extends `StatisticalGridType` and adds two properties in
  `urg`, but extends `UrbanFunctionType` and adds nothing in `urf`.

These pairs and `TargetPropertyType` were compared; the property types only by name. Telling the two kinds
apart needs a structural comparison.

### Rules

1. **One Java package per namespace.** Needed anyway, because the duplicate names would clash in one package.
   The default package is a configured base package plus the namespace's prefix from the schema (`…uro`), not a
   name derived from the namespace URI.
2. **One `CityGMLADE` per run, one `ADEModule` per namespace that declares components.** A namespace without
   content, like the `iur/1.4` entry schema, gets no module. citygml4j 4 supports this already:
   `getADEModules()` returns a list, and `CityGMLADELoader` registers modules by CityGML version and
   namespace.
3. **No automatic merging of duplicates.** Each namespace gets its own classes. The generator reports
   structurally identical types, and since the code is generated once, the user can move them to a common
   superclass by hand, as the 2.13 module does.
4. **References between namespaces** do not occur in i-UR but are possible in other ADEs. XSOM resolves the
   imports, and in Java they are imports across packages, cycles included. Types only need to be resolved
   across all ADE namespaces of the schema set.
5. **ADE namespaces** are all target namespaces in the input schema set that `CityGMLSchemaHandler` does not
   already know (CityGML, GML, xAL).

## Enumerations and restricted types

### Enumerations: Java `enum`, as in the core model

All 6 enumeration types of the corpus are in Energy ADE 3.0:

| XSD type | Values |
|---|---|
| `InterpolationTypeValueType` | 13 (`averageInPrecedingInterval`, …, `succeedingTotal`) |
| `ThermalStatusValueType` | 5 (`isOnlyHeated`, …, `unknown`) |
| `WavelengthRangeType` | 4 (`solar`, `infrared`, `visible`, `total`) |
| `NetworkConnectionStatusValueType` | 4 (`connected`, …, `unknown`) |
| `ResourceStatusValueType` | 3 (`actual`, `potential`, `unknown`) |
| `SurfaceSideType` | 2 (`inside`, `outside`) |

The generator emits a Java `enum` following the template of the 15 core enums such as `RelativeToTerrain`:
each constant holds its XML value, with `toValue()` and `fromValue(String)`. `fromValue` returns `null` for an
unknown value, and the adapter passes that to the setter (as `AbstractCityObjectAdapter.java:57` does), so an
unknown value is lost on read. That is acceptable: an XSD enumeration is closed, so such a value makes the
document invalid, and citygml4j already treats its own enums this way. Open value lists are code lists
(`gml:CodeType`), which map to `Code`.

An `unknown` value in the schema (in 3 of the 6 types) is an ordinary value and becomes an `UNKNOWN` constant.

Naming:

- **Class names** drop the `Type` suffix, as in the core model (`RelativeToTerrainType` → `RelativeToTerrain`),
  giving `ThermalStatusValue`, `SurfaceSide`, `InterpolationTypeValue`.
- **Constant names** convert camelCase to UPPER_SNAKE_CASE (`isOnlyHeated` → `IS_ONLY_HEATED`). Values that are
  not valid Java identifiers (leading digit, `-`, spaces) need cleaning; none occur in the corpus.

### Restricted strings and unions

- **A string restriction without an enumeration** becomes `String`, and the generator does not check its
  facets. The corpus has two, both in 3CIM: `BAS-006Type` (no facet) and `UUIDType` (a pattern).
- **A union that contains an enumeration,** for example an enumeration plus strings matching a pattern, does not
  occur in the corpus. GML has one: `gml:NilReasonEnumeration` (five values plus the pattern `other:\w{2,}`),
  and `gml:NilReasonType` adds `anyURI`. gml-objects models it as `NilReason`: a `String` value, a setter
  taking `NilReasonEnumeration`, and `setValue(String)`, which accepts only an enum value, a match of the
  pattern or a URI, and otherwise ignores the value.
  - **Later:** generate a class following the `NilReason` template, with an enum for the predefined values.
  - **v1:** map such a union to `String`, without a warning. Every valid value is kept; only the typed enum is
    missing, and since the code is generated once, the user sees the `String` field.

CityJSON extensions use `enum` 55 times, many of them inline, so names would have to be generated there. That
belongs to the later CityJSON path.

## CityJSON: compiling extension schemas

### No CityJSON from an XSD in v1

`citygml4j-cityjson` has a full extension mechanism of its own:

- An extension implements `Extension` (name, CityJSON version, location of its `.ext.json` schema). Builders
  and serializers are found through `@CityJSONElement(name, schema, version)`.
- New city object types such as `+IndustrialBuilding` get their own builder and serializer.
- Extension attributes on core objects: attributes the core adapter leaves unread are looked up by name in the
  registered builders (`CityJSONBuilderHelper.java:505`); anything not found becomes a generic attribute. ADE
  properties are written through `helper.addADEProperty`.
- Extra root properties map to `ADEOfCityModel`.

The model classes are shared between XML and CityJSON. Still, generating CityJSON support from an XSD is out of
scope for v1. There is no extension implementation to compare against (no class implements `Extension` in
citygml4j, the samples or the other projects under `C:\devel\java`), and the mapping is a design task: which
ADE features become CityObjects, how data types, non-parent feature references, geometry properties, measures
and codes are encoded. Users can write CityJSON adapters by hand on top of the generated model.

### Compiling `.ext.json` schemas: a separate path for later

Existing CityJSON extension schemas could be compiled to a citygml4j extension (model plus CityJSON adapters),
in parallel to the XSD path. The 10 extensions in `C:\devel\ogc\extensions\extensions` (12 versions) were
profiled, using the latest version of each. All target CityJSON 2.0.

| Extension | Extra attributes | Extra city objects | Extra root properties | Extra semantic surfaces | Definitions |
|---|---|---|---|---|---|
| dynamizer 2.0.0 | 1 attribute on 33 types | 5 | – | – | 11 |
| energy-space-heating 1.1.1 | 2 on 33 types, plus 7 more on `Building`/`BuildingPart` | 18 | 1 | – | 11 |
| lcc 0.3.0 | 1 on `_AbstractCityObject` | – | 1 | – | – |
| multiroofs 0.1.0 | 16 on `Building` | – | – | – | – |
| noise 2.0.0 | 12 on `Building`/`BuildingPart` | 3 | – | – | 2 |
| perception 0.6.0 | 5 on `Building`/`BuildingPart` | – | – | – | – |
| quality 1.0.1 | 5 on `Building` | 1 | – | – | 17 |
| shed 0.1.1 | – | 1 | – | 1 | – |
| val3dity 0.3.0 | 1 on 33 types | – | 1 | – | 9 |

4 of the 10 extensions add only attributes and root properties.

Easier than the XSDs:

- **Supertypes are trivial.** All 28 new city object types extend `_AbstractCityObject`, directly or through
  another extension type (three Energy facility types extend `+Energy-Facilities`). None extends a concrete
  core type. What remains is a mapping decision: which citygml4j class `_AbstractCityObject` stands for. A city
  object with solid geometry (`+Energy-ThermalZone`) fits `AbstractSpace`, one with surfaces only
  (`+Energy-ThermalBoundary`) fits `AbstractThematicSurface`.
- **Core type names can be resolved through a registry.** The keys of `extraAttributes` (`Building`,
  `BuildingRoom`, `TINRelief`, …) resolve to citygml4j classes through the builders registered in
  `CityJSONContext`, like the `XMLObjects` lookup on the XSD path.

Harder than the XSDs:

- **Unions of value types.** `oneOf` occurs 21 times. 10 occurrences list the allowed geometry types of a
  city object (8 of them only one type). The other 11 are unions of value types whose alternatives have no
  names: number or object with a unit (quality's `distance-value`), string or object (dynamizer's `CodeValue`),
  single value or array, and `number`/`string`/`boolean` (val3dity). The `xs:choice` mapping (one field per
  named alternative) does not fit directly; the generator has to make up field names or use one field of a
  common type.
- **One attribute on many types.** dynamizer, val3dity and energy-space-heating attach the same attribute to 33
  city object types. In citygml4j an ADE property belongs to one `ADEOf<X>` class, so the generator has to
  find a common supertype or generate one property class per type. lcc targets `_AbstractCityObject` directly.
- **Weak typing.** Each extension defines its own measure type (`Energy-Measure`, noise's `measure`, quality's
  value-or-object-with-unit), and none can be recognised automatically as a GML measure. `enum` occurs 55
  times (see question 5).
- **Anonymous nested objects** (up to 3 levels deep) need generated class names.
- **Prefixed attribute names** such as `+noise-buildingLDenMax` and `+energy-floorArea` need the prefix
  removed for Java names, configured per extension.

Special cases:

- **dynamizer** is the CityGML 3.0 Dynamizer module written as an extension. citygml4j already has those
  classes in its core model (`model/dynamizer`), but no CityJSON adapter package for them. It needs
  hand-written adapters onto the core model, not generated code.
- **noise 2.0.0** is the CityJSON counterpart of the Noise ADE (XSD available locally), and
  **energy-space-heating** is a CityJSON form of the Energy ADE. One model for both forms is the problem of
  question 4 again and stays out of scope.

Test material: every extension comes with example datasets (16 files across the latest versions, one of them
CityJSONL), usable for round-trip tests.

### What v1 prepares

Treat the generator as front ends (XSD in v1, `.ext.json` later) → intermediate model → back ends (model
classes and XML adapters in v1, CityJSON adapters later). v1 does not parse `.ext.json` or generate CityJSON
adapters, but:

1. **The intermediate model contains no XML.** No XSOM objects; element names, namespaces, substitution groups
   and 2.0 hook names are attached as encoding information, so a CityJSON front end can attach its own
   (`+` type names, attribute names, extended CityObject types).
2. **Supertype lookup sits behind an interface,** implemented through `XMLObjects` for XSDs and through
   `CityJSONContext` for CityJSON.
3. **The model back end is independent of the XML back end.**
4. **Java names are configurable,** not derived from an XML namespace only.
5. **No assumption that every type has a global name or that a property attaches to exactly one parent type.**

## Gap in the test material

The i-UR, Noise and 3CIM modules are all written for citygml4j 2.13, so none of them can serve as a reference
output for 4.x. The existing `energy-ade-citygml4j` module is also written for citygml4j 2.13, and it
implements Energy ADE 1.0, a different schema from Energy ADE 3.0, so it is not a reference either. After milestone 1, the only checks for those ADEs are round-trip tests and schema
validation of the written files.

## Open questions

All six questions have been decided; the entries say where the details are.

1. **Generate once, or regenerate on every build?** Decided: generate once. The generated code is a starting
   point that the user commits and owns, and edits like hand-written code. Overrides can therefore be hand
   edits, and the mapping file stays small. Regenerating on every build would need every manual decision in
   the mapping file, a hook mechanism for custom logic such as `isValidBoundary`, and a generator that never
   needs hand fixes. Its benefits (cheap schema changes, generator fixes reaching existing modules, upgrades by
   regenerating) do not justify that: there are few ADEs, and once stable they rarely change. When an ADE
   schema does change, the user regenerates and merges the result with their edits, for example with git.
2. **CityJSON.** Decided: no CityJSON support generated from an XSD, at least in v1; the mapping from XSD to
   CityJSON is a design task, not a mechanical one. Compiling existing CityJSON extension schemas
   (`.ext.json`) is a separate path for later, and v1 prepares its architecture for it. See "CityJSON:
   compiling extension schemas" above.
3. **ADEs with several schemas and namespaces.** Decided. See "ADEs with several namespaces" above.
4. **One model for both versions of an ADE?** Decided: not in v1. See "One model for both versions" above.
5. **Enumerations: Java `enum` or `String`?** Decided: Java `enum`. See "Enumerations and restricted
   types" above.
6. **Stability across citygml4j versions.** Supertypes and adapters are looked up from the `XMLObjects`
   registry when the code is generated. Generated code is therefore tied to the citygml4j version it was
   generated against. Settled by question 1: the generated code is owned by the user like a hand-written
   module, so a citygml4j upgrade is handled the same way as for any hand-written ADE module.

Not an issue in this corpus: none of the 8 profiled schemas uses `nillable`, so voidable properties with
`nilReason` do not need handling in a first version.
