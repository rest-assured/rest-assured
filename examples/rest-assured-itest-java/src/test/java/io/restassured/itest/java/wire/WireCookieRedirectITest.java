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

import io.restassured.authentication.FormAuthConfig;
import io.restassured.builder.ResponseBuilder;
import io.restassured.common.exception.TooManyRedirectsException;
import io.restassured.config.RestAssuredConfig;
import io.restassured.config.SessionConfig;
import io.restassured.filter.Filter;
import io.restassured.filter.cookie.CookieFilter;
import io.restassured.filter.session.SessionFilter;
import io.restassured.http.Cookie;
import io.restassured.response.Response;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.net.ProtocolException;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static io.restassured.RestAssured.given;
import static io.restassured.config.HttpClientConfig.httpClientConfig;
import static io.restassured.config.RedirectConfig.redirectConfig;
import static io.restassured.config.RestAssuredConfig.config;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
        assertThat(filter.getCookies().asList()).extracting(Cookie::getName).containsExactly("first", "last", "second");
    }

    @Test
    void session_filter_keeps_an_intermediate_session_during_form_authentication() {
        SessionFilter filter = new SessionFilter();
        server.respond("/login", Responder.redirect(303, "/handshake").withHeader("Set-Cookie", "JSESSIONID=session; Path=/"));
        server.respond("/handshake", Responder.redirect(302, "/logged-in").withHeader("Set-Cookie", "oauth=token; Path=/"));

        given().config(config().httpClient(httpClientConfig().keepResponseCookies(true)))
                .auth().form("user", "password", new FormAuthConfig("/login", "user", "password"))
                .filter(filter).get(server.url("/protected")).then().statusCode(200);
        given().filter(filter).get(server.url("/again")).then().statusCode(200);

        assertThat(server.requests()).hasSize(5);
        assertThat(server.requests().get(1).headers("Cookie")).containsExactly("JSESSIONID=session");
        assertThat(server.requests().get(3).headers("Cookie")).containsExactly("JSESSIONID=session");
        assertThat(server.lastRequest().headers("Cookie")).containsExactly("JSESSIONID=session");
        assertThat(filter.getSessionId()).isEqualTo("session");
    }

    @Override
    protected WireServer startServer() throws Exception {
        return WireServer.startWithTls("localhost_valid_cert_server.p12", "test1234", "PKCS12");
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void redirect_cookies_replace_and_delete_previous_values_even_with_client_retention(boolean keep) {
        CookieFilter filter = new CookieFilter();
        RestAssuredConfig config = config().httpClient(httpClientConfig().keepResponseCookies(keep).reuseHttpClientInstance());
        server.respond("/seed", Responder.ok().withHeader("Set-Cookie", "a=old; Path=/").withHeader("Set-Cookie", "deleted=1; Path=/"));
        server.respond("/start", Responder.redirect(302, "/second")
                .withHeader("Set-Cookie", "a=new; Path=/").withHeader("Set-Cookie", "deleted=; Path=/; Max-Age=0"));
        server.respond("/second", Responder.redirect(302, "/end").withHeader("Set-Cookie", "a=final; Path=/")
                .withHeader("Set-Cookie", "expired=1; Path=/; Expires=Wed, 21 Oct 2015 07:28:00 GMT"));

        given().config(config).filter(filter).get(server.url("/seed")).asString();
        given().config(config).filter(filter).get(server.url("/start")).asString();
        given().config(config).filter(filter).get(server.url("/again")).asString();

        assertThat(server.requests().get(1).headers("Cookie")).containsExactly("a=old; deleted=1");
        assertThat(server.requests().get(2).headers("Cookie")).containsExactly("a=new");
        assertThat(server.requests().get(3).headers("Cookie")).containsExactly("a=final");
        assertThat(server.lastRequest().headers("Cookie")).containsExactly("a=final");
        assertThat(filter.getCookies().asList()).extracting(Cookie::getName).containsExactly("a");
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void redirect_cookies_with_equal_names_keep_the_filters_explicit_cookie_policy(boolean multiple) {
        CookieFilter filter = new CookieFilter(multiple);
        server.respond("/start", Responder.redirect(302, "/x/second").withHeader("Set-Cookie", "a=root; Path=/"));
        server.respond("/x/second", Responder.redirect(302, "/x/end").withHeader("Set-Cookie", "a=x; Path=/x"));

        given().filter(filter).cookie("a", "explicit").get(server.url("/start")).then().statusCode(200);
        given().filter(filter).get(server.url("/x/again")).then().statusCode(200);

        assertThat(server.requests().get(1).headers("Cookie")).containsExactly(multiple ? "a=explicit; a=root" : "a=explicit");
        assertThat(server.requests().get(2).headers("Cookie")).containsExactly(multiple ? "a=explicit; a=root; a=x" : "a=explicit");
        assertThat(server.lastRequest().headers("Cookie")).containsExactly(multiple ? "a=root; a=x" : "a=root");
    }

    @Test
    void each_hop_matches_the_path_again_including_cookies_injected_before_the_exchange() {
        CookieFilter filter = new CookieFilter().addCookie(new Cookie.Builder("seed", "1").setDomain("localhost").setPath("/x").build());
        server.respond("/x/start", Responder.redirect(302, "/other/second").withHeader("Set-Cookie", "x=1"));
        server.respond("/other/second", Responder.redirect(302, "/x/end").withHeader("Set-Cookie", "other=1"));

        given().filter(filter).get(server.url("/x/start")).then().statusCode(200);
        given().filter(filter).get(server.url("/other/again")).then().statusCode(200);

        assertThat(server.requests().get(0).headers("Cookie")).containsExactly("seed=1");
        assertThat(server.requests().get(1).headers("Cookie")).isEmpty();
        assertThat(server.requests().get(2).headers("Cookie")).containsExactly("seed=1; x=1");
        assertThat(server.lastRequest().headers("Cookie")).containsExactly("other=1");
        assertThat(filter.getCookies().get("x").getPath()).isEqualTo("/x");
        assertThat(filter.getCookies().get("other").getPath()).isEqualTo("/other");
    }

    @Test
    void cookies_from_both_hosts_are_stored_with_the_host_that_set_them_but_sensitive_headers_stay_stripped() {
        CookieFilter filter = new CookieFilter();
        server.respond("/start", Responder.redirect(302, server.url("127.0.0.1", "/second")).withHeader("Set-Cookie", "local=1; Path=/"));
        server.respond("/second", Responder.redirect(302, server.url("127.0.0.1", "/end")).withHeader("Set-Cookie", "remote=2; Path=/"));

        given().filter(filter).header("Authorization", "Bearer secret").get(server.url("/start")).then().statusCode(200);
        given().filter(filter).get(server.url("/again")).then().statusCode(200);
        given().filter(filter).get(server.url("127.0.0.1", "/again")).then().statusCode(200);

        assertThat(server.requests().get(1).headers("Cookie")).isEmpty();
        assertThat(server.requests().get(2).headers("Cookie")).isEmpty();
        assertThat(server.requests().get(1).headers("Authorization")).isEmpty();
        assertThat(server.requests().get(2).headers("Authorization")).isEmpty();
        assertThat(server.requests().get(3).headers("Cookie")).containsExactly("local=1");
        assertThat(server.lastRequest().headers("Cookie")).containsExactly("remote=2");
    }

    @Test
    void matching_is_still_scoped_when_cross_origin_stripping_is_explicitly_disabled() {
        CookieFilter filter = new CookieFilter();
        server.respond("/start", Responder.redirect(302, server.url("127.0.0.1", "/second")).withHeader("Set-Cookie", "local=1; Path=/"));
        server.respond("/second", Responder.redirect(302, server.url("127.0.0.1", "/end")).withHeader("Set-Cookie", "remote=2; Path=/"));

        given().config(config().redirect(redirectConfig().stripSensitiveHeadersOnCrossHostRedirect(false)))
                .filter(filter).get(server.url("/start")).then().statusCode(200);

        assertThat(server.requests().get(1).headers("Cookie")).isEmpty();
        assertThat(server.requests().get(2).headers("Cookie")).containsExactly("remote=2");
    }

    @Test
    void a_secure_cookie_is_not_sent_on_an_https_to_http_redirect_or_a_later_http_request() {
        CookieFilter filter = new CookieFilter();
        server.respond("/start", Responder.redirect(302, "/second").withHeader("Set-Cookie", "secure=1; Secure; Path=/"));
        server.respond("/second", Responder.redirect(302, server.url("/end")));

        given().trustStore("localhost_valid_cert_truststore.p12", "test1234").filter(filter)
                .get(server.httpsUrl("localhost", "/start")).then().statusCode(200);
        given().filter(filter).get(server.url("/again")).then().statusCode(200);

        assertThat(server.requests().get(1).headers("Cookie")).containsExactly("secure=1");
        assertThat(server.requests().get(2).headers("Cookie")).isEmpty();
        assertThat(server.lastRequest().headers("Cookie")).isEmpty();
        assertThat(filter.getCookies().get("secure").isSecured()).isTrue();
    }

    @Test
    void a_redirect_to_another_port_keeps_cookies_scoped_to_the_host_but_doesnt_send_sensitive_headers() throws Exception {
        try (WireServer other = WireServer.start()) {
            CookieFilter filter = new CookieFilter();
            server.respond("/start", Responder.redirect(302, other.url("/second")).withHeader("Set-Cookie", "a=1; Path=/"));
            other.respond("/second", Responder.ok().withHeader("Set-Cookie", "b=2; Path=/"));

            given().filter(filter).get(server.url("/start")).then().statusCode(200);
            given().filter(filter).get(server.url("/again")).then().statusCode(200);

            assertThat(other.onlyRequest().headers("Cookie")).isEmpty();
            assertThat(server.lastRequest().headers("Cookie")).containsExactly("a=1; b=2");
        }
    }

    @Test
    void disabled_redirects_store_the_visible_response_and_independent_filters_stay_empty() {
        CookieFilter filter = new CookieFilter();
        server.respond("/start", Responder.redirect(302, "/end").withHeader("Set-Cookie", "a=1; Path=/"));

        given().filter(filter).redirects().follow(false).get(server.url("/start")).then().statusCode(302).cookie("a", "1");
        given().filter(filter).get(server.url("/again")).then().statusCode(200);
        given().filter(new CookieFilter()).get(server.url("/independent")).then().statusCode(200);

        assertThat(server.requests()).hasSize(3);
        assertThat(server.requests().get(1).headers("Cookie")).containsExactly("a=1");
        assertThat(server.lastRequest().headers("Cookie")).isEmpty();
    }

    @Test
    void redirect_limits_and_loops_keep_their_exceptions_and_the_same_client_can_send_again() {
        RestAssuredConfig config = config().httpClient(httpClientConfig().reuseHttpClientInstance());
        CookieFilter filter = new CookieFilter();
        server.respond("/start", Responder.redirect(302, "/loop").withHeader("Set-Cookie", "a=1; Path=/"));
        server.respond("/loop", Responder.redirect(302, "/loop"));

        assertThatThrownBy(() -> given().config(config).filter(filter).redirects().max(0).get(server.url("/start")))
                .isInstanceOf(TooManyRedirectsException.class);
        assertThatThrownBy(() -> given().config(config).filter(filter).get(server.url("/loop")))
                .isInstanceOf(ProtocolException.class);
        given().config(config).filter(filter).get(server.url("/again")).then().statusCode(200);

        assertThat(server.lastRequest().headers("Cookie")).containsExactly("a=1");
    }

    @Test
    void user_filters_run_once_for_the_whole_redirect_chain_and_still_see_initial_filter_cookies() {
        CookieFilter filter = new CookieFilter().addCookie(new Cookie.Builder("a", "1").setDomain("localhost").build());
        AtomicInteger calls = new AtomicInteger();
        server.respond("/start", Responder.redirect(302, "/second"));
        server.respond("/second", Responder.redirect(302, "/end"));

        given().filter(filter).filter((request, response, ctx) -> {
            calls.incrementAndGet();
            assertThat(request.getCookies().getValue("a")).isEqualTo("1");
            return ctx.next(request, response);
        }).get(server.url("/start")).then().statusCode(200);

        assertThat(calls.get()).isEqualTo(1);
        assertThat(server.requests()).hasSize(3);
    }

    @Test
    void session_filter_uses_the_configured_name_and_observes_replacement() {
        SessionFilter filter = new SessionFilter();
        RestAssuredConfig config = config().sessionConfig(SessionConfig.sessionConfig().sessionIdName("SID"));
        server.respond("/start", Responder.redirect(302, "/second").withHeader("Set-Cookie", "SID=first; Path=/"));
        server.respond("/second", Responder.redirect(302, "/end").withHeader("Set-Cookie", "SID=last; Path=/"));

        given().config(config).filter(filter).get(server.url("/start")).then().statusCode(200);
        given().config(config).filter(filter).get(server.url("/again")).then().statusCode(200);

        assertThat(server.requests().get(1).headers("Cookie")).containsExactly("SID=first");
        assertThat(server.requests().get(2).headers("Cookie")).containsExactly("SID=last");
        assertThat(server.lastRequest().headers("Cookie")).containsExactly("SID=last");
        assertThat(filter.getSessionId()).isEqualTo("last");
    }

    @Test
    void a_later_filter_can_remove_an_initial_cookie_without_the_exchange_reintroducing_it() {
        CookieFilter filter = new CookieFilter().addCookie(new Cookie.Builder("a", "old").setDomain("localhost").build());
        server.respond("/start", Responder.redirect(302, "/second"));
        server.respond("/second", Responder.redirect(302, "/end").withHeader("Set-Cookie", "a=new; Path=/"));

        given().filter(filter).filter((request, response, ctx) -> {
            request.removeCookie("a");
            return ctx.next(request, response);
        }).get(server.url("/start")).then().statusCode(200);

        assertThat(server.requests().get(0).headers("Cookie")).isEmpty();
        assertThat(server.requests().get(1).headers("Cookie")).isEmpty();
        assertThat(server.requests().get(2).headers("Cookie")).containsExactly("a=new");
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void session_and_cookie_filters_do_not_duplicate_cookies_when_retention_is_enabled(boolean sessionFirst) {
        CookieFilter cookies = new CookieFilter();
        SessionFilter session = new SessionFilter();
        server.respond("/start", Responder.redirect(302, "/end")
                .withHeader("Set-Cookie", "JSESSIONID=1; Path=/").withHeader("Set-Cookie", "extra=2; Path=/"));
        Filter first = sessionFirst ? session : cookies;
        Filter second = sessionFirst ? cookies : session;
        RestAssuredConfig config = config().httpClient(httpClientConfig().keepResponseCookies(true).reuseHttpClientInstance());

        given().config(config).filter(first).filter(second).get(server.url("/start")).asString();
        given().config(config).filter(first).filter(second).get(server.url("/again")).asString();

        assertThat(server.requests().get(1).headers("Cookie")).containsExactly("JSESSIONID=1; extra=2");
        assertThat(server.lastRequest().headers("Cookie")).containsExactly("JSESSIONID=1; extra=2");
        assertThat(session.getSessionId()).isEqualTo("1");
    }

    @Test
    void session_filter_still_sends_the_session_id_from_a_redirect_to_every_later_request() {
        SessionFilter filter = new SessionFilter();
        server.respond("/x/start", Responder.redirect(302, "/x/end").withHeader("Set-Cookie", "JSESSIONID=1; Path=/x"));

        given().filter(filter).get(server.url("/x/start")).then().statusCode(200);
        given().filter(filter).get(server.url("/elsewhere")).then().statusCode(200);
        given().trustStore("localhost_valid_cert_truststore.p12", "test1234").filter(filter)
                .get(server.httpsUrl("127.0.0.1", "/x/again")).then().statusCode(200);

        assertThat(server.requests().get(1).headers("Cookie")).containsExactly("JSESSIONID=1");
        assertThat(server.requests().get(2).headers("Cookie")).containsExactly("JSESSIONID=1");
        assertThat(server.lastRequest().headers("Cookie")).containsExactly("JSESSIONID=1");
    }

    @Test
    void a_cookie_filter_doesnt_stop_the_http_client_from_sending_the_cookies_it_kept() {
        RestAssuredConfig config = config().httpClient(httpClientConfig().keepResponseCookies(true).reuseHttpClientInstance());
        server.respond("/set", Responder.ok().withHeader("Set-Cookie", "kept=1; Path=/"));

        given().config(config).get(server.url("/set")).then().statusCode(200);
        given().config(config).filter(new CookieFilter()).get(server.url("/again")).then().statusCode(200);

        assertThat(server.lastRequest().headers("Cookie")).containsExactly("kept=1");
    }

    @Test
    void session_filter_sends_a_session_id_that_a_redirect_replaces_on_the_next_hop() {
        SessionFilter filter = new SessionFilter();
        server.respond("/start", Responder.ok().withHeader("Set-Cookie", "JSESSIONID=old; Path=/"));
        server.respond("/login", Responder.redirect(302, "/home").withHeader("Set-Cookie", "JSESSIONID=new; Path=/"));

        given().filter(filter).get(server.url("/start")).then().statusCode(200);
        given().filter(filter).get(server.url("/login")).then().statusCode(200);

        assertThat(server.requests().get(1).headers("Cookie")).containsExactly("JSESSIONID=old");
        assertThat(server.requests().get(2).headers("Cookie")).containsExactly("JSESSIONID=new");
        assertThat(filter.getSessionId()).isEqualTo("new");
    }

    @Test
    void cookie_filter_keeps_cookies_from_an_answered_authentication_challenge() {
        CookieFilter filter = new CookieFilter();
        server.respond("/auth", (request, response) -> {
            if (request.hasHeader("Authorization")) {
                Responder.ok().respond(request, response);
            } else {
                Responder.text(401, "challenge").withHeader("WWW-Authenticate", "Basic realm=\"test\"")
                        .withHeader("Set-Cookie", "challenge=1; Path=/").respond(request, response);
            }
        });

        given().filter(filter).auth().basic("user", "password").get(server.url("/auth")).then().statusCode(200);
        given().filter(filter).get(server.url("/again")).then().statusCode(200);

        assertThat(server.requests()).hasSize(3);
        assertThat(server.requests().get(1).headers("Cookie")).containsExactly("challenge=1");
        assertThat(server.lastRequest().headers("Cookie")).containsExactly("challenge=1");
    }

    @Test
    void a_later_filter_can_still_replace_the_final_responses_cookie_before_it_is_stored() {
        CookieFilter filter = new CookieFilter();
        server.respond("/start", Responder.redirect(302, "/end").withHeader("Set-Cookie", "intermediate=1; Path=/"));
        server.respond("/end", Responder.ok().withHeader("Set-Cookie", "network=1; Path=/"));

        given().filter(filter).filter((request, response, ctx) -> new ResponseBuilder()
                .setStatusCode(ctx.next(request, response).statusCode()).setHeader("Set-Cookie", "custom=1; Path=/").build())
                .get(server.url("/start")).then().statusCode(200).cookie("custom", "1");
        given().filter(filter).get(server.url("/again")).then().statusCode(200);

        assertThat(server.lastRequest().headers("Cookie")).containsExactly("custom=1; intermediate=1");
        assertThat(filter.getCookies().asList()).extracting(Cookie::getName).containsExactly("custom", "intermediate");
    }

    @Test
    void explicit_cookie_names_keep_their_case_insensitive_priority_on_every_hop() {
        CookieFilter filter = new CookieFilter();
        server.respond("/start", Responder.redirect(302, "/end").withHeader("Set-Cookie", "Name=stored; Path=/"));

        given().filter(filter).cookie("name", "explicit").get(server.url("/start")).then().statusCode(200);

        assertThat(server.requests().get(0).headers("Cookie")).containsExactly("name=explicit");
        assertThat(server.lastRequest().headers("Cookie")).containsExactly("name=explicit");
        assertThat(filter.getCookies().getValue("Name")).isEqualTo("stored");
    }

    @Test
    void session_names_remain_case_insensitive_and_use_the_configured_spelling() {
        SessionFilter filter = new SessionFilter();
        server.respond("/start", Responder.redirect(302, "/second").withHeader("Set-Cookie", "jsessionid=first; Path=/"));
        server.respond("/second", Responder.redirect(302, "/end").withHeader("Set-Cookie", "JSESSIONID=last; Path=/"));

        given().filter(filter).get(server.url("/start")).then().statusCode(200);
        given().filter(filter).get(server.url("/again")).then().statusCode(200);

        assertThat(server.requests().get(1).headers("Cookie")).containsExactly("JSESSIONID=first");
        assertThat(server.requests().get(2).headers("Cookie")).containsExactly("JSESSIONID=last");
        assertThat(server.lastRequest().headers("Cookie")).containsExactly("JSESSIONID=last");
        assertThat(filter.getSessionId()).isEqualTo("last");
    }

    @Test
    void form_login_passes_its_redirect_cookies_to_the_original_cookie_filter() {
        CookieFilter filter = new CookieFilter();
        server.respond("/login", Responder.redirect(303, "/second").withHeader("Set-Cookie", "first=1; Path=/"));
        server.respond("/second", Responder.redirect(302, "/end").withHeader("Set-Cookie", "second=2; Path=/"));
        server.respond("/protected", (request, response) -> {
            boolean authenticated = request.headers("Cookie").contains("first=1; second=2");
            Responder.text(authenticated ? 200 : 401, authenticated ? "authenticated" : "missing cookies").respond(request, response);
        });

        given().auth().form("user", "password", new FormAuthConfig("/login", "user", "password"))
                .filter(filter).get(server.url("/protected")).then().statusCode(200);
        given().filter(filter).get(server.url("/again")).then().statusCode(200);

        assertThat(server.requests()).hasSize(5);
        assertThat(server.requests().get(1).headers("Cookie")).containsExactly("first=1");
        assertThat(server.requests().get(2).headers("Cookie")).containsExactly("first=1; second=2");
        assertThat(server.lastRequest().headers("Cookie")).containsExactly("first=1; second=2");
    }
}
