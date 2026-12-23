/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator;

import org.junit.jupiter.api.extension.AfterEachCallback;
import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.ExtensionContext;

import java.io.IOException;
import java.net.Proxy;
import java.net.ProxySelector;
import java.net.SocketAddress;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;

import static org.junit.jupiter.api.Assertions.assertEquals;

// the tests must run without internet connection: refuses every request to another host and fails the test, also if
// the library that made the request ignores the exception; registered for all tests in META-INF/services
public class NetworkGuard implements BeforeAllCallback, AfterEachCallback {
    private static final Queue<URI> REQUESTS = new ConcurrentLinkedQueue<>();

    private static class Selector extends ProxySelector {
        private static final Set<String> LOCAL = Set.of("localhost", "127.0.0.1", "[::1]", "::1");

        @Override
        public List<Proxy> select(URI uri) {
            if (uri.getHost() == null || LOCAL.contains(uri.getHost())) {
                return List.of(Proxy.NO_PROXY);
            }

            REQUESTS.add(uri);
            throw new IllegalStateException("Tests must not use the network: " + uri);
        }

        @Override
        public void connectFailed(URI uri, SocketAddress address, IOException e) {
        }
    }

    @Override
    public void beforeAll(ExtensionContext context) {
        if (!(ProxySelector.getDefault() instanceof Selector)) {
            ProxySelector.setDefault(new Selector());
        }
    }

    @Override
    public void afterEach(ExtensionContext context) {
        List<URI> requests = new ArrayList<>();
        for (URI request = REQUESTS.poll(); request != null; request = REQUESTS.poll()) {
            requests.add(request);
        }

        assertEquals(List.of(), requests, "Tests must not use the network.");
    }
}
