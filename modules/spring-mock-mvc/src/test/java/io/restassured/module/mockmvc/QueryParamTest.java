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

import io.restassured.module.mockmvc.http.GreetingController;
import io.restassured.module.mockmvc.http.QueryParamController;
import jakarta.servlet.http.HttpServletRequest;
import com.fasterxml.jackson.annotation.JsonValue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static java.util.Arrays.asList;
import static java.util.stream.Collectors.toMap;

import static org.hamcrest.Matchers.equalTo;

public class QueryParamTest {
// @formatter:off

    record Name(String value) {
        @JsonValue
        @Override
        public String toString() {
            return value;
        }
    }

    @Test
    public void param_with_int() throws Exception {
        RestAssuredMockMvc.given().
                standaloneSetup(new GreetingController()).
                queryParam("name", "John").
        when().
                get("/greeting").
        then().
                body("id", equalTo(1)).
                body("content", equalTo("Hello, John!"));
    }

    @Test
    public void query_param() throws Exception {
        RestAssuredMockMvc.given().
                standaloneSetup(new QueryParamController()).
                queryParam("name", "John").
                queryParam("message", "Good!").
        when().
                get("/queryParam").
        then().log().all().
                body("name", equalTo("Hello, John!")).
                body("message", equalTo("Good!")).
                body("_link", equalTo("http://localhost/queryParam?name=John&message=Good!"));
    }

    @Test
    public void java_time_and_string_valued_value_objects_are_sent_without_quotes() {
        RestAssuredMockMvc.given().
                standaloneSetup(new QueryParamController()).
                queryParam("name", new Name("John")).
                queryParam("message", LocalDate.of(2024, 4, 10)).
        when().
                get("/queryParam").
        then().
                body("name", equalTo("Hello, John!")).
                body("message", equalTo("2024-04-10"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"a&b=c", "a#b", "{x}", "a+b", "a b", "100%", "%26", "a/b?c", "caf\u00e9"})
    public void query_param_value_is_received_as_given(String value) {
        RestAssuredMockMvc.given().
                standaloneSetup(new EchoController()).
                queryParam("q", value).
        when().
                get("/echo").
        then().
                body("size()", equalTo(1)).
                body("q", equalTo(asList(value)));
    }

    @Test
    public void query_param_name_is_received_as_given() {
        RestAssuredMockMvc.given().
                standaloneSetup(new EchoController()).
                queryParam("a&{b}", "1").
        when().
                get("/echo").
        then().
                body("size()", equalTo(1)).
                body("'a&{b}'", equalTo(asList("1")));
    }

    @Test
    public void query_param_placeholder_is_not_filled_with_a_path_param() {
        RestAssuredMockMvc.given().
                standaloneSetup(new EchoController()).
                queryParam("q", "{x}").
        when().
                get("/echo/{id}", "7").
        then().
                body("q", equalTo(asList("{x}")));
    }

    @Test
    public void braces_in_a_path_param_keep_working_together_with_query_params() {
        RestAssuredMockMvc.given().
                standaloneSetup(new EchoController()).
                queryParam("q", "1", "2").
        when().
                get("/echo/{id}", "{z}").
        then().
                body("q", equalTo(asList("1", "2")));
    }

    @Test
    public void query_param_of_a_multipart_request_is_received_as_given() {
        RestAssuredMockMvc.given().
                standaloneSetup(new EchoController()).
                queryParam("q", "a&b=c").
                multiPart("file", "content").
        when().
                post("/echo").
        then().
                body("q", equalTo(asList("a&b=c")));
    }

    @RestController
    static class EchoController {

        @GetMapping({"/echo", "/echo/{id}"})
        public Map<String, List<String>> get(HttpServletRequest request) {
            return parameters(request);
        }

        @PostMapping("/echo")
        public Map<String, List<String>> post(HttpServletRequest request) {
            return parameters(request);
        }

        private static Map<String, List<String>> parameters(HttpServletRequest request) {
            return request.getParameterMap().entrySet().stream()
                    .collect(toMap(Map.Entry::getKey, entry -> asList(entry.getValue())));
        }
    }
// @formatter:on
}
