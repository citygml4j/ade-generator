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
- **Value and property types:** the profiled schemas use 36 distinct non-ADE types. Only the types with text
  content (codes, measures, `MeasureListType`, `TimeIntervalLengthType`, `app:Color`) need a hand-written table.
  Property types such as the geometry properties or `core:AddressPropertyType` wrap one global element and resolve
  through the registry like supertypes (see "XSD front end"). `xs:*` types map to simple types, and
  `gml:integerList` is a list of them, read through `TextContent`. gml-objects has adapters for all of them except
  `gml:UnitOfMeasureType`, used 3 times in Energy ADE 3.0.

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
- **2.0 supertypes without a clean 3.0 equivalent** may not resolve. The resolver reports `core:_Site` (TestADE
  2.0), `bldg:_BoundarySurface` (TestADE 2.0, Energy ADE 3.0) and `tran:_TransportationObject` (Noise). 3CIM's
  `tran:TransportationComplexType` does resolve, to citygml4j's deprecated `TransportationComplex` class.

## What needs heuristics or configuration

The sample makes some choices that the XSD alone does not determine:

- **Code properties:** `class`, `function` and `usage` became `StandardObjectClassifier`, and `class` was
  renamed `classifier`. A heuristic can detect this pattern.
- **LoD geometry:** `lod0GenericGeometry` carries `@LevelOfDetail(0)`, which can be derived from the name. The
  generator emits it whenever the LoD is known (see "Envelope and geometry info").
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
- Decided 2026-12-21: the generator emits `@LevelOfDetail(n)` whenever a geometry property's LoD is known, even
  if the field name gives the same LoD. The default reads the Java field name, and the generated code is edited
  by hand afterwards: if `lod0GenericGeometry` is later renamed to `genericGeometry`, only the annotation keeps
  the LoD. It also matches the sample. The LoD is known, in this order of precedence, from:
  1. the mapping file, which can set it for any property, including one whose name carries no LoD (see
     "Mapping file");
  2. a ShapeChange `lod` tagged value in the schema (`PropertyDef.lod`);
  3. the XML element name, matched against `CityGMLPatterns.LOD_FROM_PROPERTY_NAME`. The XML name is used, not
     the Java field name, so a renamed field still gets the right LoD.
- The annotation only has an effect on fields holding a `GeometryProperty` (all GML geometry properties extend
  it) or an `ImplicitGeometryProperty`, directly or in a list (`ADEGeometryInfoBuilder.updateGeometryInfo`).
  The generator emits it only there. A LoD set in the mapping file for any other property is reported as a
  warning and ignored; a LoD from the element name of a non-geometry property (`lod1Height` of type
  `gml:LengthType`) is ignored without a warning.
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

Rules as built, with refinements (empty methods, list copies), are in "XML code generation".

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
`citygml4j-xml` (XSOM, `CityGMLSchemaHandler`, adapters, `XMLObjects` registry), Palantir JavaPoet, picocli for the CLI, and Jackson for
the optional JSON mapping file. Base package `org.citygml4j.ade.generator`:

| Package | Content |
|---|---|
| (root) | `ADEGenerator` (the pipeline) |
| `cli` | command line tool: `Launcher`, `GenerateCommand` and logging, see "Command line and logging" |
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

- `ADEModel` (name, version, CityGML version) holds `ADENamespace`s (URI, prefix, schema source), which hold
  `TypeDef`s.
- `TypeDef` is one of `ObjectType` (abstract flag, supertype, properties), `HookType` (the `ADEOf<X>` core class
  it extends, properties) and `EnumType` (values).
- Supertypes are an `ADERef` (namespace, name) or a `CoreRef` (citygml4j model class name). Core classes are shared
  by all encodings, so a model class name is format-neutral.
- `PropertyDef`: name, multiplicity, value, association, optional choice group, optional LoD (from tagged values),
  encodings. Values are a simple type, a library model class (`Code`, `Area`, `GeometryProperty`, …), an ADE type,
  a core type or an ADE enum. Association is `NONE`, `INLINE` (`AbstractInlineProperty`), `BY_VALUE_OR_REFERENCE`
  (`AbstractProperty`), `BY_REFERENCE` (`AbstractReference`) or `FEATURE` (`FeatureProperty`).
- The association says how the target is held, not what it is. gml-objects has two more property kinds:
  `AbstractArrayProperty` (GML array properties, reported as errors, see "XSD front end") and the deprecated
  `AbstractMetadataProperty` (ignored). Geometry needs no kind of its own: GML geometry properties are
  `BY_VALUE_OR_REFERENCE` with a library target, and the binder uses the existing class (`MultiSurfaceProperty`
  extends `GeometryProperty`). Only an ADE that defines its own geometry type would need more: its property class
  should then extend `GeometryProperty`, decided from the target's supertype chain. No profiled ADE does this.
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

