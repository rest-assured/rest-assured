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

package io.restassured.itest.java.wire;

import io.restassured.filter.cookie.CookieFilter;
import io.restassured.filter.session.SessionFilter;
import io.restassured.response.Response;
import org.junit.jupiter.api.Test;

import java.util.List;

import static io.restassured.RestAssured.given;
import static io.restassured.config.HttpClientConfig.httpClientConfig;
import static io.restassured.config.RestAssuredConfig.config;
import static org.assertj.core.api.Assertions.assertThat;

public class WireCookieRedirectITest extends WireTest {
    @Test
    void cookie_filter_keeps_each_redirect_cookie_for_the_next_hop_and_a_separate_request() {
        CookieFilter filter = new CookieFilter();
        server.respond("/start", Responder.redirect(302, "/second").withHeader("Set-Cookie", "first=1; Path=/"));
        server.respond("/second", Responder.redirect(302, "/end").withHeader("Set-Cookie", "second=2; Path=/"));
        server.respond("/end", Responder.ok().withHeader("Set-Cookie", "last=3; Path=/"));

        Response response = given().filter(filter).get(server.url("/start"));
        response.then().statusCode(200).cookie("last", "3");
        given().filter(filter).get(server.url("/again")).then().statusCode(200);

        List<RecordedRequest> requests = server.requests();
        assertThat(requests).hasSize(4);
        assertThat(requests.get(0).headers("Cookie")).isEmpty();
        assertThat(requests.get(1).headers("Cookie")).containsExactly("first=1");
        assertThat(requests.get(2).headers("Cookie")).containsExactly("first=1; second=2");
        assertThat(requests.get(3).headers("Cookie")).containsExactly("first=1; last=3; second=2");
        // A response still describes only the last hop, not the accumulated cookie jar.
        assertThat(response.getCookies()).containsOnlyKeys("last");
        assertThat(filter.getCookies().asList()).extracting(c -> c.getName()).containsExactly("first", "last", "second");
    }

    @Test
    void session_filter_keeps_an_intermediate_session_during_form_authentication() {
        SessionFilter filter = new SessionFilter();
        server.respond("/login", Responder.redirect(303, "/handshake").withHeader("Set-Cookie", "JSESSIONID=session; Path=/"));
        server.respond("/handshake", Responder.redirect(302, "/logged-in").withHeader("Set-Cookie", "oauth=token; Path=/"));

        given().config(config().httpClient(httpClientConfig().keepResponseCookies(true)))
                .auth().form("user", "password", new io.restassured.authentication.FormAuthConfig("/login", "user", "password"))
                .filter(filter).get(server.url("/protected")).then().statusCode(200);
        given().filter(filter).get(server.url("/again")).then().statusCode(200);

        assertThat(server.requests()).hasSize(5);
        assertThat(server.requests().get(1).headers("Cookie")).containsExactly("JSESSIONID=session");
        assertThat(server.requests().get(3).headers("Cookie")).containsExactly("JSESSIONID=session");
        assertThat(server.lastRequest().headers("Cookie")).containsExactly("JSESSIONID=session");
        assertThat(filter.getSessionId()).isEqualTo("session");
    }
}
