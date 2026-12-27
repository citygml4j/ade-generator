/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.codegen;

import org.citygml4j.xml.CityGMLContext;

import java.lang.module.ModuleDescriptor;

public class Versions {

    private Versions() {
    }

    public static String generator() {
        return version(Versions.class);
    }

    public static String cityGML4j() {
        return version(CityGMLContext.class);
    }

    // the version is in the manifest on the class path and in the module descriptor on the module path;
    // null if it is not known, for example if the class is not run from its JAR
    private static String version(Class<?> type) {
        ModuleDescriptor descriptor = type.getModule().getDescriptor();
        return descriptor != null ?
                descriptor.rawVersion().orElse(null) :
                type.getPackage().getImplementationVersion();
    }
}
