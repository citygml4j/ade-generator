/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.roundtrip;

import org.citygml4j.ade.generator.binding.BoundClass;
import org.citygml4j.ade.generator.binding.BoundField;
import org.citygml4j.ade.generator.binding.BoundNamespace;
import org.citygml4j.ade.generator.binding.BoundType;
import org.citygml4j.ade.generator.binding.Binding;
import org.citygml4j.ade.generator.model.HookType;
import org.citygml4j.ade.generator.model.PropertyEncoding;
import org.citygml4j.ade.generator.model.TypeEncoding;
import org.citygml4j.ade.generator.model.ValueRef;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.List;

// the plan of SyntheticData, written from the binding: every generated class with its fields
final class SyntheticPlan {

    private SyntheticPlan() {
    }

    static String of(Binding binding) {
        List<SyntheticData.ClassPlan> classes = new ArrayList<>();
        for (BoundNamespace namespace : binding.namespaces()) {
            for (BoundType type : namespace.types()) {
                if (type instanceof BoundClass boundClass) {
                    classes.add(new SyntheticData.ClassPlan(boundClass.className().reflectionName(),
                            hookHead(boundClass), fields(boundClass)));
                }
            }
        }

        return JsonMapper.builder().build().writeValueAsString(new SyntheticData.Plan(classes));
    }

    // the head of a CityGML 2.0 hook, as {namespace}localName
    private static String hookHead(BoundClass boundClass) {
        if (boundClass.def() instanceof HookType hookType) {
            for (TypeEncoding encoding : hookType.encodings()) {
                if (encoding instanceof TypeEncoding.XML xml && xml.element() == null
                        && xml.substitutionGroup() != null) {
                    return xml.substitutionGroup().toString();
                }
            }
        }

        return null;
    }

    private static List<SyntheticData.FieldPlan> fields(BoundClass boundClass) {
        List<SyntheticData.FieldPlan> fields = new ArrayList<>();
        for (BoundField field : boundClass.fields()) {
            String element = field.def().encodings().stream()
                    .filter(PropertyEncoding.XML.class::isInstance)
                    .map(encoding -> ((PropertyEncoding.XML) encoding).element().toString())
                    .findFirst()
                    .orElse(null);
            fields.add(new SyntheticData.FieldPlan(field.name(), field.getter(), field.setter(), field.list(),
                    field.def().value() instanceof ValueRef.Simple simple && simple.list(),
                    field.def().multiplicity().min(),
                    field.def().choice() != null ? field.def().choice().id() : null,
                    field.def().choice() != null ? field.def().choice().branch() : 0,
                    element));
        }

        return fields;
    }
}
