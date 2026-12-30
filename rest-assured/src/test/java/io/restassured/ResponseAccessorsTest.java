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

package io.restassured;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.restassured.builder.ResponseBuilder;
import io.restassured.filter.time.TimingFilter;
import io.restassured.http.Cookie;
import io.restassured.http.Cookies;
import io.restassured.internal.RestAssuredResponseImpl;
import io.restassured.response.Response;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.entry;
import static org.hamcrest.Matchers.equalTo;

/**
 * Characterizes the response accessors end to end against a local HTTP server, with and without body expectations.
 */
class ResponseAccessorsTest {

    private HttpServer server;

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/json", exchange -> {
            exchange.getResponseHeaders().add("Set-Cookie", "JSESSIONID=abc");
            exchange.getResponseHeaders().add("Set-Cookie", "other=x");
            send(exchange, "application/json; charset=UTF-8", "{\"s\":\"åäö\"}");
        });
        server.createContext("/mixed-cookies", exchange -> {
            exchange.getResponseHeaders().add("Set-Cookie", "");
            exchange.getResponseHeaders().add("Set-Cookie", "a=1");
            exchange.getResponseHeaders().add("Set-Cookie", "empty=");
            exchange.getResponseHeaders().add("Set-Cookie", "");
            send(exchange, "text/plain", "ok");
        });
        server.createContext("/empty-cookie", exchange -> {
            exchange.getResponseHeaders().add("Set-Cookie", "");
            send(exchange, "text/plain", "ok");
        });
        server.createContext("/html", exchange -> send(exchange, "text/html", "<html><body><p>x</p></body></html>"));
        server.start();
        RestAssured.baseURI = "http://127.0.0.1";
        RestAssured.port = server.getAddress().getPort();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
        RestAssured.reset();
    }

    @Test
    void response_without_expectations_exposes_status_headers_cookies_and_body() {
        Response response = given().get("/json");

        assertThat(((RestAssuredResponseImpl) response).getLogRepository()).isNotNull();
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.statusLine()).isEqualTo("HTTP/1.1 200 OK");
        assertThat(response.contentType()).isEqualTo("application/json; charset=UTF-8");
        assertThat(response.header("Content-Type")).isEqualTo("application/json; charset=UTF-8");
        assertThat(response.cookies()).containsExactly(entry("JSESSIONID", "abc"), entry("other", "x"));
        assertThat(response.sessionId()).isEqualTo("abc");
        assertThat(((RestAssuredResponseImpl) response).isInputStream()).isTrue();
        assertThat(response.asString()).isEqualTo("{\"s\":\"åäö\"}");
        assertThat(response.asString()).isEqualTo("{\"s\":\"åäö\"}");
        assertThat(response.asByteArray()).isEqualTo("{\"s\":\"åäö\"}".getBytes(StandardCharsets.UTF_8));
        assertThat(response.<String>path("s")).isEqualTo("åäö");
        assertThat(response.jsonPath().getString("s")).isEqualTo("åäö");
        assertThat(response.time()).isGreaterThanOrEqualTo(0);
        Map<?, ?> map = response.as(Map.class);
        assertThat(map).isEqualTo(Map.of("s", "åäö"));
    }

    @Test
    void empty_cookie_headers_do_not_break_cookie_validation_or_accessors() {
        Response response = given().get("/mixed-cookies").then().cookie("a", "1").cookie("empty", "").extract().response();

        assertThat(response.getHeaders().getValues("Set-Cookie")).containsExactly("", "a=1", "empty=", "");
        assertThat(response.cookies()).containsExactly(entry("a", "1"), entry("empty", ""));
        assertThat(response.getDetailedCookies().size()).isEqualTo(2);
        assertThat(response.asString()).isEqualTo("ok");
    }

    @Test
    void a_response_with_only_an_empty_cookie_header_behaves_like_no_cookies() {
        Response response = given().get("/empty-cookie");

        assertThat(response.getDetailedCookies().exist()).isFalse();
        assertThat(response.cookies()).isEmpty();
        assertThatThrownBy(() -> response.then().cookie("missing", "value"))
                .isInstanceOf(AssertionError.class)
                .hasMessageContaining("missing");
        assertThat(response.asString()).isEqualTo("ok");
    }

    @Test
    void response_with_expectations_has_buffered_body() {
        Response response = given().expect().body("s", equalTo("åäö")).when().get("/json");

        assertThat(((RestAssuredResponseImpl) response).getHasExpectations()).isTrue();
        assertThat(((RestAssuredResponseImpl) response).getContent()).isEqualTo("{\"s\":\"åäö\"}".getBytes(StandardCharsets.UTF_8));
        assertThat(response.asString()).isEqualTo("{\"s\":\"åäö\"}");
        assertThat(response.asByteArray()).isEqualTo("{\"s\":\"åäö\"}".getBytes(StandardCharsets.UTF_8));
        assertThat(response.<String>path("s")).isEqualTo("åäö");
    }

    @Test
    void path_evaluates_the_path_for_an_html_response() {
        Response response = given().get("/html");

        assertThat(response.<String>path("html.body.p")).isEqualTo("x");
        assertThat(response.htmlPath().getString("html.body.p")).isEqualTo("x");
        String extracted = given().get("/html").then().extract().path("html.body.p");
        assertThat(extracted).isEqualTo("x");
    }

    @Test
    void cloned_response_keeps_body_and_timing() {
        Response response = given().filter(new TimingFilter()).get("/json");
        response.asString();

        Response clone = new ResponseBuilder().clone(response).build();

        assertThat(clone.asString()).isEqualTo("{\"s\":\"åäö\"}");
        assertThat(clone.time()).isEqualTo(response.time());
        assertThat(clone.sessionId()).isEqualTo("abc");
    }

    @Test
    void cloned_response_with_body_expectations_and_a_stream_body_can_be_read_as_byte_array() {
        Response response = given().expect().body("s", equalTo("\u00e5\u00e4\u00f6")).when().get("/json");
        byte[] newBody = "{\"s\":\"x\"}".getBytes(StandardCharsets.UTF_8);

        Response clone = new ResponseBuilder().clone(response).setBody(new ByteArrayInputStream(newBody)).build();

        assertThat(clone.asByteArray()).isEqualTo(newBody);
        assertThat(clone.asString()).isEqualTo("{\"s\":\"x\"}");
    }

    @Test
    void built_response_without_headers_or_cookies_returns_null_for_header_and_session_id() {
        Response response = new ResponseBuilder().setStatusCode(200).setBody("x").build();

        assertThat(response.header("a")).isNull();
        assertThat(response.getHeader("a")).isNull();
        assertThat(response.sessionId()).isNull();
        assertThat(response.getSessionId()).isNull();
    }

    @Test
    void built_response_gets_the_session_id_from_the_default_session_id_cookie() {
        Response response = new ResponseBuilder().setStatusCode(200).setBody("x")
                .setCookies(new Cookies(new Cookie.Builder("JSESSIONID", "abc").build())).build();

        assertThat(response.sessionId()).isEqualTo("abc");
    }

    private static void send(HttpExchange exchange, String contentType, String body) throws IOException {
        exchange.getRequestBody().readAllBytes();
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", contentType);
        exchange.sendResponseHeaders(200, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
        exchange.close();
    }
}
