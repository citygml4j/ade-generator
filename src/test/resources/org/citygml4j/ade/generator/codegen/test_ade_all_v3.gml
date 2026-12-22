<?xml version="1.0" encoding="UTF-8"?>
<CityModel xmlns="http://www.opengis.net/citygml/3.0" xmlns:con="http://www.opengis.net/citygml/construction/3.0" xmlns:gml="http://www.opengis.net/gml/3.2" xmlns:bldg="http://www.opengis.net/citygml/building/3.0" xmlns:xAL="urn:oasis:names:tc:ciq:xal:3" xmlns:xlink="http://www.w3.org/1999/xlink" xmlns:test="http://www.citygml.org/ade/TestADE/2.0">
  <gml:name>TestADE dataset using every element</gml:name>
  <cityObjectMember>
    <test:IndustrialBuilding gml:id="ID_industrial_building">
      <boundary>
        <test:SolarRoofSurface gml:id="ID_roof_1">
          <lod2MultiSurface>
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
          </lod2MultiSurface>
          <test:remark>roof with solar panels</test:remark>
        </test:SolarRoofSurface>
      </boundary>
      <bldg:function codeSpace="http://example.org/functions">2000</bldg:function>
      <bldg:adeOfAbstractBuilding>
        <test:BuildingProperties>
          <test:ownerName>Miller</test:ownerName>
          <test:energyPerformanceCertification>
            <test:EnergyPerformanceCertification>
              <test:certificationName>Energy Certificate</test:certificationName>
              <test:certificationName>Energieausweis</test:certificationName>
              <test:certificationId>ID_4711</test:certificationId>
            </test:EnergyPerformanceCertification>
          </test:energyPerformanceCertification>
          <test:buildingUnderground>
            <test:BuildingUnderground gml:id="ID_underground_1">
              <gml:name>Underground car park</gml:name>
              <boundary>
                <con:WallSurface gml:id="ID_underground_1_wall">
                  <lod2MultiSurface>
                    <gml:MultiSurface>
                      <gml:surfaceMember>
                        <gml:Polygon gml:id="ID_underground_1_wall_polygon">
                          <gml:exterior>
                            <gml:LinearRing>
                              <gml:posList srsDimension="3">0.0 0.0 -3.0 10.0 0.0 -3.0 10.0 0.0 0.0 0.0 0.0 0.0 0.0 0.0 -3.0</gml:posList>
                            </gml:LinearRing>
                          </gml:exterior>
                        </gml:Polygon>
                      </gml:surfaceMember>
                    </gml:MultiSurface>
                  </lod2MultiSurface>
                </con:WallSurface>
              </boundary>
              <test:class codeSpace="http://example.org/classes">1010</test:class>
              <test:usage codeSpace="http://example.org/usages">1020</test:usage>
              <test:usage>1030</test:usage>
              <test:energyPerformanceCertification>
                <test:EnergyPerformanceCertification>
                  <test:certificationName>Underground Certificate</test:certificationName>
                  <test:certificationId>ID_0001</test:certificationId>
                </test:EnergyPerformanceCertification>
              </test:energyPerformanceCertification>
              <test:energyPerformanceCertification>
                <test:EnergyPerformanceCertification>
                  <test:certificationName>Second Underground Certificate</test:certificationName>
                  <test:certificationId>ID_0002</test:certificationId>
                </test:EnergyPerformanceCertification>
              </test:energyPerformanceCertification>
              <test:lod0GenericGeometry>
                <gml:Point gml:id="ID_underground_1_point">
                  <gml:pos srsDimension="3">5.0 5.0 -3.0</gml:pos>
                </gml:Point>
              </test:lod0GenericGeometry>
              <test:address>
                <Address gml:id="ID_underground_1_address">
                  <xalAddress>
                    <xAL:Address>
                      <xAL:Country>
                        <xAL:NameElement xAL:NameType="Name">Testland</xAL:NameElement>
                      </xAL:Country>
                    </xAL:Address>
                  </xalAddress>
                </Address>
              </test:address>
              <test:address>
                <Address gml:id="ID_underground_1_address_2">
                  <xalAddress>
                    <xAL:Address>
                      <xAL:Locality xAL:Type="Town">
                        <xAL:NameElement xAL:NameType="Name">Testtown</xAL:NameElement>
                      </xAL:Locality>
                    </xAL:Address>
                  </xalAddress>
                </Address>
              </test:address>
              <test:equippedWith>
                <test:Facility gml:id="ID_facility">
                  <test:electricalPower uom="W">100.0</test:electricalPower>
                </test:Facility>
              </test:equippedWith>
              <test:equippedWith>
                <test:ElectricalAppliance gml:id="ID_electrical_appliance">
                  <test:electricalPower uom="W">2500.0</test:electricalPower>
                </test:ElectricalAppliance>
              </test:equippedWith>
              <test:equippedWith>
                <test:LightingFacility gml:id="ID_lighting_facility">
                  <test:electricalPower uom="kW">1.5</test:electricalPower>
                </test:LightingFacility>
              </test:equippedWith>
              <test:equippedWith xlink:href="#ID_facility"/>
              <test:function codeSpace="http://example.org/functions">1040</test:function>
              <test:function>1050</test:function>
              <test:consistsOf>
                <test:BuildingUndergroundPart gml:id="ID_underground_part">
                  <test:class>1060</test:class>
                  <test:usage>1070</test:usage>
                  <test:energyPerformanceCertification>
                    <test:EnergyPerformanceCertification>
                      <test:certificationName>Part Certificate</test:certificationName>
                      <test:certificationId>ID_0003</test:certificationId>
                    </test:EnergyPerformanceCertification>
                  </test:energyPerformanceCertification>
                  <test:equippedWith>
                    <test:LightingFacility gml:id="ID_part_lighting_facility">
                      <test:electricalPower uom="W">60.0</test:electricalPower>
                    </test:LightingFacility>
                  </test:equippedWith>
                  <test:function>1080</test:function>
                </test:BuildingUndergroundPart>
              </test:consistsOf>
            </test:BuildingUnderground>
          </test:buildingUnderground>
          <test:buildingUnderground>
            <test:BuildingUnderground gml:id="ID_underground_2">
              <test:class>1090</test:class>
              <test:consistsOf xlink:href="#ID_underground_part"/>
            </test:BuildingUnderground>
          </test:buildingUnderground>
          <test:floorArea uom="m2">1200.0</test:floorArea>
        </test:BuildingProperties>
      </bldg:adeOfAbstractBuilding>
      <bldg:buildingPart>
        <test:IndustrialBuildingPart gml:id="ID_industrial_building_part">
          <bldg:function>2010</bldg:function>
          <test:remark>workshop</test:remark>
        </test:IndustrialBuildingPart>
      </bldg:buildingPart>
      <test:remark>factory</test:remark>
    </test:IndustrialBuilding>
  </cityObjectMember>
  <cityObjectMember>
    <test:MovingConstruction gml:id="ID_moving_construction">
      <test:remark>solar carport</test:remark>
      <test:coveredBy>
        <test:SolarRoofSurface gml:id="ID_roof_2">
          <test:remark>first panel row</test:remark>
        </test:SolarRoofSurface>
      </test:coveredBy>
      <test:coveredBy>
        <test:SolarRoofSurface gml:id="ID_roof_3"/>
      </test:coveredBy>
    </test:MovingConstruction>
  </cityObjectMember>
</CityModel>
