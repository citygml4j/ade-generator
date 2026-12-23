/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.codegen;

import java.io.File;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

// calls RoundTripRunner in a class loader of its own, so that the ADE gets its own citygml4j registries; setting up
// citygml4j takes 1 to 2 seconds, so a runner is meant to be used for all tests of a module
class IsolatedRunner implements AutoCloseable {
    private final URLClassLoader loader;

    // classes: a folder or JAR file that replaces the samples, or null to use the samples
    IsolatedRunner(Path classes) throws Exception {
        List<URL> urls = new ArrayList<>();
        if (classes != null) {
            urls.add(classes.toUri().toURL());
        }

        for (String entry : System.getProperty("java.class.path").split(File.pathSeparator)) {
            if (classes == null || !entry.contains("citygml4j-samples")) {
                urls.add(Path.of(entry).toUri().toURL());
            }
        }

        loader = new URLClassLoader(urls.toArray(URL[]::new), ClassLoader.getPlatformClassLoader());
    }

    Object run(String method, String... arguments) throws Exception {
        Class<?>[] types = new Class<?>[arguments.length];
        Arrays.fill(types, String.class);
        return loader.loadClass(RoundTripRunner.class.getName())
                .getMethod(method, types)
                .invoke(null, (Object[]) arguments);
    }

    @Override
    public void close() throws Exception {
        loader.close();
    }
}
