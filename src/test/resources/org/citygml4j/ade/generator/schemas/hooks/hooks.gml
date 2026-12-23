<?xml version="1.0" encoding="UTF-8"?>
<core:CityModel xmlns:core="http://www.opengis.net/citygml/3.0" xmlns:bldg="http://www.opengis.net/citygml/building/3.0"
                xmlns:hb="http://example.org/ade/hooks/base" xmlns:hk="http://example.org/ade/hooks">
  <core:cityObjectMember>
    <bldg:Building>
      <core:adeOfAbstractCityObject>
        <hb:FloodRisk>
          <hb:description>river</hb:description>
          <hb:depth uom="m">1.5</hb:depth>
          <hb:source>survey</hb:source>
        </hb:FloodRisk>
      </core:adeOfAbstractCityObject>
      <core:adeOfAbstractCityObject>
        <hk:TsunamiRisk>
          <hb:description>coast</hb:description>
          <hb:depth uom="m">3.5</hb:depth>
          <hb:source>model</hb:source>
          <hk:arrivalTime>20</hk:arrivalTime>
        </hk:TsunamiRisk>
      </core:adeOfAbstractCityObject>
      <core:adeOfAbstractCityObject>
        <hk:FireRisk>
          <hb:description>after a flood</hb:description>
          <hk:level>2</hk:level>
          <hk:cause>
            <hb:FloodRisk>
              <hb:depth uom="m">0.5</hb:depth>
            </hb:FloodRisk>
          </hk:cause>
        </hk:FireRisk>
      </core:adeOfAbstractCityObject>
      <bldg:buildingInstallation>
        <bldg:BuildingInstallation>
          <bldg:adeOfBuildingInstallation>
            <hk:InstallationRisk>
              <hk:note>loose</hk:note>
            </hk:InstallationRisk>
          </bldg:adeOfBuildingInstallation>
        </bldg:BuildingInstallation>
      </bldg:buildingInstallation>
    </bldg:Building>
  </core:cityObjectMember>
  <core:cityObjectMember>
    <hk:Shelter>
      <hk:floodRisk>
        <hk:TsunamiRisk>
          <hb:description>held by a property</hb:description>
          <hk:arrivalTime>5</hk:arrivalTime>
        </hk:TsunamiRisk>
      </hk:floodRisk>
      <hk:capacity>40</hk:capacity>
    </hk:Shelter>
  </core:cityObjectMember>
</core:CityModel>
