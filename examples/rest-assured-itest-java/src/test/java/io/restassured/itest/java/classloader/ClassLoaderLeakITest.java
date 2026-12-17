/*
 * Copyright 2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *        http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package io.restassured.itest.java.classloader;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledForJreRange;
import org.junit.jupiter.api.condition.JRE;

import java.io.File;
import java.io.OutputStream;
import java.lang.ref.WeakReference;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.MalformedURLException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Loads REST Assured in a class loader of its own, as frameworks that start a test application with its own class
 * loader do, and checks that the class loader can be garbage collected once it's discarded (#2091).
 */
class ClassLoaderLeakITest {
    private HttpServer server;

    @BeforeEach
    void startServer() throws Exception {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/hello", exchange -> {
            byte[] body = "{\"hello\":\"world\"}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(body);
            }
        });
        server.start();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    // On Java 17 a cache in the method handles that implement equals(..) of records keeps the class loader of the last
    // record that used them, which later Java versions no longer do
    @Test
    @EnabledForJreRange(min = JRE.JAVA_21)
    void the_class_loader_of_rest_assured_can_be_garbage_collected_after_the_http_clients_are_closed() throws Exception {
        WeakReference<ClassLoader> loader = sendRequestsWithOwnClassLoader();

        long deadline = System.nanoTime() + Duration.ofSeconds(30).toNanos();
        for (int i = 0; loader.get() != null && System.nanoTime() < deadline; i++) {
            if (i % 20 == 0) {
                clearSoftReferences();
            }
            System.gc();
            Thread.sleep(100);
        }

        assertThat(loader.get()).as("the class loader of REST Assured").isNull();
    }

    // The JDK keeps some caches, such as those of reflection, with soft references, which it clears only when the heap is
    // about to run out
    private static void clearSoftReferences() {
        List<long[]> filler = new ArrayList<>();
        try {
            while (true) {
                filler.add(new long[1 << 20]);
            }
        } catch (OutOfMemoryError e) {
            filler.clear();
        }
    }

    // Sends requests with a copy of REST Assured in its own class loader, which is also the context class loader of the
    // thread, as in Quarkus tests, then closes the HTTP clients and discards the class loader
    private WeakReference<ClassLoader> sendRequestsWithOwnClassLoader() throws Exception {
        Thread thread = Thread.currentThread();
        ClassLoader previous = thread.getContextClassLoader();
        try (URLClassLoader loader = new URLClassLoader(classPath(), ClassLoader.getPlatformClassLoader())) {
            thread.setContextClassLoader(loader);
            loader.loadClass(Requests.class.getName()).getMethod("send", int.class).invoke(null, server.getAddress().getPort());
            return new WeakReference<>(loader);
        } finally {
            thread.setContextClassLoader(previous);
        }
    }

    // Without Groovy, whose ClassValue caches on JDK classes keep the class loader that loaded Groovy
    private static URL[] classPath() {
        return Arrays.stream(System.getProperty("java.class.path").split(File.pathSeparator))
                .filter(path -> !new File(path).getName().matches("(groovy|json-path-gpath|xml-path-gpath).*")).map(path -> {
            try {
                return new File(path).toURI().toURL();
            } catch (MalformedURLException e) {
                throw new IllegalStateException(e);
            }
        }).toArray(URL[]::new);
    }
}