Implemented 2026-12-21 in `resolve.XMLObjectsSupertypeResolver` for model classes; adapters are found by
`resolve.AdapterResolver` (see "XML code generation"). The
namespace → package table is not written by hand: it is derived from `XMLObjects.getObjectTypes()`, the packages of
all classes registered for a namespace. An abstract element resolves only if exactly one of those packages has a
class of that name, which also covers GML, whose classes are spread over several packages (`gml:AbstractSurface` →
`geometry.primitives.AbstractSurface`). 2.0 and GML 3.1.1 names lose their underscore and get `Abstract` if missing
(`core:_CityObject` → `AbstractCityObject`, `gml:_Geometry` → `AbstractGeometry`). The GML roots table has the 3.2
and 3.1.1 names of `AbstractObject`, `AbstractGML` and `AbstractFeature`.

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
  for hand editing. (Replaced after milestone 3 by a generated `isValidBoundary`, see "Mapping file: boundaries and
  choice group names".)
- Parent relations follow the rules in "Parent relations: `Child` and `ChildList`" below.
- With a single namespace, packages are `<base>.model`, `<base>.adapter`, `<base>.module` and `<base>.walker`,
  without a prefix segment.

### Parent relations: `Child` and `ChildList`

citygml4j keeps a parent link on every model object (`org.xmlobjects.model.Child`). `GMLObject`, which every
generated class extends directly or through a core class, provides `asChild(T)` and `asChild(List<T>)`; the latter
wraps any list into a `ChildList` with the object as parent. `ChildList` sets the parent on `add`, `addAll`, `set`
and `replaceAll`.

Rules:

1. **Child or not is decided by the field's Java type**, not by the XSD: a type is a child if it implements
   `Child`. The generator checks this by reflection for library and core classes, which are on its classpath.
   Generated model and property classes are always children. Strings, numbers, booleans, `java.time` types, URIs
   and enums are not. The reflection check also covers less obvious cases: `Code`, `Measure`, the measure types
   and `Color` extend `GMLObject` and are children.
2. **Single child field:** the setter is `this.x = asChild(x)`.
3. **List of children:** the field is declared as `List<T>`. The getter creates `new ChildList<>(this)` on first
   use and assigns it to the field. The setter is `this.xs = asChild(xs)`, so a list passed in from outside also
   gets the parent.
4. **Simple values:** plain assignment. Lists are an `ArrayList`, created on first use in the getter and assigned
   to the field.
5. **Choices:** the setter of one alternative clears the others by setting them to `null`, as gml-objects'
   `GeometricPositionList.setPosList` does. Exclusivity only holds through setters: adding to a list alternative
   through its getter does not clear the others, as in the precedent. Reading valid XML fills only one alternative.
6. **Property classes** only call `super(object)` or `super(href)`. The base classes (`AbstractInlineProperty`,
   `AbstractInlineOrByReferenceProperty`, `FeatureProperty`) set the parent in `setObject`/`setInlineObject`. An
   object held by reference (`setReferencedObject`) is deliberately not a child.
7. **Hooks** (`ADEOf<X>` subclasses) need nothing extra: `AbstractFeature.getADEProperties()` is a `ChildList`, and
   `addADEProperty` adds to it.
8. **Adapters** only go through getters and setters (`object.getUsages().add(...)`, `object.setClassifier(...)`),
   so every object read from XML gets its parent.

Checked 2026-12-21 against the examples:

- **citygml4j-core** (649 fields in `org.citygml4j.core.model`, scanned from source, element types classified by
  reflection): all 170 child lists follow rule 3 exactly, and 228 of 233 single child setters use `asChild`. The
  other 5 were gaps in citygml4j itself, not exceptions to the rule: `X3DMaterial.setDiffuseColor`,
  `setEmissiveColor`, `setSpecularColor`, `ColorPlusOpacity.setColor` (`Color` is a child) and
  `PointCloud.setMimeType` (`Code`). A second scan over all assignments found the same gap in the constructors of
  `ColorPlusOpacity`, `PointCloud` and `RoomHeight`. All fixed 2026-12-21, with `ChildParentTest` in
  citygml4j-core. Lists of simple values use a lazily assigned `ArrayList`, except
  `TexCoordGen.getAxisLabels()`, which returns the field as is.
- **The sample** (20 fields) follows rules 1–4 except `BuildingUnderground.getConsistsOf()`, which created the
  `ChildList` without assigning it. Confirmed by `ConsistsOfTest` in citygml4j-samples: a part set through the
  setter was written, but 0 instead of 1 parts came back on reading, and adding through the getter was lost.
  Fixed 2026-12-21; the test passes.
- Rules 5–8 were checked against the library code named in each rule.

### Checks

- Generate with base package `implementing_ades` and `diff -r` against the sample. Each difference is classified
  as a generator rule to fix, a sample choice that needs an override, or a sample bug.
- Contract test on the generated classes, no data needed: for every list of children, the getter returns the
  same `ChildList` on a second call and its parent is the object; adding an element sets the element's parent.
  For every single child field, the setter sets the parent. For every choice, a setter clears the other
  alternatives. This would have caught the sample's former `consistsOf` bug directly.
  Implemented 2026-12-22 in `ModelContract` (test: `ModelContractTest`), driven by the binding and run by
  reflection on compiled classes. Per list field: the getter returns the same list twice, an element added
  through it is kept, `isSet` turns true, and for children the list is a `ChildList` whose parent is the object
  and the element gets the object as parent; a list passed to the setter is kept and, for children, wrapped with
  the object as parent. Per single field: the getter returns the value set, and the setter sets the parent of a
  child. Per choice: setting an alternative of another branch clears the first. Per property class (not
  references): the `(Target)` constructor makes the property the parent of its object. Fields of abstract classes
  are checked on a concrete subclass. Results: generated TestADE 142 checks, hand-written sample 142, `values.xsd`
  80, all passing. With the sample's former `getConsistsOf()` put back into the generated class, the check reports
  exactly three violations for `consistsOf`: a new list on each call, the added element lost, `isSet` false.
- Round trip: compile the generated code in a test source set, read, write, compare the XML and validate it
  against the schema. After reading, walk the objects and assert that every child held in a field declared by an
  ADE class has that ADE object as parent; objects held by reference are skipped. Fields of core classes are
  citygml4j's responsibility and are not checked here. Implemented 2026-12-22 in `RoundTripRunner.checkParents` (tests in `RoundTripTest`):
  after reading, a reflective walk over the whole object graph checks each child held, directly or in a list, in
  a field declared by an ADE class; referenced objects sit in gml-objects fields of the reference classes and are
  not checked. `test_ade_objects_v3.gml` gives 7 checked children with the generated module and 7 with the
  sample, `values.gml` 11, all with the right parent. With `asChild` removed from the generated
  `BuildingProperties.setFloorArea`, the check reports exactly `BuildingProperties.floorArea`. Lost objects, such as the `consistsOf` parts, are not
  visible to this check; only the XML comparison finds them, given data that contains them. `test_ade_objects_v3.gml` lacks `consistsOf`, `BuildingUndergroundPart`,
  `IndustrialBuilding(Part)`, `ElectricalAppliance`, `class`/`function`/`usage` and `address`, so a second dataset
  covering every ADE element is added.
  Added 2026-12-22 as `test_ade_all_v3.gml` in the generator's test resources: all 11 concrete elements and all 16
  properties of `testADE.xsd`, with `codeSpace` and `uom` attributes, repeated properties, two `xlink:href`
  references (`equippedWith`, `consistsOf`), a part inside `BuildingUnderground`, an `IndustrialBuildingPart` inside
  an `IndustrialBuilding`, and surfaces with and without `remark`. The test checks that the dataset's element set
  equals the schema's. Results: the generated module writes the same document as the sample module; ADE element
  counts, attributes and text are unchanged after the round trip, except that a `gml:AreaType` value is written
  as a double (`1200.0`), so the dataset uses that form. The input, and the output written with the generated
  module, are valid against the CityGML schemas plus `testADE.xsd` (`RoundTripRunner.validate`, using
  `CityGMLContext.getDefaultSchemaHandler().getSchemas()`, which includes the loaded ADE's schema). With a
  required `certificationId` removed, the validation reports one error. The parent check covers 32 children with
  the generated module and 32 with the sample, all with the right parent.

Expected differences from the sample:

1. `MovingConstruction` gets the `accept` override (see "Visitor dispatch").
2. (Resolved.) `BuildingUnderground.getConsistsOf()` in the sample returned `new ChildList<>(this)` without
   assigning it to the field, so parts added through the getter, including everything the adapter reads, were
   lost. Confirmed and fixed in the sample on 2026-12-21, so this is no longer a difference.
3. Fields are declared in schema order; the sample sometimes uses interface order. Write order is the same.
4. The walker also walks `lod0GenericGeometry` and `energyPerformanceCertifications` (see "ADE walker").

`@LevelOfDetail(0)` on `lod0GenericGeometry` is generated as in the sample (decided 2026-12-21), so it is no
longer a difference.

### Mapping file

Optional JSON file (`--mapping`, since the configuration file its `mapping` object, see "Configuration file") with overrides, read with Jackson into `config`. Entries refer to schema
components in the form the report uses for its subjects, so a reported problem can be copied into the file:
`<prefix>:<TypeName>` for a type and `<prefix>:<TypeName>/<element>` for a property, where `<TypeName>` is the
XSD type name. Only the LoD entry is defined so far; the other overrides named in this document (choice group
names, plural names, the namespace prefix, `isValidBoundary`) will be added in the same structure when they
are implemented. Milestones 2 and 3 added `name`, `maxOccurs`, hook keys `<prefix>:<element>` and namespace
prefixes (see "Milestone 3 design"); after milestone 3 came `types` with `boundaries` and the property entry
`group` (see "Mapping file: boundaries and choice group names").

```json
{
  "properties": {
    "test:AbstractBuildingUndergroundType/genericGeometry": { "lod": 2 }
  }
}
```

- `lod` sets the LoD of a geometry property and overrides a tagged value or the element name (see "Envelope and
  geometry info"). This is how a property whose name carries no LoD gets `@LevelOfDetail`.
- An entry that matches no property in the schema is reported as an error, so that typos are not silently
  ignored.

### XSD front end

Implemented 2026-12-21 in `xsd.XSDFrontEnd` (tests: `XSDFrontEndTest`, `ValueTypesTest`, `CorpusTest`). Rules as
built:

- **ADE namespaces:** the input schema's namespace, plus the target namespaces in the parsed schema set that a
  fresh `CityGMLSchemaHandler` does not know and whose types or elements use GML or CityGML. The last condition
  keeps out the ShapeChange AppInfo schema that TestADE 2.0 and 3CIM import for annotations. (XSOM does not keep
  the source documents here, so the imports cannot be checked directly.) Prefix and `version` come from each
  schema document's root element (XSOM keeps neither). The Noise ADE binds its namespace as the default namespace,
  so it has no prefix; codegen will need one from the mapping file or a default.
- **Kinds of named ADE complex types:** a type used by a global element is an object type, or a hook if its base
  is a non-ADE `ADEOf*` type. A type without an element that wraps exactly one global element is a property type
  and produces no `TypeDef`. Any other type is an object type without an element. A `TypeDef` is named after its
  element, otherwise after its type without the `Type` suffix.
- **Supertype key:** the front end hands the resolver the QName of the base type's unique global element
  (`core:AbstractOccupiedSpace`, `bldg:ADEOfAbstractBuilding`). A base of `anyType` maps to `gml:AbstractObject`,
  the only head an `anyType`-based element can substitute. `SupertypeResolver<QName>` is therefore keyed by element
  names, which matches the `XMLObjects` registry.
- **Values:** `ValueTypes` holds only types with text content, for GML 3.1.1 and 3.2: codes, measures,
  `MeasureListType`, `TimeIntervalLengthType`, `ReferenceType` (adapter by naming convention), and the 2.0 and 3.0
  appearance colors (no adapter; read and written as a double list through `fromList`/`toList`).
  `gml:UnitOfMeasureType` is listed as unsupported. `ValueTypesTest` loads every model class and adapter.
  Every property type, ADE, GML or core, anonymous or named, becomes the wrapped element's class with an
  association: `FEATURE` if derived from `gml:AbstractFeatureMemberType`, else `BY_VALUE_OR_REFERENCE` if any type
  in the chain has `gml:AssociationAttributeGroup`, else `INLINE`. So `core:AddressPropertyType` becomes the core
  value `Address` and `gml:GeometryPropertyType` the core value `AbstractGeometry`, both `BY_VALUE_OR_REFERENCE`.
  The binding then finds the existing property class next to the target class: `<Name>Property` for CityGML
  (`AbstractCityObjectProperty`), `<Name without Abstract>Property` for GML (`GeometryProperty`), checked by
  loading it. Simple types walk up to a built-in type (all XSD date, time and duration types included); list types
  of built-in items become a simple value with the list flag; unions become `STRING`.
- **References:** an element of type `gml:ReferenceType` with a `gml:targetElement` appinfo becomes a
  `BY_REFERENCE` property of the target, as CityGML 3.0 does for `core:relatedTo`. The schema handler is given
  XSOM's `DomAnnotationParserFactory` to keep annotations; the prefix is resolved against the namespaces in scope
  at the `targetElement` element. Without a `targetElement`, or if the target is not declared, it stays the
  untyped `Reference` (warning in the second case).
- **Arrays:** a property type whose member element repeats (`gml:*ArrayPropertyType` and ADE types built the same
  way) is an error. Before this check such a type was read as an inline property of a single member and bound to
  the wrong class without notice. No profiled ADE uses arrays.
- **Multiplicity** multiplies the occurrences of enclosing groups. Alternatives of a choice get minimum 0 and a
  `ChoiceGroup` (`choice<n>` per type, branch index); all elements of a sequence branch share the branch.
  Repeating and nested choices are reported as errors.
- **Reported, not mapped:** XML attributes (warning), wildcards (warning), element
  references inside object types, lists of non-built-in items, anonymous enumerations, complex types with simple
  content or derived by restriction, and CityGML 2.0 ADEs (errors). The values of 2.0 hook elements are mapped
  anyway, so that unsupported value types show up. LoD from tagged values is not read yet (TestADE has none).
- **Corpus check:** `CorpusTest` runs the front end over the six profiled schemas (skipped where a file is not
  available locally) and expects exactly these errors besides the generic 2.0 ones: the 2.0 supertype gaps above
  (10), `gml:UnitOfMeasureType` (3, Energy ADE) and `anyType` (1, i-UR). TestADE 3.0 and 3CIM map without errors.
  Since milestone 3 no errors are left (see "Milestone 3 design").
  TestADE 2.0 and 3CIM import the ShapeChange AppInfo schema from shapechange.net, which citygml4j does not ship,
  so XSOM downloads it: these two cases need network access.

### Binding

Implemented 2026-12-21 in `binding.Binder` (tests: `BinderTest`, `JavaNamesTest`) and `config.Mapping`. The result
(`Binding` → `BoundNamespace` → `BoundClass`/`BoundEnum`, `BoundField`, `PropertyClass`) holds JavaPoet class names
and is what both back ends will read. Rules as built, beyond "Binding rules for TestADE" and "Parent relations":

- **Packages:** `<base>.model` for one namespace, `<base>.<prefix>.model` for several. A namespace without a prefix
  is an error there.
- **Names:** class names from the `TypeDef` name; characters that are not valid in Java start a new camel-case
  word (`bas-006` → `Bas006`). A field name that is a Java keyword gets the suffix `Value`. Plurals: `y` after a
  consonant → `ies`; `s`, `x`, `z`, `ch`, `sh` → `es`; otherwise `s`.
- **Simple types:** `string`, `anyURI` → `String`; `boolean`, `integer`, `double` → boxed types; `date` →
  `LocalDate` (as the core model, read through `toLocalDate()`); `dateTime`, `time` and the `g*` types →
  `OffsetDateTime`; `duration` → `javax.xml.datatype.Duration`. A list type is a `List<T>` field read through
  `TextContent`; a repeated list type is an error.
- **Property class names:** a target used with one kind of association gets `<Target>Property`. If it is used with
  several, the first in the order feature, by value or reference, inline keeps that name and the others get
  `<Target>FeatureProperty`, `<Target>ReferenceProperty` or `<Target>InlineProperty`, with a warning. Library and
  core property classes with type parameters are used with wildcards (`GeometryProperty<?>`).
- **Reference classes:** an ADE target used `BY_REFERENCE` gets `<Target>Reference`, as the core model names them
  (`AbstractCityObjectReference`). For a core target the binder loads `<Target>Reference` next to the target
  class; if there is none (for example `core:AbstractSpace`), it falls back to the untyped `Reference` with a
  warning.
- **`StandardObjectClassifier`:** only if all three properties are present with the right multiplicities, and not
  if the core superclass or an ADE superclass already provides them (warning in the first case).
- **`accept` override:** on the first ADE class of a chain, if the core superclass inherits a concrete
  `accept(ObjectVisitor)` from a class. Otherwise `ADEObject`'s default method applies.
- **Stubs:** abstract methods still open in the core superclass, counting `ADEObject`'s default methods as
  implemented, emitted on the first ADE class of a chain and reported as notes. For all abstract citygml4j model
  classes this is only `isValidBoundary`; GML geometry, xAL and `gml:AbstractFeature` supertypes would get stubs for
  `accept`, `computeEnvelope` and similar methods.
- **Clash checks (errors):** a field name used twice in a class and its ADE superclasses, a getter that clashes with
  a method of the core superclass, and a Java class name used twice in a package (types and property classes
  together).
- **Mapping file:** read with unknown keys rejected; an entry that matches no property is an error, a LoD on a
  non-geometry property a warning.

Checked against the sample by reflection on its compiled classes: superclasses, abstract flags, interfaces, field
names and generic types, `@LevelOfDetail`, `@Override` on the classifier methods, `accept` (the `MovingConstruction`
difference only), stubs and the five property classes with their base class and target all match.

### Model code generation

Implemented 2026-12-22 in `codegen.model.ModelGenerator` (test: `ModelGeneratorTest`), which returns JavaPoet
`JavaFile`s, and `codegen.SourceFormatter`, which writes them in the citygml4j code style:

- **Model classes:** fields in schema order with `@LevelOfDetail`, then stubs, then getter, `isSet` (lists only)
  and setter per field, then the choice group methods, then `accept`. Accessors follow "Parent relations".
- **Choices:** a setter sets the alternatives of the other branches to `null`. Group methods are named after the
  longest common camel-case suffix of the alternatives (`codeValue`, `stringValue` → `isSetValue()`,
  `unsetValue()`), else after the group id (`isSetChoice2()`), also if the name clashes with another method.
- **Property classes:** constructors `()`, `(Target)` and, except for inline properties, `(String href)`, plus
  `getTargetType()`. Reference classes follow `AbstractCityObjectReference`: `()`, `(String href)`, `(Target)`,
  `(AssociationAttributes)`.
- **Enums:** the `RelativeToTerrain` template.
- **Stubs:** signature by reflection; the parameter name is `type` for a `Class` parameter, else the decapitalized
  type name; the body returns `false`, `0` or `null`.
- **Formatting:** JavaPoet sorts `java.*` imports first, puts a blank line between fields and enum constants, and
  wraps parameter lists at 100 columns; none of this can be configured. `SourceFormatter` reorders the imports
  (others, `javax.*`, `java.*`, static), removes those blank lines, joins the wrapped lines and adds the blank line
  citygml4j puts after a class header when a constructor or method comes first.

Checked against the sample: all 18 model files are generated, and 15 match the sample except for its license
header. `MovingConstruction` differs by the `accept` override; `AbstractBuildingUnderground` and
`BuildingProperties` differ in member order only (schema order vs. interface order).

### XML code generation

Implemented 2026-12-22 in `codegen.xml` (`XMLGenerator` with `AdapterGenerator`, `WalkerGenerator`,
`ModuleGenerator`, `XMLNames`; tests: `XMLGeneratorTest`, `RoundTripTest`) and `resolve.AdapterResolver`. The
pipeline is wired in `ADEGenerator.run()`: Java sources go to `<output>/java`, the schema files to
`<output>/resources`; nothing is written if the front end, the binding or the code generation report an error.

- **Adapter lookup:** by naming convention from the model class, `.model.` → `.adapter.` plus `Adapter`, and
  `org.citygml4j.core.model.` → `org.citygml4j.xml.adapter.` (`AddressProperty` → `AddressPropertyAdapter`,
  `GeometryProperty` → `GeometryPropertyAdapter`, `Code` → `CodeAdapter`). An abstract adapter with one type
  parameter is generic, a non-abstract one without type parameters is concrete. This is the 3.0 layout; 2.0 ADEs
  are rejected by the front end anyway. Library classes without an adapter but with a static `fromList` and a
  `toList` (`Color`, `ColorPlusOpacity`) are read and written as a double list.
- **Adapter classes:** an abstract ADE class, or a concrete one with ADE subclasses, gets a generic abstract
  adapter `Abstract<Name>Adapter<T extends Name>` (no second `Abstract` if the name starts with it) holding the
  property code; a concrete class then gets `<Name>Adapter extends Abstract<Name>Adapter<Name>` with only
  `@XMLElement`, `createObject` and `createElement`. Other classes get one concrete adapter. The base is the ADE
  superclass's generic adapter, else the core superclass's generic adapter, else `CompositeObjectAdapter` with
  `super(<Core>Adapter.class)`, else the adapter implements `ObjectBuilder` and `ObjectSerializer` (hooks,
  `gml:AbstractObject` types). A type without global element gets no `@XMLElement` and no `createElement`.
- **Reading:** one property is an `if` on namespace and local name, several a `switch` with `break`, both with
  `else super.buildChildObject(...)` if there is a superclass adapter. If an ADE superclass reads elements of the
  same namespace, the cases `return` and the superclass is called after the `if`, as in the core adapters;
  otherwise elements of the superclass would be swallowed by the `switch`.
- **Writing:** `super.writeChildElements(...)` first, then each property in schema order: `if (getX() != null)`
  or `if (isSetXs())` with a loop. The loop variable is `property` (`reference` for references), else the
  singular property name.
- **Values:** strings and URIs through `ifPresent`/`addTextContent`, other simple types through the typed
  `TextContent` methods (`ifInteger`, `ofGYear`, …), `LocalDate` through `ifDate` + `toLocalDate()` and
  `OffsetDateTime.of(v, LocalTime.MIN, ZoneOffset.UTC)` as in the core adapters, list types through the `…List`
  methods, enums through `fromValue`/`toValue`, everything else through `getObjectUsingBuilder` and
  `writeElementUsingSerializer` with the adapter. A property that holds an abstract ADE type directly is an error.
- **Property adapters:** `<PropertyClass>Adapter` extending `AbstractFeaturePropertyAdapter` (gml-objects),
  `AbstractPropertyAdapter`, `AbstractInlinePropertyAdapter` or `AbstractReferenceAdapter`, with `createObject`.
- **Module and ADE class:** one namespace gives `<base>.module.<AdeName>Module` with `<ADENAME>_NAMESPACE`,
  several give `<base>.<prefix>.module.<Prefix>Module` with `<PREFIX>_NAMESPACE`; only namespaces with types get
  a module. A namespace without prefix is an error. `getSchemaResource()` points to
  `/<base package path>/schema/<file>`; the schema files keep their layout relative to their common parent
  folder. The ADE class `<base>.<AdeName>` returns the name, the schema `version` and the modules.
- **Walker:** as in "ADE walker", with three refinements found while building it. A class whose method would be
  empty gets none (the sample has none for `EnergyPerformanceCertification`); a superclass call then goes to the
  nearest ancestor that has one. The core superclass call casts to the nearest class with an `ObjectWalker.visit`
  overload, and is left out if there is none (`GMLObject`, `ADEOf*`). Lists are walked over a copy
  (`new ArrayList<>(...)`), as in 82 of the 83 list loops of `ObjectWalker` and in the reflection default, so a
  visitor can change the list. Generated property classes are cast to their base class (`FeatureProperty<?>`,
  `AbstractProperty<?>`, `AbstractInlineProperty<?>`, `AbstractReference<?>`), nested ADE objects to `ADEObject`;
  core and library properties need no cast. Codes, measures and other values are not walked.
- **Formatting:** `SourceFormatter` also joins wrapped `throws` clauses and the closing parenthesis of wrapped
  annotations.

Checked against the sample (`XMLGeneratorTest`): all 19 adapter, module and walker files are generated, 14 match
it except for the license header. The expected differences:

1. `AbstractBuildingUndergroundAdapter` and `BuildingPropertiesAdapter`: switch cases in schema order; the sample
   reads `function` and `floorArea` earlier (it writes them in schema order).
2. `BuildingUndergroundAdapter`: `else super.buildChildObject(...)`; the sample also calls the superclass after
   reading `consistsOf`, which does no harm.
3. `TestADEModule`: the schema resource path.
4. `TestADEWalker`: explicit imports instead of `model.*`, walks `energyPerformanceCertification` and
   `lod0GenericGeometry`, and copies every list (the sample copies only `addresses`).

Round trip (`RoundTripTest`): the generated model and XML code are compiled with javac (with annotation
processing, because xml-objects finds adapters through the classindex index) and loaded in a class loader without
the samples, each run in a class loader of its own. Reading and writing `test_ade_objects_v3.gml` gives output
identical to the hand-written sample module, and every `test:` element of the input is written again. A second
schema, `schemas/values.xsd`, covers every value kind, references, a type without element, a choice, a generic
adapter implementing the interfaces, a fall-through `switch` and a generic adapter on `CompositeObjectAdapter`; its
dataset round-trips element by element, attributes and text included. `gYear` loses a `Z` offset on writing
(`TextContent.ofGYear` writes no offset by default), so the dataset uses a value without offset.

Found while testing: `CityGMLADELoader.unloadADE` removes the modules returned by a new `getADEModules()` call with
`remove(namespace, module)`. The sample and the generated ADE class create new module instances on each call, so
unloading never removed them, and loading another ADE for the same namespace failed afterwards. Fixed
2026-12-22: the loader keeps the modules it registered for each ADE instance and unloads those
(`CityGMLADELoaderTest`). The round trips still need separate class loaders, because of the classindex lookup.

## Milestone 2 design

Agreed 2026-12-22. Goal: generate the CityGML 2.0 TestADE
(`C:\devel\java\extension-test-ade\resources\schema\CityGML-TestADE.xsd`) and round-trip
`TestLod2OtherConstructions.gml` and `TestLod4IndustrialBuildings.gml`. There is no reference output: the
existing module is written for citygml4j 2.13. The checks are therefore the round trip, schema validation, the
contract test and the parent check.

### What the 2.0 TestADE needs

- 4 hook elements on `bldg:_GenericApplicationPropertyOfAbstractBuilding`: `ownerName`, `floorArea`,
  `energyPerformanceCertification` (tagged values `maxOccurs` 1, the last also `minOccurs` 1) and `buildingUnit`
  (no tagged value, so 0..*).
- Supertypes `bldg:_AbstractBuilding`, `bldg:BuildingPart`, `bldg:RoofSurface`, `core:_CityObject`,
  `gml:_Feature`, `gml:_Object` and the two gaps `core:_Site` (`OtherConstruction`) and, as a property target,
  `bldg:_BoundarySurface` (`OtherConstruction/boundedBy`).
- Not affected: the schema declares the ShapeChange namespace for its `taggedValue` annotations, but does not
  import a schema for it, so it parses offline.
- The two datasets have 279,680 lines together but use only part of the schema: no `floorArea`,
  `BuildingUnitPart`, `LightingFacilities`, `consistsOf`, `class`, `function`, `address` or LoD geometry of
  building units. A second dataset that uses every element is needed, as for 3.0.

### Supertype resolution for 2.0: through the 2.0 adapters

For an abstract 2.0 element, the model class is the type bound of its 2.0 adapter: `<Name>Adapter` (leading `_`
removed, `Abstract` added if missing) in the packages of the builders registered for the element's namespace,
then in the shared non-deprecated adapter packages (`adapter.core.AbstractCityObjectAdapter`). This rule comes
first for 2.0 namespaces; the package rule stays for 3.0. Checked by a probe over all abstract elements of the
CityGML 2.0 schemas: all 10 gaps resolve, among them `core:_Site` → `AbstractConstruction`,
`bldg:_BoundarySurface` → `AbstractThematicSurface`, `bldg:_Opening` → `AbstractFillingSurface` and
`tran:_TransportationObject` → `AbstractTransportationSpace`. `wtr:_WaterBoundarySurface` now resolves to
`AbstractThematicSurface`, which is what citygml4j reads it into, instead of `AbstractWaterBoundarySurface`. Only
`gen:_genericAttribute` and `wtr:_WaterObject` stay unresolved, and no profiled ADE extends them. Concrete
elements resolve through the registry, as before (`bldg:RoofSurface` 2.0 → `con.RoofSurface`).

Adapters for 2.0 follow the same lookup instead of the `.model.` → `.adapter.` convention, which only finds the
3.0 adapters: the adapter registered for a concrete element (`deprecated.building.RoofSurfaceAdapter`), the
lookup above for an abstract one (`deprecated.building.AbstractBuildingAdapter`,
`deprecated.core.AbstractSiteAdapter`).

### Property classes: nearest superclass

`bldg:BoundarySurfacePropertyType` targets `AbstractThematicSurface`, for which citygml4j has no
`AbstractThematicSurfaceProperty`. The binder walks up the target's superclasses to the first one with a property
class: `AbstractSpaceBoundaryProperty`, which is also what citygml4j's own 2.0 adapter produces for
`bldg:boundedBy`. The rule is general; it changes nothing for the 3.0 schemas tested so far.

### Hooks: one class per parent and namespace

- **Grouping:** all hook elements of one ADE namespace with the same head become one `HookType`, with one property
  per element in schema order. The property is named after the element; its value comes from the element's type,
  as for any property.
- **Multiplicity:** from the ShapeChange tagged values `minOccurs`/`maxOccurs` if present, else 0..*, which is
  what the substitution group allows.
- **Core class:** the head `_GenericApplicationPropertyOf<X>` names an element `X` or `_X` of the head's namespace
  (case ignored: `TinRelief` → `TINRelief`). It resolves as a supertype would; the hook class extends the first
  `ADEOf<C>` found in the package of that class or of a superclass. Checked against the `substitutionGroups` of
  all citygml4j 2.0 adapters: this gives citygml4j's own choice for all 2.0 hooks, including the 22 whose names
  differ (`Site` → `ADEOfAbstractConstruction`, `Window` → `ADEOfWindowSurface`, `IntBuildingInstallation` →
  `ADEOfBuildingInstallation`), except `wtr:WaterObject`, which citygml4j reads into `ADEOfWaterBody`: a table
  entry. `app:TextureParameterization`, `TexCoordList` and `TexCoordGen` have no `ADEOf` class in citygml4j
  (removed in 3.0): error.
- **Name:** `<X>Properties` with a leading `Abstract` removed, as the 3.0 TestADE and the citygml4j 3 i-UR module
  name their containers (`ADEOfAbstractBuilding` → `BuildingProperties`). If an ADE has hooks on both
  `_AbstractBuilding` and `Building`, the abstract one keeps the prefix (`AbstractBuildingProperties`).
- **Reading:** the adapter is annotated with `@XMLElements` listing all hook elements, which citygml4j treats as a
  singleton: all hook elements of the ADE on one feature fill the same object (`ADEBuilderHelper`). A hook element
  is the element the builder is called for, so the adapter reads it in `initializeObject`, switching on the
  element name, with the same code as a child property in `buildChildObject`.
- **Writing:** `createElement` returns `null`, so `XMLWriter` writes only the child elements, which are the hook
  elements. `writeChildElements` writes the fields in schema order.

### Other generator changes

- Module and ADE class with `CityGMLVersion.v2_0`.
- `OtherConstruction/boundedBy` stays an ADE field (`List<AbstractSpaceBoundaryProperty> boundedBy`). It is not
  merged into the core `boundaries`, although citygml4j does that for `bldg:boundedBy`: mapping an ADE property onto
  a core property would be a mapping-file feature, not a rule.
- Front end: hook elements are no longer errors, and the general "2.0 not supported" error goes.

### Tests

- The 2.0 TestADE schema is copied into the generator's test resources, as `values.xsd` is.
- Round trip of the two datasets, read from `extension-test-ade` and skipped if not available, as `CorpusTest`
  does: every `test:` element is written again, attributes and text included; input and output are schema-valid;
  parent check.
- A 2.0 dataset using every element, in the test resources, with the same checks.
- Contract test on the generated 2.0 classes.

### Implementation

Implemented 2026-12-22. Found while implementing, beyond the rules above:

- **`gml:_Feature` (GML 3.1.1) resolves to citygml4j's `core.AbstractFeature`**, not to the gml-objects class.
  CityGML 2.0 has no `core:AbstractFeature`, and citygml4j reads its own 2.0 `gml:_Feature` subtypes (`Address`,
  `CityModel`) into subclasses of `core.AbstractFeature`. With the gml-objects class, `Facilities` got a stub for
  `updateEnvelope`. The 3.2 `gml:AbstractFeature` is unchanged.
- **Deprecated packages first:** a 2.0 namespace has builders in `adapter.deprecated.<module>` and in packages
  shared with 3.0. `adapter.building.AbstractBuildingAdapter` reads 3.0 only, so the lookup of an abstract adapter
  tries the deprecated packages first. The first version extended the 3.0 adapter.
- **Property adapters by property type:** a core property written through the shared adapter can pick the wrong
  2.0 module. `AbstractSpaceBoundaryPropertyAdapter` would write a `WallSurface` with any of the building,
  bridge or tunnel serializers. citygml4j's `deprecated.building.AbstractBoundarySurfacePropertyAdapter` removes
  the other namespaces first. The generator now looks for an adapter named after the property type
  (`bldg:BoundarySurfacePropertyType` → `AbstractBoundarySurfacePropertyAdapter`) in the namespace's packages and
  uses it if it extends the adapter found by convention.
- **`_X` element names give class names `AbstractX`**, as for supertypes (`_AbstractBuildingUnit` →
  `AbstractBuildingUnit`); before, the class was `_AbstractBuildingUnit` and its adapter
  `Abstract_AbstractBuildingUnitAdapter`.
- **Getter clash:** `OtherConstruction/boundedBy` gives `getBoundedBy()`, which clashes with the GML envelope
  property of `AbstractFeature`. The citygml4j 2.x module renamed the field by hand to `boundedBySurface`. There is
  no safe automatic name, so the clash stays an error, and the mapping file got a `name` entry for the Java field
  name; the error message points to it. The 2.0 TestADE is generated with
  `{"TestADE:OtherConstructionType/boundedBy": {"name": "boundedBySurface"}}`.
- **Base element in the type encoding:** `TypeEncoding.XML` records the global element of a non-ADE base type.
  The 2.0 adapter is found from that element, because one model class can have several 2.0 adapters
  (`AbstractThematicSurface` has one each in building, bridge, tunnel and waterbody). An adapter found this way is
  used only if it is for the same model class; otherwise the naming convention applies, so 3.0 output is
  unchanged.

Results (51 generator tests, none skipped, all passing; all 3.0 tests unchanged):

- `CorpusTest`: TestADE 2.0 and the Noise ADE now map without errors; Energy ADE 3.0 has only the three
  `gml:UnitOfMeasureType` errors left; i-UR still has its `anyType` error. All 2.0 hook elements of these ADEs
  resolve.
- `TestLod2OtherConstructions.gml` (88,679 lines) and `TestLod4IndustrialBuildings.gml` (191,001 lines): every
  `test:` element is written again with its attributes and text, 14,867 and 34,147 elements; input and output are
  valid; the parent check covers 4,859 and 15,932 children, all with the right parent.
- `test_ade_all_v2.gml` uses every element of the schema (checked by the test): 61 ADE elements unchanged after the
  round trip, a core `bldg:WallSurface` inside `OtherConstruction/boundedBy` written as a building surface, input
  and output valid, 37 children checked by the parent check.
- Contract test on the generated 2.0 classes: 185 checks, all passing.

## Milestone 3 design

Agreed 2026-12-22. Goal: generate the Noise ADE, Energy ADE 3.0, i-UR 1.4 and 3CIM, all CityGML 2.0 ADEs, compile
them and round-trip data. There are no reference modules for citygml4j 4 (see "Gap in the test material").

### What the corpus showed

A probe ran the generator over the four schemas. Five problems stopped code generation. With these patched in
copies of the schemas, all four modules compiled (Noise 27 files, Energy 215, i-UR 196, 3CIM 55). The 5 Noise and
20 Energy datasets were then round-tripped: all output was valid and the parent check found no violation, but
ADE content was lost (see "Reading: return form for 2.0 hooks").

### Mapping file: namespaces and hook properties

- **Namespace prefix:** `"namespaces": {"<uri>": {"prefix": "noise"}}` sets the prefix of an ADE namespace; it
  overrides the prefix declared by the schema. The Noise ADE binds its namespace only as the default namespace. If
  a single ADE namespace has no prefix and the mapping file sets none, the ADE name in lower case is used, with a
  warning. With several namespaces, a missing prefix stays an error.
- **Hook properties:** a property of a 2.0 hook type is addressed as `<prefix>:<element>`, since hook elements are
  global and have no type to name. Such entries accept `name` and `lod` as before.
- **`maxOccurs`** sets the upper bound of a hook property (only of hook properties; for other properties the XSD
  decides). Hooks without tagged values are 0..* by default, which makes Noise's `buildingImmissionPoints`, a
  `gml:integerList`, a repeated list. The Noise ADE is generated with
  `{"noise:buildingImmissionPoints": {"maxOccurs": 1}}`.

### New value kinds

- **`gml:UnitOfMeasureType`** (Energy ADE, 3 properties): an empty element whose `uom` attribute holds the unit.
  The model has a `String`; the XML encoding is recorded by the property's type, and the adapter reads
  `attributes.getValue("uom")` and writes the attribute on an empty element.
- **`anyType`** (i-UR `urg:StatisticalGridType/value`): the field holds the whole property element as gml-objects'
  `GenericElement`, as citygml4j's `EngineeringCRSPropertyAdapter` does. The adapter reads
  `GenericElement.of(reader.getDOMElement())` and writes `writer.writeDOMElement(...)`. Content of any kind,
  text or mixed included, is kept. The walker does not walk it.

### Hook class names: module name on a clash

3CIM has hooks on `brid:_BoundarySurface` and `tun:_BoundarySurface`, both named `BoundarySurfaceProperties`. If
hook names still clash after the `Abstract` rule of milestone 2, each clashing hook gets the CityGML module of its
head in front, taken from the head's namespace (`.../citygml/bridge/2.0` → `Bridge`): `BridgeBoundarySurfaceProperties`,
`TunnelBoundarySurfaceProperties`.

### Reading: return form for 2.0 hooks

In a 2.0 ADE, hook elements of the ADE's own namespace can occur on the ADE's own features, for example Energy's
`referencePoint`, `relatedTo` and `resource` (hooks on `_CityObject`) on `BuildingUnit` and `UsageZone`. The top
ADE adapter of a chain read with `switch … break` and called the superclass only for other namespaces, so these
elements never reached `AbstractCityObjectAdapter`, which dispatches hooks. In `Alderaan_Energy_ADE_All.gml` 551 of
9,239 ADE elements were lost, 76 `CityObjectRelation` among them. Rule: if a 2.0 ADE namespace declares hooks,
every adapter with a superclass adapter reads with `return` in the cases and calls the superclass after the `if`.
3.0 output is unchanged, because 3.0 hooks sit inside core `adeOf<X>` elements.

### Other generator fixes

- A namespace without types (the i-UR entry schema) needs no prefix and gets no package.
- i-UR's `urt:RouteType/description` clashes with `getDescription()`; it is generated with the existing `name`
  entry (`routeDescription`).

### Fixes from i-UR 2.0 to 3.2

Found on 2026-12-23 by generating the published schemas of i-UR 2.0, 3.0, 3.1 and 3.2. The constructs schema covers
each case.

- `gml:StringOrRefType`, `gml:DirectPositionType` and `gml:GeometricComplexPropertyType` map to the gml-objects
  classes `StringOrRef`, `DirectPosition` and `GeometricComplexProperty`.
- Negative LoDs: `lod-1MultiSurface` becomes `lodMinus1MultiSurface`, so that it differs from `lod1MultiSurface`.
- An enumeration value listed twice gives one constant.
- The generic adapter of a concrete class is named `Generic<Name>Adapter` where `Abstract<Name>Adapter` is not free:
  if the class name itself starts with `Abstract`, or if the ADE also has a class `Abstract<Name>`.
- A type whose element is abstract gives an abstract class, even if the type itself is not abstract.
- i-UR 3.2 is part of the test corpus: the official samples, a building with every `uro` building attribute and the
  synthetic dataset. 13 elements are left out of the latter because no other element can hold them. The older
  versions are not in the corpus. In 3.0, `uro:ControlPoint` requires a `ControlPoint` inside itself, so that no
  valid instance exists.
- i-UR 4.0 is a CityGML 3.0 ADE whose hook types have subtypes, see "Hook types with subtypes: i-UR 4.0".
- Name clashes with inherited getters (`id`, `location`, `validFrom`, `boundedBy`) stay errors, to be solved with
  `name` in the configuration file.

### Not generator issues

- **Times without offset** (`14:00:00`) are read by xml-objects with year 0 and the system zone, which gives the
  local mean time offset (`+00:53` for Europe/Berlin), and written with it. This is a bug in xml-objects'
  `TextHelper.toOffsetDateTime`, to be fixed there.
- Measures are written as doubles (`1` → `1.0`), booleans as `true`/`false`. The round-trip comparison compares
  numbers and booleans by value.

### Tests

- `CorpusTest` with the mapping files: no errors left.
- Corpus round trips (skipped where the files are missing): 5 Noise and 20 Energy datasets. ADE content after the
  round trip equals the input, numbers and booleans by value; input and output are valid; the parent check passes.
  Round trip, validation and parent check run in one class loader per dataset.
- Contract test on all four generated modules.
- **Synthetic datasets**, since there is no i-UR or 3CIM data: a test helper fills an instance of every concrete
  generated class with sample values, by reflection over the binding, and puts it into a city model: features as
  city objects, hooks on a core object of their target class, other types inside the properties that hold them.
  Core and library values (codes, measures, geometry, references) come from a small table of samples. The model is
  written as 2.0 XML and validated, read back, written again and compared; the parent check runs on the result.
  This covers every element of all four ADEs.
- The mapping files of the corpus are part of the test resources.

### Implementation

Implemented 2026-12-22. Found while implementing, beyond the rules above:

- **Report subjects of hook properties** are their mapping keys (`constructs:immissionPoints`), so that a reported
  problem can be copied into the mapping file; before, they were `BuildingProperties/immissionPoints`.
- **Order of 2.0 hook elements:** hook elements may come in any order, and a generated hook class writes them in
  schema order. The Energy datasets differ only in this order, so the dataset comparison uses multisets of
  elements.
- **A test schema with the corpus constructs:** `schemas/constructs_v2.xsd` (with mapping file and dataset) has
  no prefix, a `_CityObject` hook on an ADE feature, `gml:UnitOfMeasureType`, `anyType` with mixed content, hooks
  on the bridge and tunnel boundary surfaces and a list-valued hook. It runs with the corpus tests and needs no
  local corpus. Without the return form, its dataset and 12 of the Energy datasets fail.
- **Synthetic data** (`SyntheticData`, plan from `SyntheticPlan`): hosts and core objects are read from CityGML
  2.0 snippets, so citygml4j builds the right object for each module (`brid:WallSurface` in a `brid:Bridge`,
  `tun:InteriorWallSurface` in a `tun:HollowSpace`). Geometry and `gml:TimePeriod` are built in Java. A list
  property gets one item per full fill its target classes still need, which covers the 7 branches of i-UR's
  `KeyValuePair`. A property of the object's own type (i-UR `parentRoute`, `parentStation`) is written as an
  `xlink:href` reference, since an inline object would recurse.

Results (91 generator tests, none skipped, all passing; all milestone 1 and 2 tests unchanged):

- `CorpusTest`: all six schemas map without errors.
- `CorpusRoundTripTest` (about 90 s): the generated modules of Noise, Energy, i-UR, 3CIM and the constructs schema
  keep the contract; the 5 Noise datasets, the 20 Energy datasets and the constructs dataset round-trip with the
  same ADE content, valid input and output and no parent violation; the synthetic datasets of all five use every
  element their schemas declare, are valid, are written again unchanged and pass the parent check.

## Mapping file: boundaries and choice group names

Added after milestone 3, because `isValidBoundary` is a core requirement of CityGML 3.0 spaces and should not need
a hand edit in every generated module.

### Problem

The stub `isValidBoundary` returned `false`. `AbstractSpaceAdapter` reads boundaries with `addBoundary`, which drops
a boundary the method rejects, so an ADE space on an open core class lost every boundary when read. TestADE's
`BuildingUnderground` (base `core:AbstractOccupiedSpaceType`) is such a space; the tests did not notice because its
dataset had no boundary. The core classes that leave the method open are `AbstractSpace`, `AbstractLogicalSpace`,
`AbstractPhysicalSpace`, `AbstractOccupiedSpace`, `AbstractUnoccupiedSpace`, `AbstractBuildingSubdivision` and
`AbstractFillingElement`.

### Rules

- **Generated `isValidBoundary`** in the form of the core model, one `isAssignableFrom` per class, always ending
  with `ADEObject`, which every concrete core space accepts too.
- **Default:** the first ADE class on a core class that leaves the method open accepts `ClosureSurface` and
  `GenericThematicSurface`, as the core spaces without surfaces of their own do (`CityFurniture`,
  `GenericOccupiedSpace`, `BuildingUnit`). The class gets a note in the report. `isValidBoundary` is no longer a
  stub.
- **Mapping file:** a new `types` section keyed by `<prefix>:<TypeName>`, like the report subjects:
  ```json
  "types": {
    "test:AbstractBuildingUndergroundType": {
      "boundaries": ["con:AbstractConstructionSurfaceType", "core:ClosureSurfaceType"]
    }
  }
  ```
  The list replaces the default; `ADEObject` stays. It is allowed on any ADE space type and then generates the
  method on that class, also below an ADE superclass or on a concrete core space such as `bldg:BuildingType`.
  Entries are XSD type names: an ADE type of the schema, or a CityGML type with the standard prefix of the
  model's CityGML version (`core`, `con`, `bldg`, `gen`, ...), resolved through the element without `Type`.
  Errors: not of the form `<prefix>:<TypeName>`, not a type of the schema or of CityGML, not a space boundary, an
  entry on a type that is not a space (including hooks and enumerations), an entry that matches no type.
- **Choice group name:** `group` on the property entry of any alternative of a choice names `isSet<Group>()` and
  `unset<Group>()`; the first letter is capitalized. Errors: `group` on a property in no choice, two different
  names for one choice, a name that is not valid in a method name, and a name whose methods clash with a getter,
  setter or `isSet` method of the class, a method of the core class or another group.

### Implementation

Implemented 2026-12-22 in `Binder` (`boundaries`, `groupNames`), `BoundClass` (`boundaries`, `groupNames`),
`ModelGenerator` and `Mapping` (`TypeMapping`, `PropertyMapping.group`). Core type names are resolved with the
`XMLObjectsSupertypeResolver`, created only when a mapping file lists boundaries.

- **Sample:** `implementing_ades.model.AbstractBuildingUnderground` had the same `return false`. It now accepts
  `AbstractConstructionSurface`, `ClosureSurface`, `GenericThematicSurface` and `ADEObject`, as the core
  `AbstractConstruction` does. The generator reproduces it with `schemas/testADE-config.json`, which the sample
  comparison, `BinderTest` and the TestADE round trips use.
- **Dataset:** `test_ade_all_v3.gml` gives `BuildingUnderground` a `con:WallSurface` boundary. Without the
  `boundaries` entry, the round trip drops it and `generatedTestADEWritesWhatTheSampleWritesForEveryElement` fails.
- **ADE boundaries in the list** are accepted and generated, although `ADEObject` already accepts them; they
  document the intended boundaries.

Results: 96 generator tests, none skipped, all passing (5 new: boundaries and their errors, group names and their
errors in `BinderTest`, and the generated group methods in `ModelGeneratorTest`).

## Java API

Added after milestone 3. The generator is published like the other modules (`maven-publish`, with sources and
Javadoc jars, `Automatic-Module-Name: org.citygml4j.ade.generator`), but stays out of the citygml4j distribution
and its aggregated Javadoc. Its public API, and the only classes with Javadoc, are `ADEGenerator` (with `Result`
and `Output`), `GeneratorConfig` and `Report`; everything else is internal.

- `ADEGenerator.generate()` returns the module in memory, as XJC's `S2JJAXBModel.generateCode()` returns a
  `JCodeModel`: the report, the Java sources by relative path (`org/example/model/Facility.java`) and the schema
  files by the resource path the module loads them from. The sources are strings, so the API does not depend on
  JavaPoet.
- `GeneratorConfig` takes the schema, output directory, base package, name, class name, version and configuration
  file; everything but the schema may be `null` (see "Configuration file").
- `ADEGenerator.run()` is `generate()` plus writing the files below `java` and `resources` in the output directory.
  The output directory of `GeneratorConfig` may be `null` for `generate()`; `run()` then throws
  `IllegalStateException`.
- Class names use capitalized acronyms (`ADEGenerator`, `XMLGenerator`, `XSDFrontEnd`, `ADEModel`), as in
  citygml4j.

## Configuration file

Added after the Java API. The mapping file became the configuration file (`--config-file`, `GeneratorConfig.configFile`)
with two objects:

```json
{
  "ade": { "name": "Energy ADE", "className": "EnergyADE", "version": "1.0", "package": "org.example.energy" },
  "mapping": { "namespaces": { … }, "types": { … }, "properties": { … } }
}
```

- **`ade`** describes the generated module. `name` is the descriptive name returned by `getName()` and may contain
  spaces; `className` names the main ADE class and starts `<ClassName>Module` and `<ClassName>Walker`; `version` is
  returned by `getVersion()`; `package` is the base package.
- **`mapping`** holds the overrides for schema components, unchanged, keyed like the report subjects.
- **Precedence:** a value of `GeneratorConfig` (from the command line: `--name`, `--class-name`, `--ade-version`,
  `--package`) overrides the file, the file overrides the defaults. The class name defaults to the name turned into
  a class name (`Energy ADE` gives `EnergyADE`), the version to the `version` attribute of the schema. The default
  namespace prefix (one namespace without prefix) is the class name in lower case.
- **`--ade-version`**, not `--version`, because picocli's standard options already use `--version` for the
  generator's own version.
- **Checks:** a missing name or package, an invalid package and an invalid class name are errors with the subjects
  `ade.name`, `ade.package` and `ade.className`. A missing version is a warning (`ade.version`); the Noise ADE schema
  has no `version` attribute, so its generated `getVersion()` returned `null` without notice before.
- **Why one file:** the code is generated once and regenerated after a schema change; the second run needs exactly
  the same inputs, which the file in the repository records. Schema and output directory stay command-line only, so
  that no path in the file needs a base.
- The old mapping file format is dropped without transition (nothing was released). The test mapping files are now
  `config.json` or `*-config.json` with a `mapping` object.

### Package per namespace

`package` next to `prefix` in `mapping.namespaces.<uri>` sets the package of a namespace as a full package name.
Before, it could only be changed through the prefix, which also goes into the written XML.

```json
"namespaces": {
  "http://example.org/ade/noise": { "prefix": "noise", "package": "org.example.noise.objects" }
}
```

- **What moves:** the `model`, `adapter` and `module` packages of the namespace go below its package. The main ADE
  class, the walker and the schema files stay in the base package.
- **Default:** unchanged, `<base package>.<prefix>`, or the base package if the ADE has a single namespace.
- **The prefix is still needed** for the written XML, the module class name and the keys of the configuration file.
- **Keyed by namespace** rather than schema file, because the generator makes one package and one `ADEModule` per
  namespace, and a namespace split over files with `xs:include` stays one namespace.
- **Errors:** an invalid package name, and two namespaces with the same package. The second check ignores case,
  because such packages are the same folder on some file systems, and it includes the default packages: the prefixes
  `a-b` and `aB` give the same package, where classes with the same name overwrote each other without notice before.
  One namespace may use the base package itself.
- **Warning:** `package` on a namespace without content, which is not used.
- **Implementation:** `Mapping.NamespaceMapping.packageName` and `Binder.assignPackages`; the code generators
  already took the package from `BoundNamespace`.
- **Tests:** `BinderTest` for the default, the override and the reports; the i-UR round trip generates `uro` into a
  package outside the base package.

## Command line and logging

Follows citydb-tool, so that both tools look and behave alike.

```
citygml4j-ade-generator generate --schema noise.xsd --output out --config-file noise-config.json
```

- **`cli` package:** `Launcher` has the main method, the options for all commands (`--log-level`, `--log-file`,
  `--quiet`), the execution time, the final status and the exit code. `GenerateCommand` is the `generate`
  subcommand; a subcommand leaves room for others, such as compiling `.ext.json` schemas. Plugins, the PID file and
  log rotation of citydb-tool were left out.
- **Logging:** the generator logs with SLF4J, and only `cli` configures Log4j, with the pattern of citydb-tool on
  stderr. `info` shows the output folders, what is read from where, the types found per namespace, the steps and a summary; `debug` adds
  the Java class and the adapter of each type and every written file. `Report` stays the result for API users; its
  new entries are logged after each step, notes as `info`.
- **`--preview`** runs `generate()` and shows the summary without writing files.
- **`--config-file`** replaced `--config`, the name in citydb-tool.
- **Existing output:** warnings with the subject `output` tell how many existing files differ from the generated
  ones and are overwritten, and how many other Java files the generated packages contain, for example after a type
  was renamed. Differences in line endings do not count, and nothing is deleted. Packages that a run no longer
  generates are not checked.
- **`ADEGenerator.Statistics`** in `Result` and `Output` has the figures of the summary.
- **citygml4j version:** logged at the start, because the generated code is tied to it.
- **Dependencies:** the published library must not force Log4j on its users. picocli and Log4j are in the Gradle
  configuration `cli`, which `compileOnly` and `runtimeClasspath` extend: they are used for compiling, running and
  the distribution, but are not in the published metadata. The library itself only adds `slf4j-api`.

## JAR file

`--jar <file>` (`GeneratorConfig.jarFile`) also compiles the module and packs it into a JAR, in addition to the
sources, which stay the main output. It is meant for ADEs that need no hand edits, and for trying an ADE on data
without setting up a project.

- **Compiling:** `JarBuilder` uses the compiler of the running JDK, against the citygml4j libraries the generator
  itself uses, for the Java version citygml4j is compiled for. A Java runtime without compiler is reported as an error
  before the schema is read. If the generated classes do not compile, nothing is written, as for any other error.
- **Registration:** the JAR has the index files in `META-INF/services` that `ADERegistry.loadADEs()` finds the ADE by
  and xml-objects its adapters. They are not generated but written by the annotation processor of classindex, since
  the interfaces `ADE`, `ObjectBuilder` and `ObjectSerializer` are annotated for it. A project that compiles the
  generated sources itself gets them the same way, but from JDK 23 on only with annotation processing enabled
  (`-proc:full`, or classindex as annotation processor in the build).
- **Contents:** classes, index files, schema files and a manifest with the name and version of the ADE and the
  citygml4j version, but no dependencies. The same input gives the same JAR.
- **`--preview`** does not compile.
- **Schema files:** the module, with or without JAR, gets the files of the ADE namespaces and every local file they
  include, redefine or import, directly or not (`SchemaFiles`), in their relative layout. Before, it got one file per
  namespace, so included files and helper schemas were missing. Imports of namespaces that citygml4j has its own
  schemas for (CityGML, GML, xAL) are not followed, because the schema handler never opens those locations: i-UR
  imports local copies of GML and CityGML, which stay out of the module. Remote files are not downloaded but
  reported with a warning, such as the ShapeChange schema imported by 3CIM: it is requested from
  the network whenever the schema of the ADE is parsed. 3CIM also works offline, since it uses nothing from it.
- **Stubs are warnings now:** a method left open by the superclass gets a stub to be edited by hand (see "Binding").
  This was a note, but in a JAR the stub cannot be edited.

## Running the tests

- **Offline:** the tests need no internet connection. `NetworkGuard`, a JUnit extension registered for all tests,
  refuses every request to another host and fails the test that made it. References to `schemas.opengis.net` in the
  test schemas are fine, because citygml4j resolves them to its own copies. 3CIM imports a schema from
  `shapechange.net`, so the copy in the test corpus lacks that import.
- **Speed:** setting up citygml4j (finding the adapters, parsing the CityGML and GML schemas) takes 1 to 2 seconds.
  Round trips need a class loader of their own per ADE, but not per dataset: `IsolatedRunner` keeps the class loader
  and the context for all tests of a generated module. The test classes run in up to three processes.
- **Parallel ADEs:** `CorpusRoundTripTest` works on up to four ADEs at the same time, with one lock per ADE. Only
  tests marked with `@Execution(CONCURRENT)` run in parallel threads. In one comparison, `CorpusRoundTripTest` alone
  took 1:21 instead of 2:37 minutes; the time of the full suite depends much on the load of the machine.
- **Few files:** the tests load each generated module from one JAR, and `JarBuilder` keeps the compiler output in
  memory. Opening thousands of small source and class files took most of the time on Windows: the two i-UR 3.2 tests of
  `CorpusRoundTripTest` need 43 to 49 instead of 175 seconds on the same loaded machine.
- **Corpus:** the schemas and datasets of the Noise, Energy, i-UR, Utility Network, 3CIM and 2.0 TestADE are copied to
  `src/test/resources/org/citygml4j/ade/generator/corpus`, so no test is skipped on other machines. The README there
  has the origins and licences.

## Hook types with subtypes: i-UR 4.0

Agreed and implemented 2026-12-23. Goal: generate i-UR 4.0, a CityGML 3.0 ADE, compile it and round-trip its data.

### The problem

The generator reported 85 errors for i-UR 4.0.

- **70 errors: hook types with subtypes.** In CityGML 3.0, a hook is a type that extends `ADEOf<X>Type`. i-UR 4.0
  builds hierarchies on top of that: `uro:IfcWallType` extends `uro:IfcBuildingElementType`, and so on up to
  `uro:IfcAttributeType`, which extends `core:ADEOfAbstractCityObjectType`. The generator took only direct
  extensions as hooks, and the others as object types whose supertype is not an object type.
- **15 errors: getters that clash with inherited ones** (`id`, `location`, `description`, `validFrom`, `validTo`).
  They are solved with 15 `name` entries in the configuration file, as for i-UR 3.2. No generator change.

| | Hook types | Direct | Indirect |
|---|---|---|---|
| `urc` | 15 | 4 | 11 |
| `uro` | 96 | 37 | 59 |
| Total | 111 | 41 | 70 |

The longest chain has 9 ADE types. 13 hook types are abstract. No hook type extends one of another namespace, but
the rules allow it.

### Rules

1. **What is a hook:** a type with a global element whose chain of ADE supertypes ends in a CityGML `ADEOf<X>Type`,
   however long the chain is.
2. **Hooks record their supertype and whether they are abstract**, and the model classes follow the schema:
   `IfcWall extends IfcBuildingElement`, …, `IfcAttribute extends ADEOfAbstractCityObject`. Abstract types or elements
   give abstract classes, as for object types. So `feature.getADEProperties(IfcElement.class)` returns all IFC elements
   of a feature without further code.
3. **Adapters as for object types:** a hook that is abstract or has subtypes gets a generic adapter
   (`AbstractIfcBuildingElementAdapter<T>`), and a concrete one also gets its own adapter. An abstract hook has no
   adapter of its own, because its element cannot occur in a document.
4. **Hook objects in properties stay as they are:** three properties hold a hook through a property type, for example
   `uro:IfcMapConversionType/targetCRS`. This already works: `targetCRS` becomes an
   `IfcCoordinateReferenceSystemProperty`, and the same class can also be added to a feature as a hook. An element
   whose type is a hook type itself, without a property type, stays an error; i-UR 4.0 has none.
5. **Checks cover the whole chain:** a field name used twice in a hook and its superclasses is an error.
6. **CityGML 2.0 output does not change.** 2.0 hooks are groups of elements and have no subtypes.

citygml4j needs no change for this: it finds the adapter of a hook by the element name when reading, and by the class
when writing.

### Changes in the generator

| File | Change |
|---|---|
| `model/HookType` | `target` is replaced by `isAbstract` and `supertype` (`SuperRef`), as in `ObjectType` |
| `xsd/XSDFrontEnd` | `kind` follows the ADE supertypes; hooks get their supertype and whether they are abstract |
| `binding/Binder` | `bindHook` handles an ADE superclass; `coreClass` and `inheritedFieldNames` also follow hooks |
| `codegen/xml/XMLNames` | `isGeneric` no longer excludes hooks |

The adapter, walker and model generators need no change. The alternative, making hooks a flag of `ObjectType`, would
also touch the code that treats the two differently (classifiers, boundaries, 2.0 hooks) and was not chosen.

### Bug found in citygml4j

`BuildingConstructiveElementAdapter` and `BuildingInstallationAdapter` wrote CityGML 3.0 hooks as `bldg:adeOfBuilding`
and `bldg:adeOfBuildingFurniture`. The output was invalid, and the hooks were lost when the file was read again. Fixed
on `master` (7c36693ad, `ADEPropertyTest`) and merged. All other adapters write the name they read.

### Left as it is

- **`updateEnvelope` stubs:** `urf:AbstractDistrictPlanType` and `urf:TargetType` extend `gml:AbstractFeatureType`
  instead of a CityGML type, so `updateEnvelope` is not implemented. The empty stub and its warning stay. A CityGML
  3.0 city model cannot hold these features, and no property in the schema holds them.

### Tests

- **Hooks schema:** `schemas/hooks/hooks.xsd` and `base.xsd`, with a dataset, have abstract and concrete hooks with
  subtypes, hooks that extend one of another namespace, a hook that is abstract only by its element, properties that
  hold hooks, and a hook on `BuildingInstallation`. They run through the same tests as the corpus (model contract,
  dataset, synthetic dataset), and `XSDFrontEndTest` checks the supertypes.
- **CityGML version:** each ADE of `CorpusRoundTripTest` has one.
- **Synthetic dataset for CityGML 3.0:** the host of a hook is an instance of its `getTargetType()`; for abstract
  classes it is a building, bridge or tunnel.

### Result for i-UR 4.0

i-UR 4.0 is part of the test corpus (user decision, no licence is stated for it):

- It is generated without errors, with 2 warnings (the stubs), and compiles: 435 model classes and 446 adapters.
- The 5 official samples and the synthetic dataset round-trip with the same ADE content. Input and output are valid,
  and the parent check finds no violation.
- The synthetic dataset covers all 98 concrete hook types. 22 elements are left out: they belong to types that no
  property holds; of `uro:IfcCoordinateReferenceSystemSelect` only the type is used, never the element.

## Library types without support: Utility Network ADE

Agreed and implemented 2026-12-23. The Utility Network ADE (https://github.com/tum-gis/citygml3-utility-network-ade,
version 0.9.9) is a CityGML 3.0 ADE with one namespace in two schema files: 81 object types, 1 hook and
9 enumerations. The generator reported 13 errors with three causes:

| Cause | Errors | Solution |
|---|---|---|
| `gml:QuantityExtentType` was not supported | 11 | `ValueTypes` maps it to `QuantityExtent` of gml-objects |
| `gml:SignType` is an enumeration of GML (`AbstractLinkType/direction`) | 1 | `ValueTypes` maps it to the enum `Sign`, with the new encoding `ENUM`; the adapters use `fromValue` and `toValue`, as for enumerations of the ADE |
| gml-objects has no property class for `gml:PolygonPatch` (`SweepGeometryType/polygon`) | 1 | The ADE gets a `PolygonPatchProperty` |

### Property classes for library classes

- If neither the core or GML class nor one of its superclasses has a property class, the generator writes a
  `<Class>Property` with its adapter into the package of the ADE namespace that uses it. The walker visits it like a
  property class of an ADE type.
- If a namespace needs the same name for another class or another kind of property (for example inline and by
  reference), the generator reports an error. No ADE tested so far needs this.
- The alternative, adding `PolygonPatchProperty` to gml-objects, would only solve this one case.

### Tests

- The ADE has no sample data. It is part of the test corpus with its schemas, and is tested with the synthetic
  dataset, which has every element of both schema files that is not abstract.
- `BinderTest` checks the generated property class and the error, `ValueTypesTest` the enumeration.

### Result

The ADE needs no configuration file. It is generated without errors and compiles: 123 model classes and 126 adapters.
The 3 warnings say that `Node`, `Network` and `FeatureGraph` are used with several kinds of property. The synthetic
dataset round-trips with the same ADE content, input and output are valid, and the parent check finds no violation.

### Utility Network ADE for CityGML 2.0

The ADE also exists for CityGML 2.0 (https://github.com/TatjanaKutzner/CityGML-UtilityNetwork-ADE, version 0.9.9), with
82 object types, 2 hooks and 9 enumerations. The generator reported 2 errors with one cause: `externalReference` of
`AbstractMediumType` and `MaterialType` has the type `core:ExternalReferenceType` itself, not a property type with an
object element inside, so nothing led to a Java class. `ValueTypes` now maps the type to `ExternalReference`, for both
CityGML versions.

The ADE needs no configuration file, is generated without errors and warnings, and compiles: 123 model classes and
126 adapters. Its schemas are part of the test corpus, and the synthetic dataset round-trips and is valid.

**Sample data:** a water network of Nanaimo exists for version 0.9.2
(https://github.com/vp717/CityGML-UtilityNetwork-ADE-Nanaimo-Water-Network-Sample).

- The sample was upgraded to 0.9.9: elements renamed and reordered, each `ExteriorMaterial` turned into a
  `Construction` with one layer, `distribution` replaced by `supply`, empty `locationQuality` elements dropped,
  `lod1Geometry` changed to `lod0Curve`, and `#` added to the references.
- The whole upgraded file (4579 pipes, 15.6 MB) is valid and round-trips with the same ADE content in the same order.
  An excerpt with 24 pipes is part of the test corpus. It also has a `Construction` as a direct member of the city
  model, like the `ExteriorMaterial` objects of the original.
- Version 0.9.2 of the ADE can be generated too, with three names in the configuration file. The 7
  `ExteriorMaterial` objects of the original sample are members of the city model but not city objects. citygml4j
  used to lose such objects when reading `cityObjectMember`. This is fixed: they are now in
  `CityModel.getFeatureMembers()` and are written as `gml:featureMember`.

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
   name derived from the namespace URI. The configuration file can set another one (see
   "Package per namespace").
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
