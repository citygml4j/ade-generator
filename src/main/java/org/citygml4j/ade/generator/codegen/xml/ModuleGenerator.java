/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.codegen.xml;

import com.palantir.javapoet.*;
import org.citygml4j.ade.generator.binding.Binding;
import org.citygml4j.core.model.CityGMLVersion;
import org.citygml4j.core.visitor.ADEWalker;
import org.citygml4j.xml.ade.CityGMLADE;
import org.citygml4j.xml.module.ade.ADEModule;

import javax.lang.model.element.Modifier;
import java.net.URL;
import java.util.Collections;
import java.util.List;

class ModuleGenerator {
    private final XmlNames names;

    ModuleGenerator(XmlNames names) {
        this.names = names;
    }

    TypeSpec module(XmlNames.Module module, CityGMLVersion version, String schemaResource) {
        ClassName className = module.className();
        TypeSpec.Builder builder = TypeSpec.classBuilder(className)
                .addModifiers(Modifier.PUBLIC)
                .superclass(ADEModule.class)
                .addField(FieldSpec.builder(String.class, module.constant(), Modifier.PUBLIC, Modifier.STATIC,
                                Modifier.FINAL)
                        .initializer("$S", module.namespace().namespace().uri())
                        .build())
                .addMethod(MethodSpec.constructorBuilder()
                        .addModifiers(Modifier.PUBLIC)
                        .addStatement("super($N, $S, $T.$L)", module.constant(),
                                module.namespace().namespace().prefix(), CityGMLVersion.class, version.name())
                        .build());

        if (schemaResource != null) {
            builder.addMethod(MethodSpec.methodBuilder("getSchemaResource")
                    .addAnnotation(Override.class)
                    .addModifiers(Modifier.PUBLIC)
                    .returns(URL.class)
                    .addStatement("return $T.class.getResource($S)", className, schemaResource)
                    .build());
        }

        return builder.build();
    }

    TypeSpec adeClass(Binding binding, List<XmlNames.Module> modules) {
        CodeBlock instances = modules.stream()
                .map(module -> CodeBlock.of("new $T()", module.className()))
                .collect(CodeBlock.joining(", "));

        ParameterizedTypeName moduleList = ParameterizedTypeName.get(List.class, ADEModule.class);
        return TypeSpec.classBuilder(names.adeClass())
                .addModifiers(Modifier.PUBLIC)
                .addSuperinterface(CityGMLADE.class)
                .addMethod(MethodSpec.methodBuilder("getName")
                        .addAnnotation(Override.class)
                        .addModifiers(Modifier.PUBLIC)
                        .returns(String.class)
                        .addStatement("return $S", binding.model().name())
                        .build())
                .addMethod(MethodSpec.methodBuilder("getVersion")
                        .addAnnotation(Override.class)
                        .addModifiers(Modifier.PUBLIC)
                        .returns(String.class)
                        .addStatement("return $S", binding.model().version())
                        .build())
                .addMethod(MethodSpec.methodBuilder("getADEModules")
                        .addAnnotation(Override.class)
                        .addModifiers(Modifier.PUBLIC)
                        .returns(moduleList)
                        .addStatement(modules.size() == 1 ? "return $T.singletonList($L)" : "return $T.of($L)",
                                modules.size() == 1 ? Collections.class : List.class, instances)
                        .build())
                .addMethod(MethodSpec.methodBuilder("createADEWalker")
                        .addAnnotation(Override.class)
                        .addModifiers(Modifier.PUBLIC)
                        .returns(ADEWalker.class)
                        .addStatement("return new $T()", names.walkerClass())
                        .build())
                .build();
    }
}
