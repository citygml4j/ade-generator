# ade-generator – User Guide

How to generate a citygml4j module from the XML Schema of a CityGML ADE, and how to use it.

## Table of Contents

1. [What the Generator Does](#1-what-the-generator-does)
2. [A First Example](#2-a-first-example)
3. [Using the Generated Module](#3-using-the-generated-module)
4. [Command Line](#4-command-line)
5. [Notes, Warnings, and Errors](#5-notes-warnings-and-errors)
6. [Configuration File](#6-configuration-file)
7. [How the Schema Is Mapped to Java](#7-how-the-schema-is-mapped-to-java)
8. [ADEs with Several Namespaces](#8-ades-with-several-namespaces)
9. [Schema Files](#9-schema-files)
10. [Editing and Regenerating the Code](#10-editing-and-regenerating-the-code)
11. [Java API](#11-java-api)
12. [Limitations](#12-limitations)

## 1. What the Generator Does

citygml4j reads and writes CityGML ADEs through ADE modules: model classes for the types of the ADE, XML adapters for
reading and writing them, and a class that registers both. Writing such a module by hand is a lot of repetitive work,
although most of it follows from the XML Schema of the ADE.

ade-generator does this work. Its input is the XML Schema of an ADE for CityGML 3.0 or 2.0, and its output is the Java
source code of the module. It can also compile the module into a JAR file.

It is tested with these ADEs:

| CityGML 3.0 | CityGML 2.0 |
|---|---|
| i-UR 4.0 | i-UR 1.4 and 3.2 |
| Utility Network ADE | Utility Network ADE |
| | Energy ADE 3.0 |
| | Noise ADE |
| | 3CIM |

## 2. A First Example

The following schema `energy.xsd` defines an ADE for CityGML 3.0. It adds properties to buildings and a new feature
type for wind turbines:

```xml
<?xml version="1.0" encoding="UTF-8"?>
<schema xmlns="http://www.w3.org/2001/XMLSchema"
        xmlns:energy="http://example.org/ade/energy/1.0"
        xmlns:core="http://www.opengis.net/citygml/3.0"
        xmlns:bldg="http://www.opengis.net/citygml/building/3.0"
        xmlns:gml="http://www.opengis.net/gml/3.2"
        targetNamespace="http://example.org/ade/energy/1.0"
        elementFormDefault="qualified" version="1.0">
  <import namespace="http://www.opengis.net/citygml/3.0"
          schemaLocation="http://schemas.opengis.net/citygml/3.0/core.xsd"/>
  <import namespace="http://www.opengis.net/citygml/building/3.0"
          schemaLocation="http://schemas.opengis.net/citygml/building/3.0/building.xsd"/>
  <import namespace="http://www.opengis.net/gml/3.2"
          schemaLocation="http://schemas.opengis.net/gml/3.2.1/gml.xsd"/>

  <!-- additional properties for buildings -->
  <element name="BuildingEnergy" type="energy:BuildingEnergyType" substitutionGroup="bldg:ADEOfAbstractBuilding"/>
  <complexType name="BuildingEnergyType">
    <complexContent>
      <extension base="bldg:ADEOfAbstractBuildingType">
        <sequence>
          <element name="refurbishmentYear" type="integer" minOccurs="0"/>
          <element name="remark" type="string" minOccurs="0" maxOccurs="unbounded"/>
        </sequence>
      </extension>
    </complexContent>
  </complexType>

  <!-- a new feature type -->
  <element name="WindTurbine" type="energy:WindTurbineType" substitutionGroup="core:AbstractOccupiedSpace"/>
  <complexType name="WindTurbineType">
    <complexContent>
      <extension base="core:AbstractOccupiedSpaceType">
        <sequence>
          <element name="height" type="gml:LengthType" minOccurs="0"/>
          <element name="axis" type="energy:AxisType" minOccurs="0"/>
        </sequence>
      </extension>
    </complexContent>
  </complexType>

  <simpleType name="AxisType">
    <restriction base="string">
      <enumeration value="horizontal"/>
      <enumeration value="vertical"/>
    </restriction>
  </simpleType>
</schema>
```

This command generates the module:

```
ade-generator generate --schema energy.xsd --name "Energy ADE" --package org.example.energy --output out --jar energy-ade.jar
```

The output directory then contains the Java sources and the schema:

```
out
├── java/org/example/energy
│   ├── EnergyADE.java                    the ADE class, registers the module with citygml4j
│   ├── adapter
│   │   ├── BuildingEnergyAdapter.java    the XML adapters
│   │   └── WindTurbineAdapter.java
│   ├── model
│   │   ├── Axis.java                     the model classes
│   │   ├── BuildingEnergy.java
│   │   └── WindTurbine.java
│   ├── module
│   │   └── EnergyADEModule.java          the namespace, the CityGML version, and the schema
│   └── walker
│       └── EnergyADEWalker.java          visits the objects of the ADE
└── resources/org/example/energy/schema
    └── energy.xsd
```

The model classes look like those of citygml4j. This is `WindTurbine`, without its package and imports:

```java
public class WindTurbine extends AbstractOccupiedSpace implements ADEObject {
    private Length height;
    private Axis axis;

    @Override
    public boolean isValidBoundary(Class<? extends AbstractSpaceBoundary> type) {
        return ClosureSurface.class.isAssignableFrom(type)
                || GenericThematicSurface.class.isAssignableFrom(type)
                || ADEObject.class.isAssignableFrom(type);
    }

    public Length getHeight() {
        return height;
    }

    public void setHeight(Length height) {
        this.height = asChild(height);
    }

    public Axis getAxis() {
        return axis;
    }

    public void setAxis(Axis axis) {
        this.axis = axis;
    }
}
```

## 3. Using the Generated Module

There are two ways to use the module:

- **Add the sources to your project** if you want to edit and maintain the code. This is the usual way.
- **Use the JAR file** (`--jar`) if the code needs no changes, or to try an ADE quickly. The JAR file contains the
  compiled classes and the schema files, but not the dependencies.

### Adding the sources to a project

Copy the content of the `java` folder to `src/main/java` and the content of the `resources` folder to
`src/main/resources`.

citygml4j finds an ADE and its adapters by index files in `META-INF/services`. An annotation processor writes them
when the code is compiled, so **the annotation processor must be set up in your build**. Without it, the code still
compiles, but `loadADEs()` does not find the ADE.

With Gradle:

```groovy
dependencies {
    implementation 'org.citygml4j:citygml4j-xml:4.0.2'
    annotationProcessor 'org.citygml4j:citygml4j-xml:4.0.2'
}
```

With Maven, in addition to the dependency on `citygml4j-xml`:

```xml
<plugin>
  <groupId>org.apache.maven.plugins</groupId>
  <artifactId>maven-compiler-plugin</artifactId>
  <configuration>
    <annotationProcessorPaths>
      <path>
        <groupId>org.citygml4j</groupId>
        <artifactId>citygml4j-xml</artifactId>
        <version>4.0.2</version>
      </path>
    </annotationProcessorPaths>
  </configuration>
</plugin>
```

The code is generated for the citygml4j version that the generator itself uses. The version is logged at the start, and
the manifest of the JAR file has it as `Citygml4j-Version`. A comment at the top of the ADE class names the versions of
ade-generator and citygml4j that the code was generated with. With another citygml4j version, the code may need changes,
as any ADE module does.

### Reading

Load the ADE before creating the CityGML context:

```java
ADERegistry.getInstance().loadADEs();
CityGMLContext context = CityGMLContext.newInstance();

CityGMLInputFactory in = context.createCityGMLInputFactory()
        .withChunking(ChunkOptions.defaults());

try (CityGMLReader reader = in.createCityGMLReader(Path.of("input.gml"))) {
    while (reader.hasNext()) {
        AbstractFeature feature = reader.next();
        if (feature instanceof WindTurbine turbine) {
            System.out.println("Wind turbine with a " + turbine.getAxis() + " axis");
        } else if (feature instanceof Building building) {
            for (BuildingEnergy energy : building.getADEProperties(BuildingEnergy.class)) {
                System.out.println("Building refurbished in " + energy.getRefurbishmentYear());
            }
        }
    }
}
```

### Writing

New feature types are written like the features of CityGML. Additional properties of a CityGML feature are added with
`addADEProperty`:

```java
BuildingEnergy energy = new BuildingEnergy();
energy.setRefurbishmentYear(2015);

Building building = new Building();
building.addADEProperty(energy);

CityGMLOutputFactory out = context.createCityGMLOutputFactory(CityGMLVersion.v3_0);
try (CityGMLChunkWriter writer = out.createCityGMLChunkWriter(Path.of("output.gml")).withIndent("  ")) {
    writer.writeMember(building);
}
```

The objects of an ADE can only be written in the CityGML version the ADE is defined for.

### Walking

The walkers of citygml4j also visit the objects of a loaded ADE. To handle them in a walker of your own, extend the
generated walker, override the `visit` methods you need, and call `super.visit(...)` to continue with the nested
objects.

## 4. Command Line

```
ade-generator generate --schema=<xsd> --output=<dir> [OPTIONS]
```

| Option | Description |
|---|---|
| `--schema=<xsd>` | XML Schema of the ADE. Required. |
| `--output=<dir>` | Output directory. Java sources go to its `java` folder, schema files to its `resources` folder. Required. |
| `--config-file=<file>` | JSON configuration file, see [Section 6](#6-configuration-file). |
| `--package=<package>` | Base package of the generated classes. |
| `--name=<name>` | Name of the ADE. It may contain spaces. |
| `--class-name=<class>` | Name of the ADE class. Default: derived from the name, `Energy ADE` gives `EnergyADE`. |
| `--ade-version=<version>` | Version of the ADE. Default: the `version` attribute of the schema. |
| `--jar=<file>` | Also compile the module into this JAR file. An existing file is replaced. |
| `--preview` | Generate the module without compiling it or writing any files. |
| `-L`, `--log-level=<level>` | `error`, `warn`, `info` (default), `debug`, or `trace`. |
| `--log-file=<file>` | Also write the log messages to this file. |
| `-h`, `--help` | Show the help. |
| `-V`, `--version` | Show the version of ade-generator. |

The name and the package of the ADE are required, either as options or in the configuration file.

The generator requires Java 21 or higher. `--jar` needs a JDK, because a Java runtime alone has no compiler.

The exit code is 0 if the module was generated, 1 if there were errors, and 2 if the command line is not valid.

### Existing files

Existing files with the same names are overwritten. If their content differs from the generated files, a warning tells
how many there are, and `--log-level=debug` lists them. Use `--preview` to check this before anything is written.

The generator never deletes files. It warns about other Java files in the generated packages, because they may be left
over from an earlier run.

## 5. Notes, Warnings, and Errors

The generator reports what it finds in the schema and in the configuration file:

- **Notes** (logged as `INFO`) are decisions worth checking, such as a default.
- **Warnings** are problems the generator worked around, such as XML attributes that it skipped.
- **Errors** prevent the generation. No files are written.

Most messages start with the part of the schema they are about:

```
[16:41:25 INFO] energy:WindTurbineType: isValidBoundary accepts ClosureSurface, GenericThematicSurface and the
boundaries of every ADE. Set the boundaries with "types" in the configuration file.
```

`energy:WindTurbineType` is a type, and `energy:WindTurbineType/height` is a property of this type. The keys in the
configuration file have the same form, so you can copy them from the log.

## 6. Configuration File

Some things cannot be derived from the schema. They are set in a JSON file, which is passed with `--config-file`:

```json
{
  "ade": {
    "name": "Energy ADE",
    "className": "EnergyADE",
    "version": "1.0",
    "package": "org.example.energy"
  },
  "mapping": {
    "namespaces": {
      "http://example.org/ade/energy/1.0": {
        "prefix": "energy",
        "package": "org.example.energy.objects"
      }
    },
    "types": {
      "energy:WindTurbineType": {
        "boundaries": ["con:AbstractConstructionSurfaceType", "core:ClosureSurfaceType"]
      }
    },
    "properties": {
      "energy:WindTurbineType/height": { "name": "turbineHeight" }
    }
  }
}
```

All entries are optional. Unknown settings and entries that match nothing in the schema are errors. Keep the file with
your project, because it records how the code was generated.

### `ade`

The same settings as the options `--name`, `--class-name`, `--ade-version`, and `--package`. The options override the
file.

### `mapping.namespaces`

The key is the URI of an ADE namespace.

| Setting | Description |
|---|---|
| `prefix` | Prefix of the namespace, used in the keys of the configuration file and for the default package. Default: the prefix declared in the schema. |
| `package` | Full name of the package for the classes of this namespace, see [Section 8](#8-ades-with-several-namespaces). |

### `mapping.types`

The key is `<prefix>:<TypeName>`.

| Setting | Description |
|---|---|
| `boundaries` | The boundary surfaces that a space type accepts, as names of XML Schema types. |
| `topLevel` | `true` if a feature type is a top-level feature, otherwise `false`. Default: the [tagged value](#tagged-values) of the schema, otherwise `false`. |

In CityGML 3.0, a space only accepts certain types of boundaries. citygml4j calls the method `isValidBoundary` to check
them, and **drops boundaries that are not accepted when it reads a file**. The generator does not know which types a new
space type should accept. By default, these are `ClosureSurface`, `GenericThematicSurface`, and the boundary surfaces of
every ADE, and a note tells you about it. If the space type can have other boundaries, such as walls and roofs, list all
of them here. The list replaces the default, but the boundary surfaces of ADEs are always accepted.

For the types of CityGML, use the usual prefixes, such as `core`, `con`, `bldg`, or `gen`.

### `mapping.properties`

The key is `<prefix>:<TypeName>/<element>`. In CityGML 2.0, the additional properties of CityGML types are global
elements. Their key is `<prefix>:<element>`.

| Setting | Description |
|---|---|
| `name` | Name of the Java field. The names of the getter and setter follow from it. |
| `lod` | Level of detail of a geometry property. Default: the [tagged value](#tagged-values) of the schema, otherwise taken from the element name, such as `lod2Geometry`. |
| `maxOccurs` | Upper bound of an additional property in CityGML 2.0. With 1, the property becomes a single value, with a higher number a list. Default: the [tagged value](#tagged-values) of the schema, otherwise a list. |
| `group` | Name of a choice, set on any of its elements, see [below](#choices). |

`name` is needed if a property clashes with a method that the class inherits. For example, every feature already has a
method `getDescription()`. If a feature type of the ADE has a property `description` of its own, the generator reports
an error, and you have to choose another name:

```json
"energy:WindTurbineType/description": { "name": "turbineDescription" }
```

This only changes the Java code. The XML element keeps its name.

## 7. How the Schema Is Mapped to Java

### Types and names

| XML Schema | Java |
|---|---|
| Feature type, object type, or data type | A class that extends the citygml4j class of its supertype |
| Additional properties of a CityGML type | A class that extends the matching `ADEOf…` class of citygml4j |
| Simple type with enumeration values | An `enum` with `toValue()` and `fromValue(String)` |

- The suffix `Type` is dropped: `WindTurbineType` becomes `WindTurbine`.
- An element that can occur more than once becomes a list with a plural name: `remark` becomes `remarks`. Names that end
  with a preposition, such as `equippedWith`, stay as they are.
- `class` becomes `classifier`, as in citygml4j. A type that has the code properties `class`, `function`, and `usage`
  implements the interface `StandardObjectClassifier`.
- A top-level feature implements the interface `TopLevelFeature`, as `Building` and `Road` do in citygml4j. The generator
  only knows this from the [tagged value](#tagged-values) or the configuration file setting `topLevel`. Subclasses of a
  top-level feature are top-level features, too.
- Enumeration values become constants: `isOnlyHeated` becomes `IS_ONLY_HEATED`.

### Additional properties of CityGML types

**CityGML 3.0:** a type that extends an `ADEOf…Type` of CityGML becomes a class, such as `BuildingEnergy` in the example.
Such a type can have subtypes, and the Java classes then have the same hierarchy.

**CityGML 2.0:** every additional property is a separate element in the schema. The generator collects all elements for
the same CityGML type in one class. For example, the elements for `_AbstractBuilding` become the fields of the class
`BuildingProperties`.

XML Schema does not allow the attribute `maxOccurs` on such a global element, so it cannot express how often the
property may occur. The schema can have a [tagged value](#tagged-values) `maxOccurs` instead:

```xml
<element name="constructionWeight" type="gml:CodeType"
         substitutionGroup="bldg:_GenericApplicationPropertyOfAbstractBuilding">
  <annotation>
    <appinfo>
      <taggedValue xmlns="http://www.interactive-instruments.de/ShapeChange/AppInfo" tag="maxOccurs">1</taggedValue>
    </appinfo>
  </annotation>
</element>
```

Without the tagged value, the property becomes a list. If it can occur only once, set `maxOccurs` in the configuration
file:

```json
"energy:constructionWeight": { "maxOccurs": 1 }
```

The tagged value and the setting are only needed for these properties. Everywhere else, the generator uses the attribute
`maxOccurs` of the schema.

### Property values

| XML Schema | Java |
|---|---|
| `string` | `String` |
| `integer` | `Integer` |
| `double`, `decimal`, `float` | `Double` |
| `boolean` | `Boolean` |
| `date`, `dateTime`, `time`, `duration`, … | Classes of `java.time` |
| Codes, measures, and geometries of GML | The classes of gml-objects, such as `Code`, `Length`, or `MultiSurfaceProperty` |
| `anyType` | `GenericElement`, which keeps the XML content |
| Property type with an object inside | A property class, such as `FacilityProperty` for a type `Facility` |

- Simple types are mapped like the built-in type they are derived from. Restrictions such as patterns are not checked by
  the Java code. A union of simple types becomes a `String`.
- If there is no property class for an object, the generator writes one into the `model` package.
- For a `gml:ReferenceType`, the generator writes a typed reference class if the schema names the target in the
  annotation [`gml:targetElement`](#target-of-a-reference).

### Choices

Each element of an `xs:choice` becomes a field. Only one of them can be set, because each setter clears the others.

Two more methods handle the choice as a whole. For a choice between `stringValue`, `intValue`, and `codeValue`, they are
called `isSetValue()` and `unsetValue()`, after the common end of the names. If the names have none, the choices of the
type are numbered, as in `isSetChoice1()`. You can set a better name with `group` in the configuration file.

### Geometries, envelopes, and visitors

- Geometry properties with a known level of detail are annotated with `@LevelOfDetail`.
- Envelopes and geometry information need no generated code: citygml4j computes both from the fields of the classes.
- The generated classes set themselves as the parent of their child objects, as the classes of citygml4j do.

### Annotations in the schema

Some information cannot be expressed with the XML Schema types alone. ADE schemas can have it in the annotation of an
element. The generator uses these annotations:

| Annotation | Element | Meaning | Configuration file |
|---|---|---|---|
| Tagged value `topLevel` | Feature type | `true` if the feature type is a top-level feature | `topLevel` in [`mapping.types`](#mappingtypes) |
| Tagged value `maxOccurs` | Additional property in CityGML 2.0 | How often the property may occur: a number, or `unbounded` | `maxOccurs` in [`mapping.properties`](#mappingproperties) |
| Tagged value `lod` | Geometry property | Level of detail of the geometry | `lod` in [`mapping.properties`](#mappingproperties) |
| `gml:targetElement` | Property of the type `gml:ReferenceType` | The element that the reference points to | – |

#### Tagged values

Schemas have tagged values, for example, if they were created with ShapeChange or for the 3D City Database. This is how
the feature type `WindTurbine` from [Section 2](#2-a-first-example) is marked as a top-level feature:

```xml
<element name="WindTurbine" type="energy:WindTurbineType" substitutionGroup="core:AbstractOccupiedSpace">
  <annotation>
    <appinfo>
      <taggedValue xmlns="http://www.interactive-instruments.de/ShapeChange/AppInfo" tag="topLevel">true</taggedValue>
    </appinfo>
  </annotation>
</element>
```

And this is a geometry property of `WindTurbineType` with a level of detail:

```xml
<element name="rotorGeometry" type="gml:GeometryPropertyType" minOccurs="0">
  <annotation>
    <appinfo>
      <taggedValue xmlns="http://www.interactive-instruments.de/ShapeChange/AppInfo" tag="lod">2</taggedValue>
    </appinfo>
  </annotation>
</element>
```

The tagged value `maxOccurs` is only used for the
[additional properties of CityGML 2.0 types](#additional-properties-of-citygml-types).

The namespace of `taggedValue` does not matter. Other tagged values, such as `relationType`, are ignored.

If the schema has no tagged values, or if they are wrong, use the configuration file. You do not have to change the
schema:

```json
"mapping": {
  "types": {
    "energy:WindTurbineType": { "topLevel": true }
  },
  "properties": {
    "energy:WindTurbineType/rotorGeometry": { "lod": 2 }
  }
}
```

For each of these values, the generator uses the first one that is available:

1. the setting in the configuration file
2. the tagged value in the schema
3. the default: for `lod`, the level of detail in the element name, such as `lod2Geometry`; for `maxOccurs`, a list; for
   `topLevel`, `false`

There is one exception: `topLevel` cannot be set to `false` if the superclass is a top-level feature. The generator
reports this as an error.

#### Target of a reference

A property of the type `gml:ReferenceType` only holds a link to another object. The annotation `gml:targetElement` is
part of the GML standard and names the element of this object. For example, `WindTurbineType` can have a property that
points to another wind turbine:

```xml
<element name="connectedTo" type="gml:ReferenceType" minOccurs="0">
  <annotation>
    <appinfo>
      <gml:targetElement>energy:WindTurbine</gml:targetElement>
    </appinfo>
  </annotation>
</element>
```

The property then gets a typed reference class, here `WindTurbineReference`. Without the annotation, it is an untyped
`Reference`. This cannot be set in the configuration file.

- `targetElement` must be in the GML namespace. The prefix does not matter.
- The name of the target needs the prefix of its namespace, as declared in the schema. It can only be left out if the
  target is in the default namespace. If the target is not found, the generator reports a warning, and the reference is
  untyped.

## 8. ADEs with Several Namespaces

An ADE can consist of several schemas with different namespaces. Pass the schema that imports all others with
`--schema`. If there is none, write a small schema that only imports them.

- Each namespace gets its own package, so that types with the same name do not clash. The default is the base package
  followed by the prefix of the namespace, such as `org.example.iur.uro`. You can set another one with `package` in the
  configuration file.
- The ADE class, the walker, and the schema files belong to the base package. One ADE class registers all namespaces.
- If the same type occurs in several namespaces, each namespace gets its own class.

## 9. Schema Files

The module contains the schema files of the ADE and all local files they include or import. The schemas of CityGML, GML,
and xAL are not copied, because citygml4j has its own copies. The generator uses these copies too and does not load
these schemas from the internet.

Other files that are imported from a web address are not copied either. The generator reports a warning, because such a
file is loaded from its address whenever the schema of the ADE is parsed. To avoid this, download the file and change
the `schemaLocation` to the local copy before you generate the module.

## 10. Editing and Regenerating the Code

The generated code is a starting point. You can rename things, add methods, or restructure classes as in any other code.

If the schema of the ADE changes later, there are two ways:

- **Small changes:** edit the code by hand.
- **Larger changes:** generate the module again with the same configuration file, and merge the result with your edits,
  for example with git.

It is easier to regenerate the code if you use the configuration file instead of editing the code wherever possible.

Some classes inherit an abstract method that the generator cannot implement. It then writes an empty method, called a
stub, and reports a warning. Complete the stub by hand. `--jar` also works with stubs, but the methods then do nothing.

## 11. Java API

The generator can also be called from Java code:

```java
GeneratorConfig config = new GeneratorConfig(Path.of("energy.xsd"), Path.of("out"),
        "org.example.energy", "Energy ADE", null);

ADEGenerator.Result result = new ADEGenerator(config).run();
if (result.report().hasErrors()) {
    result.report().getEntries().forEach(System.out::println);
}
```

The last argument is the configuration file. A second constructor also takes the class name, the version, and the JAR
file. `run()` writes the files. `generate()` returns the sources in memory instead and needs no output directory.

Problems in the schema or in the configuration file do not throw an exception. They are added to the report, so always
check `hasErrors()`. An exception is thrown if a file cannot be read or written.

The public API consists of the classes `ADEGenerator`, `GeneratorConfig`, and `Report`. All other classes are internal
and may change at any time. The library logs with SLF4J. Its module name is `org.citygml4j.ade.generator`.

## 12. Limitations

The generator reports an error if a schema contains one of the following:

- global elements with an anonymous type
- complex types that are derived by restriction or have simple content
- properties that are declared as a reference to a global element (`<element ref="…"/>`)
- choices that can be repeated or are nested
- property types that can hold more than one object, such as the array properties of GML
- lists of simple values that can occur more than once

XML attributes of ADE types and wildcards (`xs:any`) are skipped with a warning. Their content is lost if a file is read
and written again.

Other limitations:

- ADEs for CityGML 1.0 are not supported.
- The generated code does not read or write CityJSON.
- Each schema gives a module of its own. If an ADE exists for both CityGML 2.0 and 3.0, the two modules do not share
  their model classes.
