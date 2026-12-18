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

package io.restassured.module.mockmvc;

import io.restassured.module.mockmvc.http.SecuredController;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.User;

import java.util.Collections;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.equalTo;

/**
 * A security context that the test sets itself, as Spring Security's <code>@WithMockUser</code> does, is not touched by a request without auth (issue 1617)
 */
public class SecurityContextSetByTestTest {

    @AfterEach public void
    clear_security_context() {
        SecurityContextHolder.clearContext();
    }

    @Test public void
    security_context_set_by_the_test_is_kept_between_requests_without_auth() {
        Authentication authentication = authenticationFor("authorized_user");
        SecurityContextHolder.getContext().setAuthentication(authentication);

        RestAssuredMockMvc.given().
                standaloneSetup(new SecuredController()).
                param("name", "Johan").
        when().
                get("/springSecurityGreeting").
        then().
                statusCode(200).
                body("content", equalTo("Hello, Johan!"));

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isSameAs(authentication);

        RestAssuredMockMvc.given().
                standaloneSetup(new SecuredController()).
                param("name", "Johan").
        when().
                get("/springSecurityGreeting").
        then().
                statusCode(200).
                body("content", equalTo("Hello, Johan!"));

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isSameAs(authentication);
    }

    @Test public void
    security_context_set_by_the_test_is_kept_after_failed_request_without_auth() {
        Authentication authentication = authenticationFor("authorized_user2");
        SecurityContextHolder.getContext().setAuthentication(authentication);

        assertThatThrownBy(() -> {
            RestAssuredMockMvc.given().
                    standaloneSetup(new SecuredController()).
                    param("name", "Johan").
            when().
                    get("/springSecurityGreeting");
        })
        .isInstanceOf(Exception.class)
        .hasMessageContaining("Not authorized");

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isSameAs(authentication);
    }

    @Test public void
    security_context_set_by_the_test_is_kept_after_request_with_java_security_principal() {
        Authentication authentication = authenticationFor("authorized_user");
        SecurityContextHolder.getContext().setAuthentication(authentication);

        RestAssuredMockMvc.given().
                standaloneSetup(new SecuredController()).
                auth().principal(() -> "authorized_user").
                param("name", "Johan").
        when().
                get("/principalGreeting").
        then().
                statusCode(200).
                body("content", equalTo("Hello, Johan!"));

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isSameAs(authentication);
    }

    @Test public void
    security_context_is_still_cleared_after_request_with_auth() {
        RestAssuredMockMvc.given().
                standaloneSetup(new SecuredController()).
                auth().principal(new User("authorized_user", "password", Collections.<GrantedAuthority>emptyList())).
                param("name", "Johan").
        when().
                get("/springSecurityGreeting").
        then().
                statusCode(200).
                body("content", equalTo("Hello, Johan!"));

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test public void
    security_context_is_still_cleared_after_failed_request_with_auth() {
        assertThatThrownBy(() -> {
            RestAssuredMockMvc.given().
                    standaloneSetup(new SecuredController()).
                    auth().principal(new User("authorized_user2", "password", Collections.<GrantedAuthority>emptyList())).
                    param("name", "Johan").
            when().
                    get("/springSecurityGreeting");
        })
        .isInstanceOf(Exception.class)
        .hasMessageContaining("Not authorized");

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test public void
    security_context_set_by_the_test_is_still_cleared_after_request_with_auth() {
        SecurityContextHolder.getContext().setAuthentication(authenticationFor("authorized_user2"));

        RestAssuredMockMvc.given().
                standaloneSetup(new SecuredController()).
                auth().principal(new User("authorized_user", "password", Collections.<GrantedAuthority>emptyList())).
                param("name", "Johan").
        when().
                get("/springSecurityGreeting").
        then().
                statusCode(200).
                body("content", equalTo("Hello, Johan!"));

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    private static Authentication authenticationFor(String username) {
        return new TestingAuthenticationToken(new User(username, "password", Collections.<GrantedAuthority>emptyList()), "");
    }
}
