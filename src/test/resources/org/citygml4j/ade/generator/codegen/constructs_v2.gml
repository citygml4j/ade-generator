<?xml version="1.0" encoding="UTF-8"?>
<core:CityModel xmlns:core="http://www.opengis.net/citygml/2.0" xmlns:bldg="http://www.opengis.net/citygml/building/2.0" xmlns:brid="http://www.opengis.net/citygml/bridge/2.0" xmlns:tun="http://www.opengis.net/citygml/tunnel/2.0" xmlns:gml="http://www.opengis.net/gml" xmlns:c="http://example.org/ade/constructs/2.0">
  <core:cityObjectMember>
    <c:Facility gml:id="ID_facility">
      <c:remark>a hook of the namespace on a feature of the namespace</c:remark>
      <c:unit uom="kWh/(m2*day)"/>
      <c:anything>text and <c:nested level="1">elements</c:nested> mixed</c:anything>
      <c:anything>plain text</c:anything>
      <c:height uom="m">12.5</c:height>
    </c:Facility>
  </core:cityObjectMember>
  <core:cityObjectMember>
    <bldg:Building gml:id="ID_building">
      <c:remark>a hook of the namespace on a core feature</c:remark>
      <c:immissionPoints>1 2 3</c:immissionPoints>
    </bldg:Building>
  </core:cityObjectMember>
  <core:cityObjectMember>
    <brid:Bridge gml:id="ID_bridge">
      <brid:boundedBy>
        <brid:WallSurface gml:id="ID_bridge_wall">
          <c:bridgeMaterial codeSpace="materials">concrete</c:bridgeMaterial>
        </brid:WallSurface>
      </brid:boundedBy>
    </brid:Bridge>
  </core:cityObjectMember>
  <core:cityObjectMember>
    <tun:Tunnel gml:id="ID_tunnel">
      <tun:boundedBy>
        <tun:WallSurface gml:id="ID_tunnel_wall">
          <c:tunnelMaterial codeSpace="materials">rock</c:tunnelMaterial>
        </tun:WallSurface>
      </tun:boundedBy>
    </tun:Tunnel>
  </core:cityObjectMember>
</core:CityModel>
