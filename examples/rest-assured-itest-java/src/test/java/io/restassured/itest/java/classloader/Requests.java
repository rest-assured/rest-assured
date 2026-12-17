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

import io.restassured.RestAssured;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;

/**
 * Loaded by the class loader of {@link ClassLoaderLeakITest}, with the copy of REST Assured in it.
 */
public final class Requests {
    private Requests() {
    }

    public static void send(int port) {
        try {
            given().port(port).when().get("/hello").then().statusCode(200).body("hello", equalTo("world"));
            // The body isn't read, so REST Assured closes it once the response is unreachable
            given().port(port).when().get("/hello").then().statusCode(200);
        } finally {
            RestAssured.closeHttpClients();
        }
    }
}
