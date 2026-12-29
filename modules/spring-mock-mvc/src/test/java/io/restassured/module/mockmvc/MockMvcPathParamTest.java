/*
 * Copyright 2019 the original author or authors.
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

package io.restassured.module.mockmvc;

import com.fasterxml.jackson.annotation.JsonValue;
import io.restassured.http.Method;
import io.restassured.module.mockmvc.http.GreetingController;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.equalTo;

public class MockMvcPathParamTest {
    @BeforeEach
    public void configureMockMvcInstance() {
        RestAssuredMockMvc.standaloneSetup(new GreetingController());
    }

    @AfterEach
    public void restRestAssured() {
        RestAssuredMockMvc.reset();
    }
// @formatter:off

    @Test
    public void unnamed_path_param_works() {
        RestAssuredMockMvc.given().
                queryParam("name", "John").
        when().
                get("/{x}", "greeting").
        then().
                body("id", equalTo(1)).
                body("content", equalTo("Hello, John!"));
    }
// @formatter:on

    @Test
    public void should_succeed_with_get_method_when_named_parameter() {
        RestAssuredMockMvc.given()
                .pathParam("name", "John")
            .when()
                .get("/greeting/{name}")
            .then()
                .body("id", equalTo(1))
                .body("content", equalTo("Hello, John!"));
    }

    @Test
    public void should_succeed_with_get_method_when_unnamed_parameter() {
        RestAssuredMockMvc.given()
            .when()
                .get("/greeting/{name}", "John")
            .then()
                .body("id", equalTo(1))
                .body("content", equalTo("Hello, John!"));
    }

    @Test
    public void should_succeed_with_get_method_with_named_parameter_and_unnamed_parameter() {
        RestAssuredMockMvc.given()
                .pathParam("date", "2023-08-31")
            .when()
                .get("/greeting/{name}/{date}", "John")
            .then()
                .body("id", equalTo(1))
                .body("content", equalTo("Hello, John! Today is 2023-08-31"));
    }

    @Test
    public void should_succeed_with_get_method_when_named_parameter_is_single_map_value() {
        final Map<String, Object> pathParams = Collections.singletonMap("name", "John");
        RestAssuredMockMvc.given()
                .pathParams(pathParams)
            .when()
                .get("/greeting/{name}")
            .then()
                .body("id", equalTo(1))
                .body("content", equalTo("Hello, John!"));
    }

    @Test
    public void should_succeed_with_get_method_when_named_parameter_is_multi_map_value() {
        final Map<String, Object> pathParams = new HashMap<>();
        pathParams.put("name", "John");
        pathParams.put("date", "2023-08-30");

        RestAssuredMockMvc.given()
                .pathParams(pathParams)
            .when()
                .get("/greeting/{name}/{date}")
            .then()
                .body("id", equalTo(1))
                .body("content", equalTo("Hello, John! Today is 2023-08-30"));
    }

    @Test
    public void should_succeed_with_get_method_when_named_parameter_per_add_method() {
        RestAssuredMockMvc.given()
                .pathParam("name", "John")
                .pathParam("date", "2023-08-30")
            .when()
                .get("/greeting/{name}/{date}")
            .then()
                .body("id", equalTo(1))
                .body("content", equalTo("Hello, John! Today is 2023-08-30"));
    }

    @Test
    public void should_fail_with_get_method_when_does_not_has_params() {
        // Supplier created to fix sonar error.
        Supplier<Void> restAssuredExecutionSupplier = () -> {
            RestAssuredMockMvc.given()
                .when()
                    .get("/greeting/{name}/{date}")
                .then();

            return null;
        };

        assertThatThrownBy(restAssuredExecutionSupplier::get)
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("No values were found for the request's pathParams.");
    }

    @Test
    public void should_succeed_with_request_method_when_named_parameter() {
        RestAssuredMockMvc.given()
                .pathParam("name", "John")
            .when()
                .request(Method.GET, "/greeting/{name}")
            .then()
                .body("id", equalTo(1))
                .body("content", equalTo("Hello, John!"));
    }

    @Test
    public void should_succeed_with_request_method_when_unnamed_parameter() {
        RestAssuredMockMvc.given()
            .when()
                .request(Method.GET, "/greeting/{name}", "John")
            .then()
                .body("id", equalTo(1))
                .body("content", equalTo("Hello, John!"));
    }

    @Test
    public void should_succeed_with_request_method_with_named_parameter_and_unnamed_parameter() {
        RestAssuredMockMvc.given()
                .pathParam("date", "2023-08-31")
            .when()
                .request(Method.GET, "/greeting/{name}/{date}", "John")
            .then()
                .body("id", equalTo(1))
                .body("content", equalTo("Hello, John! Today is 2023-08-31"));
    }

    @Test
    public void should_succeed_with_request_method_when_named_parameter_is_single_map_value() {
        final Map<String, Object> pathParams = Collections.singletonMap("name", "John");
        RestAssuredMockMvc.given()
                .pathParams(pathParams)
            .when()
                .request(Method.GET, "/greeting/{name}")
            .then()
                .body("id", equalTo(1))
                .body("content", equalTo("Hello, John!"));
    }

    @Test
    public void should_succeed_with_request_method_when_named_parameter_is_multi_map_value() {
        final Map<String, Object> pathParams = new HashMap<>();
        pathParams.put("name", "John");
        pathParams.put("date", "2023-08-30");

        RestAssuredMockMvc.given()
                .pathParams(pathParams)
            .when()
                .request(Method.GET, "/greeting/{name}/{date}")
            .then()
                .body("id", equalTo(1))
                .body("content", equalTo("Hello, John! Today is 2023-08-30"));
    }

    @Test
    public void should_succeed_with_request_method_when_named_parameter_as_value_pairs() {
        RestAssuredMockMvc.given()
                .pathParams("name", "John", "date", "2023-08-30")
            .when()
                .request(Method.GET, "/greeting/{name}/{date}")
            .then()
                .body("id", equalTo(1))
                .body("content", equalTo("Hello, John! Today is 2023-08-30"));
    }

    @Test
    public void should_succeed_with_request_method_when_has_only_unnamed_parameter() {
        RestAssuredMockMvc.given()
            .when()
                .request(Method.GET, "/greeting/{name}/{date}", "John", "2023-08-30")
            .then()
                .body("id", equalTo(1))
                .body("content", equalTo("Hello, John! Today is 2023-08-30"));
    }

    @Test
    public void should_fail_with_request_method_when_does_not_has_params() {
        // Supplier created to fix sonar error.
        Supplier<Void> restAssuredExecutionSupplier = () -> {
            RestAssuredMockMvc.given()
                .when()
                    .request(Method.GET, "/greeting/{name}/{date}")
                .then();

            return null;
        };

        assertThatThrownBy(restAssuredExecutionSupplier::get)
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("No values were found for the request's pathParams.");
    }

    @Test
    public void unnamed_path_param_value_object_is_serialized_like_a_named_path_param() {
        RestAssuredMockMvc.given()
            .when()
                .get("/greeting/{name}/{date}", new Name("John"), "today")
            .then()
                .body("content", equalTo("Hello, John! Today is today"));
    }

    @Test
    public void should_fail_with_get_method_when_fewer_unnamed_parameters_than_placeholders() {
        assertThatThrownBy(() -> RestAssuredMockMvc.given()
            .when()
                .get("/users/{id}/{x}", "1"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("Invalid number of path parameters. Expected 2, was 1. Undefined path parameters are: x.");
    }

    @Test
    public void should_fail_with_get_method_when_named_parameter_leaves_a_placeholder_undefined() {
        assertThatThrownBy(() -> RestAssuredMockMvc.given()
                .pathParam("date", "2023-08-31")
            .when()
                .get("/greeting/{name}/{date}"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("Invalid number of path parameters. Expected 2, was 1. Undefined path parameters are: name.");
    }

    @Test
    public void should_succeed_with_get_method_when_unnamed_parameters_exactly_match_placeholders() {
        RestAssuredMockMvc.given()
            .when()
                .get("/greeting/{name}/{date}", "John", "2023-08-31")
            .then()
                .body("content", equalTo("Hello, John! Today is 2023-08-31"));
    }

    @Test
    public void should_succeed_with_get_method_when_there_are_extra_unnamed_parameters() {
        RestAssuredMockMvc.given()
            .when()
                .get("/greeting/{name}", "John", "extra")
            .then()
                .body("content", equalTo("Hello, John!"));
    }

    @Test
    public void should_succeed_with_get_method_when_path_has_no_placeholders() {
        RestAssuredMockMvc.given()
            .when()
                .get("/greeting")
            .then()
                .body("content", equalTo("Hello, World!"));
    }

    public record Name(String value) {
        @JsonValue
        public String value() {
            return value;
        }

        @Override
        public String toString() {
            return "Name[" + value + "]";
        }
    }
}
