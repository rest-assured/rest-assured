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

package io.restassured.filter.session;

import io.restassured.filter.Filter;
import io.restassured.config.SessionConfig;
import io.restassured.filter.FilterContext;
import io.restassured.http.Cookie;
import io.restassured.internal.http.cookie.CookieOrigin;
import io.restassured.internal.http.cookie.CookieSpec;
import io.restassured.internal.http.cookie.CookieStore;
import io.restassured.internal.http.cookie.FilterCookies;
import io.restassured.internal.http.cookie.Rfc6265CookieSpec;
import io.restassured.internal.http.cookie.StoredCookie;
import io.restassured.response.Response;
import io.restassured.specification.FilterableRequestSpecification;
import io.restassured.specification.FilterableResponseSpecification;

import java.net.URI;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import static org.apache.commons.lang3.StringUtils.isNotBlank;

/**
 * A session filter can be used record the session id returned from the server as well as automatically apply this session id in subsequent requests.
 * It also records a session id that a followed redirect response sets, and sends it on the following hops of that redirect chain.
 * For example:
 * <pre>
 * SessionFilter sessionFilter = new SessionFilter();
 *
 * given().
 *         auth().form("John", "Doe").
 *         filter(sessionFilter).
 * expect().
 *          statusCode(200).
 * when().
 *        get("/x");
 *
 * given().
 *         filter(sessionFilter). // Reuse the same session filter instance to automatically apply the session id from the previous response
 * expect().
 *          statusCode(200).
 * when().
 *        get("/y");
 * </pre>
 */
public class SessionFilter implements Filter {

    private final AtomicReference<String> sessionId = new AtomicReference<String>();
    private final Rfc6265CookieSpec cookieSpec = new Rfc6265CookieSpec();

    public Response filter(FilterableRequestSpecification requestSpec, FilterableResponseSpecification responseSpec, FilterContext ctx) {
        String name = requestSpec.getConfig() == null ? SessionConfig.DEFAULT_SESSION_ID_NAME : requestSpec.getConfig().getSessionConfig().sessionIdName();
        // The session cookie of this request, which the exchange sends on each hop of a redirect, replaced by the
        // session cookie of a redirect response
        CookieStore store = new CookieStore();
        Map<Cookie, StoredCookie> added = new IdentityHashMap<>();
        String id = sessionId.get();
        if (id != null && !requestSpec.getCookies().hasCookieWithName(name)) {
            StoredCookie stored = cookieSpec.parse(name + "=" + id + "; Path=/", CookieOrigin.of(URI.create(requestSpec.getURI())));
            Cookie applied = new Cookie.Builder(name, id).build();
            requestSpec.cookie(applied);
            if (stored != null) {
                store.add(stored);
                added.put(applied, stored);
            }
        }

        FilterCookies.Source source = new FilterCookies.Source(store, sessionCookieSpec(name), false, Set.of(name), this::storeSessionIdFromRedirect);
        FilterCookies.register(ctx, source, added);
        try {
            final Response response = ctx.next(requestSpec, responseSpec);
            storeSessionIdFromResponse(response);
            return response;
        } finally {
            FilterCookies.unregister(ctx, source);
        }
    }

    // Reads the session cookie regardless of the case of its name, as response.sessionId() does, and gives it the
    // name from SessionConfig, which the session id is sent with
    private CookieSpec sessionCookieSpec(String name) {
        return (header, origin) -> {
            int equals = header.indexOf('=');
            if (equals < 0 || !header.substring(0, equals).trim().equalsIgnoreCase(name)) {
                return null;
            }
            return cookieSpec.parse(name + header.substring(equals), origin);
        };
    }

    private void storeSessionIdFromRedirect(StoredCookie cookie) {
        if (isNotBlank(cookie.getValue())) {
            sessionId.set(cookie.getValue());
        }
    }

    public Response storeSessionIdFromResponse(Response response) {
        final String sessionIdInResponse = response.sessionId();

        if (isNotBlank(sessionIdInResponse)) {
            sessionId.set(sessionIdInResponse);
        }
        return response;
    }


    /**
     * @return The last received session id.
     */
    public String getSessionId() {
        return sessionId.get();
    }

    /**
     * @return <code>true</code> if a session id has been returned from the server and caught by the filter, <code>false</code> otherwise.
     */
    public boolean hasSessionId() {
        return isNotBlank(sessionId.get());
    }
}
