<?xml version="1.0" encoding="UTF-8"?>
<core:CityModel xmlns:core="http://www.opengis.net/citygml/2.0" xmlns:bldg="http://www.opengis.net/citygml/building/2.0" xmlns:gml="http://www.opengis.net/gml" xmlns:xAL="urn:oasis:names:tc:ciq:xsdschema:xAL:2.0" xmlns:xlink="http://www.w3.org/1999/xlink" xmlns:test="http://www.citygml.org/ade/TestADE/1.0">
  <gml:name>TestADE 1.0 dataset using every element</gml:name>
  <core:cityObjectMember>
    <test:IndustrialBuilding gml:id="ID_industrial_building">
      <bldg:function>2000</bldg:function>
      <bldg:boundedBy>
        <test:IndustrialBuildingRoofSurface gml:id="ID_roof_1">
          <bldg:lod2MultiSurface>
            <gml:MultiSurface>
              <gml:surfaceMember>
                <gml:Polygon gml:id="ID_roof_1_polygon">
                  <gml:exterior>
                    <gml:LinearRing>
                      <gml:posList srsDimension="3">0.0 0.0 10.0 10.0 0.0 10.0 10.0 10.0 12.0 0.0 10.0 12.0 0.0 0.0 10.0</gml:posList>
                    </gml:LinearRing>
                  </gml:exterior>
                </gml:Polygon>
              </gml:surfaceMember>
            </gml:MultiSurface>
          </bldg:lod2MultiSurface>
          <test:remark>roof with solar panels</test:remark>
        </test:IndustrialBuildingRoofSurface>
      </bldg:boundedBy>
      <bldg:consistsOfBuildingPart>
        <test:IndustrialBuildingPart gml:id="ID_industrial_building_part">
          <bldg:function>2010</bldg:function>
          <test:remark>workshop</test:remark>
        </test:IndustrialBuildingPart>
      </bldg:consistsOfBuildingPart>
      <test:ownerName>Miller</test:ownerName>
      <test:floorArea uom="m2">1200.0</test:floorArea>
      <test:energyPerformanceCertification>
        <test:EnergyPerformanceCertification>
          <test:certificationName>Energy Certificate</test:certificationName>
          <test:certificationName>Energieausweis</test:certificationName>
          <test:certificationid>ID_4711</test:certificationid>
        </test:EnergyPerformanceCertification>
      </test:energyPerformanceCertification>
      <test:buildingUnit>
        <test:BuildingUnit gml:id="ID_building_unit">
          <gml:name>Office unit</gml:name>
          <test:class codeSpace="http://example.org/classes">1010</test:class>
          <test:usage codeSpace="http://example.org/usages">1020</test:usage>
          <test:usage>1030</test:usage>
          <test:function codeSpace="http://example.org/functions">1040</test:function>
          <test:function>1050</test:function>
          <test:energyPerformanceCertification>
            <test:EnergyPerformanceCertification>
              <test:certificationName>Unit Certificate</test:certificationName>
              <test:certificationid>ID_0001</test:certificationid>
            </test:EnergyPerformanceCertification>
          </test:energyPerformanceCertification>
          <test:energyPerformanceCertification>
            <test:EnergyPerformanceCertification>
              <test:certificationName>Second Unit Certificate</test:certificationName>
              <test:certificationid>ID_0002</test:certificationid>
            </test:EnergyPerformanceCertification>
          </test:energyPerformanceCertification>
          <test:lod2MultiCurve>
            <gml:MultiCurve>
              <gml:curveMember>
                <gml:LineString>
                  <gml:posList srsDimension="3">0.0 0.0 0.0 1.0 0.0 0.0</gml:posList>
                </gml:LineString>
              </gml:curveMember>
            </gml:MultiCurve>
          </test:lod2MultiCurve>
          <test:lod3MultiCurve>
            <gml:MultiCurve>
              <gml:curveMember>
                <gml:LineString>
                  <gml:posList srsDimension="3">0.0 0.0 0.0 2.0 0.0 0.0</gml:posList>
                </gml:LineString>
              </gml:curveMember>
            </gml:MultiCurve>
          </test:lod3MultiCurve>
          <test:lod4MultiCurve>
            <gml:MultiCurve>
              <gml:curveMember>
                <gml:LineString>
                  <gml:posList srsDimension="3">0.0 0.0 0.0 3.0 0.0 0.0</gml:posList>
                </gml:LineString>
              </gml:curveMember>
            </gml:MultiCurve>
          </test:lod4MultiCurve>
          <test:lod1MultiSurface>
            <gml:MultiSurface>
              <gml:surfaceMember>
                <gml:Polygon>
                  <gml:exterior>
                    <gml:LinearRing>
                      <gml:posList srsDimension="3">0.0 0.0 1.0 1.0 0.0 1.0 1.0 1.0 1.0 0.0 0.0 1.0</gml:posList>
                    </gml:LinearRing>
                  </gml:exterior>
                </gml:Polygon>
              </gml:surfaceMember>
            </gml:MultiSurface>
          </test:lod1MultiSurface>
          <test:lod2MultiSurface>
            <gml:MultiSurface>
              <gml:surfaceMember>
                <gml:Polygon>
                  <gml:exterior>
                    <gml:LinearRing>
                      <gml:posList srsDimension="3">0.0 0.0 2.0 1.0 0.0 2.0 1.0 1.0 2.0 0.0 0.0 2.0</gml:posList>
                    </gml:LinearRing>
                  </gml:exterior>
                </gml:Polygon>
              </gml:surfaceMember>
            </gml:MultiSurface>
          </test:lod2MultiSurface>
          <test:lod3MultiSurface>
            <gml:MultiSurface>
              <gml:surfaceMember>
                <gml:Polygon>
                  <gml:exterior>
                    <gml:LinearRing>
                      <gml:posList srsDimension="3">0.0 0.0 3.0 1.0 0.0 3.0 1.0 1.0 3.0 0.0 0.0 3.0</gml:posList>
                    </gml:LinearRing>
                  </gml:exterior>
                </gml:Polygon>
              </gml:surfaceMember>
            </gml:MultiSurface>
          </test:lod3MultiSurface>
          <test:lod4MultiSurface>
            <gml:MultiSurface>
              <gml:surfaceMember>
                <gml:Polygon>
                  <gml:exterior>
                    <gml:LinearRing>
                      <gml:posList srsDimension="3">0.0 0.0 4.0 1.0 0.0 4.0 1.0 1.0 4.0 0.0 0.0 4.0</gml:posList>
                    </gml:LinearRing>
                  </gml:exterior>
                </gml:Polygon>
              </gml:surfaceMember>
            </gml:MultiSurface>
          </test:lod4MultiSurface>
          <test:lod1Solid>
            <gml:Solid>
              <gml:exterior>
                <gml:CompositeSurface>
                  <gml:surfaceMember>
                    <gml:Polygon>
                      <gml:exterior>
                        <gml:LinearRing>
                          <gml:posList srsDimension="3">0.0 0.0 5.0 1.0 0.0 5.0 1.0 1.0 5.0 0.0 0.0 5.0</gml:posList>
                        </gml:LinearRing>
                      </gml:exterior>
                    </gml:Polygon>
                  </gml:surfaceMember>
                </gml:CompositeSurface>
              </gml:exterior>
            </gml:Solid>
          </test:lod1Solid>
          <test:lod2Solid>
            <gml:Solid>
              <gml:exterior>
                <gml:CompositeSurface>
                  <gml:surfaceMember>
                    <gml:Polygon>
                      <gml:exterior>
                        <gml:LinearRing>
                          <gml:posList srsDimension="3">0.0 0.0 6.0 1.0 0.0 6.0 1.0 1.0 6.0 0.0 0.0 6.0</gml:posList>
                        </gml:LinearRing>
                      </gml:exterior>
                    </gml:Polygon>
                  </gml:surfaceMember>
                </gml:CompositeSurface>
              </gml:exterior>
            </gml:Solid>
          </test:lod2Solid>
          <test:lod3Solid>
            <gml:Solid>
              <gml:exterior>
                <gml:CompositeSurface>
                  <gml:surfaceMember>
                    <gml:Polygon>
                      <gml:exterior>
                        <gml:LinearRing>
                          <gml:posList srsDimension="3">0.0 0.0 7.0 1.0 0.0 7.0 1.0 1.0 7.0 0.0 0.0 7.0</gml:posList>
                        </gml:LinearRing>
                      </gml:exterior>
                    </gml:Polygon>
                  </gml:surfaceMember>
                </gml:CompositeSurface>
              </gml:exterior>
            </gml:Solid>
          </test:lod3Solid>
          <test:lod4Solid>
            <gml:Solid>
              <gml:exterior>
                <gml:CompositeSurface>
                  <gml:surfaceMember>
                    <gml:Polygon>
                      <gml:exterior>
                        <gml:LinearRing>
                          <gml:posList srsDimension="3">0.0 0.0 8.0 1.0 0.0 8.0 1.0 1.0 8.0 0.0 0.0 8.0</gml:posList>
                        </gml:LinearRing>
                      </gml:exterior>
                    </gml:Polygon>
                  </gml:surfaceMember>
                </gml:CompositeSurface>
              </gml:exterior>
            </gml:Solid>
          </test:lod4Solid>
          <test:address>
            <core:Address gml:id="ID_building_unit_address">
              <core:xalAddress>
                <xAL:AddressDetails>
                  <xAL:Country>
                    <xAL:CountryName>Testland</xAL:CountryName>
                  </xAL:Country>
                </xAL:AddressDetails>
              </core:xalAddress>
            </core:Address>
          </test:address>
          <test:equippedWith>
            <test:DHWFacilities gml:id="ID_dhw_facilities">
              <test:totalValue uom="W">2500.0</test:totalValue>
            </test:DHWFacilities>
          </test:equippedWith>
          <test:equippedWith>
            <test:LightingFacilities gml:id="ID_lighting_facilities">
              <test:totalValue uom="kW">1.5</test:totalValue>
            </test:LightingFacilities>
          </test:equippedWith>
          <test:equippedWith xlink:href="#ID_dhw_facilities"/>
          <test:consistsOf>
            <test:BuildingUnitPart gml:id="ID_building_unit_part">
              <test:class>1060</test:class>
              <test:usage>1070</test:usage>
              <test:function>1080</test:function>
            </test:BuildingUnitPart>
          </test:consistsOf>
          <test:consistsOf xlink:href="#ID_building_unit_part"/>
        </test:BuildingUnit>
      </test:buildingUnit>
      <test:buildingUnit>
        <test:BuildingUnitPart gml:id="ID_building_unit_part_2">
          <test:class>1090</test:class>
        </test:BuildingUnitPart>
      </test:buildingUnit>
      <test:buildingUnit xlink:href="#ID_building_unit"/>
      <test:remark>factory</test:remark>
    </test:IndustrialBuilding>
  </core:cityObjectMember>
  <core:cityObjectMember>
    <test:OtherConstruction gml:id="ID_other_construction">
      <test:boundedBy>
        <bldg:WallSurface gml:id="ID_wall">
          <bldg:lod2MultiSurface>
            <gml:MultiSurface>
              <gml:surfaceMember>
                <gml:Polygon>
                  <gml:exterior>
                    <gml:LinearRing>
                      <gml:posList srsDimension="3">0.0 0.0 0.0 1.0 0.0 0.0 1.0 0.0 1.0 0.0 0.0 0.0</gml:posList>
                    </gml:LinearRing>
                  </gml:exterior>
                </gml:Polygon>
              </gml:surfaceMember>
            </gml:MultiSurface>
          </bldg:lod2MultiSurface>
        </bldg:WallSurface>
      </test:boundedBy>
      <test:boundedBy>
        <test:IndustrialBuildingRoofSurface gml:id="ID_roof_2"/>
      </test:boundedBy>
    </test:OtherConstruction>
  </core:cityObjectMember>
</core:CityModel>
