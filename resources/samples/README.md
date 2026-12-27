# Samples

Schemas and datasets of existing ADEs for trying out ade-generator. The tests of ade-generator use them, too. They are
copied unchanged unless noted and keep the licence of their origin. The `config.json` files are written for
ade-generator. If a folder has one, pass it with the `--config-file` option.

| Folder | Origin | Commit | Licence |
|---|---|---|---|
| `noise` | https://github.com/citygml4j/noise-ade-citygml4j | a8b6bf3 | Apache License 2.0 |
| `energy` | https://github.com/tudelft3d/Energy_ADE (`xsd`, `test_data`; `datasets-fme` from `FME/input_citygml`) | ef8e25d | Apache License 2.0 |
| `iur/1.4` | https://github.com/citygml4j/iur-ade-citygml4j (`resources/ade-xjc`) | 495817b | Apache License 2.0 |
| `iur/3.2` | https://www.geospatial.jp/iur/ (`schemas/*/3.2`; `datasets` from `sampledata/sampledata_3_2.zip`) | 2026-12-23 | no licence stated |
| `iur/4.0` | https://www.geospatial.jp/iur/ (`schemas/*/4.0`; `datasets` from `sampledata/sampledata_4_0.zip`) | 2026-12-23 | no licence stated |
| `iur/3.2/datasets-fixture` | https://github.com/kei-w/iur-ade-generator (`fixtures`) | 208ad68 | Apache License 2.0 |
| `testade` | https://github.com/3dcitydb/extension-test-ade (`resources/schema`, `resources/datasets`) | 9844e65 | Apache License 2.0 |
| `utility/citygml-3.0` | https://github.com/tum-gis/citygml3-utility-network-ade (`XSD`) | 602fa5f | Apache License 2.0 |
| `utility/citygml-2.0` | https://github.com/TatjanaKutzner/CityGML-UtilityNetwork-ADE (`XSD`) | b8179f2 | Apache License 2.0 |
| `utility/citygml-2.0/datasets` | https://github.com/vp717/CityGML-UtilityNetwork-ADE-Nanaimo-Water-Network-Sample (`data_out`), changed, see below | dd5f582 | source data: Open Government Licence – Nanaimo |
| `3cim` | https://github.com/3CIM/3CIM2.0 (`CityGML-3CIM.xsd`) | 053b255 | CC0 1.0 |

`iur/3.2/schema/iur-3.2.xsd` and `iur/4.0/schema/iur-4.0.xsd` are written for the tests: they only import the i-UR
schemas of their version. i-UR 4.0 and `utility/citygml-3.0` are CityGML 3.0 ADEs, the others are CityGML 2.0 ADEs.
`iur/1.4`, `utility/citygml-3.0`, and `3cim` have no sample data.

Change: `3cim/schema/CityGML-3CIM.xsd` lacks the import of the ShapeChange schema from shapechange.net, because the
tests must not use the network. The schema only describes the tagged values in the annotations.

Change: `utility/citygml-2.0/datasets/nanaimo_water_pipes.gml` is an excerpt of the Nanaimo sample with 24 of 4579 pipes,
upgraded from version 0.9.2 of the Utility Network ADE to 0.9.9. A `Construction` was added as a direct member of the city model.
Street addresses and parcel numbers are left out. Contains information licenced under the Open Government Licence –
Nanaimo
(https://www.nanaimo.ca/your-government/maps-data/open-data-catalogue/open-data-catalogue-licence).
