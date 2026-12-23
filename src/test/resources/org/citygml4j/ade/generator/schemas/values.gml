<?xml version="1.0" encoding="UTF-8"?>
<CityModel xmlns="http://www.opengis.net/citygml/3.0" xmlns:gml="http://www.opengis.net/gml/3.2"
           xmlns:xlink="http://www.w3.org/1999/xlink" xmlns:val="http://example.org/ade/values">
  <cityObjectMember>
    <val:Values gml:id="v1">
      <val:text>some text</val:text>
      <val:flag>true</val:flag>
      <val:count>42</val:count>
      <val:ratio>0.5</val:ratio>
      <val:day>2026-12-22</val:day>
      <val:timestamp>2026-12-22T10:15:30Z</val:timestamp>
      <val:clock>10:15:30Z</val:clock>
      <val:period>P1DT2H</val:period>
      <val:year>2026</val:year>
      <val:link>https://example.org/link</val:link>
      <val:note>first</val:note>
      <val:note>second</val:note>
      <val:reading>1.5</val:reading>
      <val:reading>2.5</val:reading>
      <val:holiday>2026-12-24</val:holiday>
      <val:holiday>2026-12-25</val:holiday>
      <val:numbers>1 2 3</val:numbers>
      <val:days>2026-01-01 2026-12-31</val:days>
      <val:status>isOnlyHeated</val:status>
      <val:history>unknown</val:history>
      <val:history>isOnlyHeated</val:history>
      <val:color>0.1 0.2 0.3</val:color>
      <val:kind codeSpace="https://example.org/kinds">k1</val:kind>
      <val:height uom="m">12.5</val:height>
      <val:lod1Solid xlink:href="#solid1"/>
      <val:building xlink:href="#b1"/>
      <val:sibling xlink:href="#v2"/>
      <val:sibling xlink:href="#v3"/>
      <val:detail>
        <val:label>detail label</val:label>
      </val:detail>
      <val:part>
        <val:Part>
          <val:label>plain part</val:label>
          <val:weight uom="kg">3.0</val:weight>
        </val:Part>
      </val:part>
      <val:part>
        <val:SpecialPart>
          <val:label>special part</val:label>
          <val:remark>special</val:remark>
          <val:rank>1</val:rank>
        </val:SpecialPart>
      </val:part>
      <val:stringValue>chosen</val:stringValue>
    </val:Values>
  </cityObjectMember>
  <cityObjectMember>
    <val:SpecialBuilding gml:id="b1">
      <val:remark>special building</val:remark>
    </val:SpecialBuilding>
  </cityObjectMember>
</CityModel>
