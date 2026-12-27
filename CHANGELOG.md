# Changelog

## [Unreleased]

## [1.0.0] - 2026-12-27

This is the initial release of ade-generator.

### Added
- Generate citygml4j modules from the XML Schemas of CityGML 3.0 and 2.0 ADEs, with model classes, XML adapters, the ADE
  class, an ADE walker, and the schema files of the ADE.
- Command-line tool `ade-generator` with the command `generate`.
- Option `--jar` to compile the generated module into a ready-to-use JAR file.
- JSON configuration file for settings that cannot be derived from the schema.
- Java API to run the generator from Java code.
- Samples for trying out and testing the tool, with the schemas of publicly available ADEs and datasets for most of them:
  Energy ADE, Noise ADE, i-UR, Utility Network ADE, 3CIM, and TestADE.

[Unreleased]: https://github.com/citygml4j/ade-generator/compare/v1.0.0...HEAD
[1.0.0]: https://github.com/citygml4j/ade-generator/releases/tag/v1.0.0
