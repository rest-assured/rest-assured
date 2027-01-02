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

package io.restassured.specification;

import java.net.URI;

import org.junit.jupiter.api.Test;

import static io.restassured.specification.ProxySpecification.auth;
import static org.assertj.core.api.Assertions.assertThat;

public class ProxySpecificationTest {

    @Test public void
    the_with_methods_keep_the_user_name_and_password() {
        ProxySpecification proxy = auth("admin", "secret").withHost("proxy").withPort(9090).withScheme("https");

        assertThat(proxy.getHost()).isEqualTo("proxy");
        assertThat(proxy.getPort()).isEqualTo(9090);
        assertThat(proxy.getScheme()).isEqualTo("https");
        assertThat(proxy.getUsername()).isEqualTo("admin");
        assertThat(proxy.getPassword()).isEqualTo("secret");
    }

    @Test public void uri_keeps_the_user_name_and_password() {
        ProxySpecification proxy = ProxySpecification.uri(URI.create("http://admin:secret@proxy:9090"));

        assertThat(proxy.getHost()).isEqualTo("proxy");
        assertThat(proxy.getPort()).isEqualTo(9090);
        assertThat(proxy.getScheme()).isEqualTo("http");
        assertThat(proxy.getUsername()).isEqualTo("admin");
        assertThat(proxy.getPassword()).isEqualTo("secret");
    }

    @Test public void uri_percent_decodes_the_user_name_and_password() {
        ProxySpecification proxy = ProxySpecification.uri(URI.create("http://user%40example.com:p%3Ass%40word@proxy:9090"));

        assertThat(proxy.getUsername()).isEqualTo("user@example.com");
        assertThat(proxy.getPassword()).isEqualTo("p:ss@word");
    }

    @Test public void uri_keeps_a_literal_plus_in_the_user_name_and_password() {
        ProxySpecification proxy = ProxySpecification.uri(URI.create("http://us+er:pa+ss@proxy"));

        assertThat(proxy.getUsername()).isEqualTo("us+er");
        assertThat(proxy.getPassword()).isEqualTo("pa+ss");
        assertThat(proxy.getPort()).isEqualTo(80);
    }

    @Test public void uri_with_only_a_user_name_has_no_password() {
        ProxySpecification proxy = ProxySpecification.uri(URI.create("http://admin@proxy:9090"));

        assertThat(proxy.getUsername()).isEqualTo("admin");
        assertThat(proxy.getPassword()).isNull();
    }

    @Test public void uri_with_an_empty_password_has_no_password() {
        ProxySpecification proxy = ProxySpecification.uri(URI.create("http://admin:@proxy:9090"));

        assertThat(proxy.getUsername()).isEqualTo("admin");
        assertThat(proxy.getPassword()).isNull();
    }

    @Test public void uri_without_user_info_has_no_user_name_or_password() {
        ProxySpecification proxy = ProxySpecification.uri(URI.create("https://proxy:8443"));

        assertThat(proxy.getHost()).isEqualTo("proxy");
        assertThat(proxy.getPort()).isEqualTo(8443);
        assertThat(proxy.getScheme()).isEqualTo("https");
        assertThat(proxy.getUsername()).isNull();
        assertThat(proxy.getPassword()).isNull();
    }
}
