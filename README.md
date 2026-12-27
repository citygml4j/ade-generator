![build](https://img.shields.io/github/actions/workflow/status/citygml4j/ade-generator/ade-generator-build.yml?logo=Gradle)
![release](https://img.shields.io/github/v/release/citygml4j/ade-generator?display_name=tag)
![maven](https://img.shields.io/maven-central/v/org.citygml4j/ade-generator)
[![license](https://img.shields.io/badge/license-Apache_2.0-blue.svg)](https://opensource.org/licenses/Apache-2.0)

# ade-generator
ade-generator generates [citygml4j](https://github.com/citygml4j/citygml4j) modules for
[CityGML ADEs](https://docs.ogc.org/is/20-010/20-010.html#toc66) from their XML Schemas. It supports ADEs for
CityGML 3.0 and 2.0.

A generated module contains everything citygml4j needs to read, process, and write the data of the ADE:
* Java classes for the feature types, data types, and enumerations of the ADE
* XML adapters that read and write these classes
* the ADE class that registers the module with citygml4j, and an ADE walker
* a copy of the XML Schema files of the ADE, for example for validating datasets

The code is generated once and then belongs to your project, where you can edit it like hand-written code.

## Quick start
The following command generates a module for the [Energy ADE](https://github.com/tudelft3d/Energy_ADE), which extends
CityGML 2.0 with data for energy simulations. It creates the Java sources in the folder `out` and, with the option
`--jar`, also a ready-to-use JAR file:

    > ade-generator generate --schema samples/energy/schema/Energy_ADE_3.0_beta7.xsd --name "Energy ADE" --package org.example.energy --output out --jar energy-ade.jar

The schema is part of the [samples](resources/samples), which contain the schemas of several ADEs and datasets for most
of them. The Energy ADE needs no further configuration. The generated module has 109 model classes and 103 XML adapters.

Put the JAR file on the classpath of your citygml4j application and load the ADE before creating the CityGML context:

```java
ADERegistry.getInstance().loadADEs();
CityGMLContext context = CityGMLContext.newInstance();
```

## Documentation
A user guide covering a complete example, the use of the generated code in Gradle and Maven projects, the command line,
the configuration file, the mapping from XML Schema to Java, the Java API, and the limitations is available in
[USER-GUIDE.md](USER-GUIDE.md).

## License
ade-generator is licensed under the [Apache License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0).
See the `LICENSE` file for more details.

The ADE schemas and datasets in the samples come from other projects, see the
[README of the samples](resources/samples/README.md) for their origins and licenses.

## Latest release
The latest release of ade-generator is 1.0.0.

Download the latest ade-generator release binaries [here](https://github.com/citygml4j/ade-generator/releases/latest).
Previous releases are available from the [releases section](https://github.com/citygml4j/ade-generator/releases).

## Contributing
* To file bugs found in the software create a GitHub issue.
* To contribute code for fixing filed issues create a pull request with the issue id.
* To propose a new feature create a GitHub issue and open a discussion.

## Building
ade-generator requires Java 21 or higher. The project uses [Gradle](https://gradle.org/) as build system. To build the
tool from source, clone the repository to your local machine and run the following command from the root of the
repository.

    > gradlew installDist

The script automatically downloads all required dependencies for building the tool. So make sure you are connected
to the internet.

The build process creates the output files in the folder `build/install/ade-generator`. It contains the start
scripts `ade-generator.bat` for Windows and `ade-generator` for Linux and macOS, and the `samples` folder with ADE
schemas and datasets for trying out the tool.

## Maven artifact
ade-generator is also available as Maven artifact from the
[Maven Central Repository](https://search.maven.org/search?q=g:org.citygml4j), for example to run the generator from
your own Java code. See the [user guide](USER-GUIDE.md#11-java-api) for how to use the Java API.

To add ade-generator to your project with Maven, add the following code to your `pom.xml`. You may have to adapt the
ade-generator version number.

```xml
<dependency>
  <groupId>org.citygml4j</groupId>
  <artifactId>ade-generator</artifactId>
  <version>1.0.0</version>
</dependency>
```

Here is how you use ade-generator with your Gradle project.

```groovy
implementation 'org.citygml4j:ade-generator:1.0.0'
```
