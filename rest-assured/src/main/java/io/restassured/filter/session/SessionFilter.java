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
import io.restassured.filter.FilterContext;
import io.restassured.http.Cookie;
import io.restassured.internal.RestAssuredResponseImpl;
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
import java.util.Date;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import static org.apache.commons.lang3.StringUtils.isNotBlank;

/**
 * A session filter can be used record the session id returned from the server as well as automatically apply this session id in subsequent requests.
 * Session cookies from HTTP responses, including redirects, retain their host, path, Secure and expiry attributes.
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

    private record Session(String id, StoredCookie cookie) {
    }

    private final AtomicReference<Session> session = new AtomicReference<>();
    private final CookieStore cookieStore = new CookieStore();
    private final Rfc6265CookieSpec cookieSpec = new Rfc6265CookieSpec();

    public Response filter(FilterableRequestSpecification requestSpec, FilterableResponseSpecification responseSpec, FilterContext ctx) {
        String name = requestSpec.getConfig().getSessionConfig().sessionIdName();
        CookieOrigin origin = CookieOrigin.of(URI.create(requestSpec.getURI()));
        Session current = session.get();
        if (current != null && current.cookie() == null) {
            // storeSessionIdFromResponse also accepts synthetic responses without a URI. Such an id has the
            // legacy unscoped behavior until the caller supplies the URI of the next request.
            StoredCookie seed = cookieSpec.parse(name + "=" + current.id() + "; Path=/", origin);
            if (seed != null) {
                cookieStore.add(seed);
                session.compareAndSet(current, new Session(current.id(), seed));
            }
        }
        Map<Cookie, StoredCookie> added = new IdentityHashMap<>();
        if (!requestHasSessionIdDefined(requestSpec)) {
            for (StoredCookie cookie : cookieStore.match(cookieSpec, origin)) {
                if (cookie.getName().equals(name)) {
                    Cookie applied = new Cookie.Builder(name, cookie.getValue()).build();
                    requestSpec.cookie(applied);
                    added.put(applied, cookie);
                    break;
                }
            }
        }

        FilterCookies.Source source = new FilterCookies.Source(cookieStore, sessionCookieSpec(name), false, Set.of(name), this::recordSession);
        FilterCookies.register(ctx, source, added);
        try {
            final Response response = ctx.next(requestSpec, responseSpec);
            storeSessionIdFromResponse(response);
            return response;
        } finally {
            FilterCookies.unregister(ctx, source);
        }
    }

    public Response storeSessionIdFromResponse(Response response) {
        if (response instanceof RestAssuredResponseImpl actual && actual.getEffectiveUri() != null) {
            String name = String.valueOf(actual.getSessionIdName());
            CookieOrigin origin = CookieOrigin.of(actual.getEffectiveUri());
            CookieSpec spec = sessionCookieSpec(name);
            for (String header : response.getHeaders().getValues("Set-Cookie")) {
                StoredCookie cookie = spec.parse(header, origin);
                if (cookie != null && cookie.getName().equals(name)) {
                    cookieStore.add(cookie);
                    recordSession(cookie);
                }
            }
        } else {
            final String id = response.sessionId();
            if (isNotBlank(id)) {
                cookieStore.clear();
                session.set(new Session(id, null));
            }
        }
        return response;
    }

    private CookieSpec sessionCookieSpec(String name) {
        return (header, origin) -> {
            int equals = header.indexOf('=');
            // SessionFilter has always read the configured session name without regard to case, and sent it
            // with the spelling from SessionConfig. Normalize it before parsing so replacements have one identity.
            if (equals < 0 || !header.substring(0, equals).trim().equalsIgnoreCase(name)) {
                return null;
            }
            return cookieSpec.parse(name + header.substring(equals), origin);
        };
    }

    private void recordSession(StoredCookie cookie) {
        if (cookie.isExpired(new Date())) {
            session.set(null);
        } else if (isNotBlank(cookie.getValue())) {
            session.set(new Session(cookie.getValue(), cookie));
        }
    }

    private boolean requestHasSessionIdDefined(FilterableRequestSpecification requestSpec) {
        return requestSpec.getCookies().hasCookieWithName(requestSpec.getConfig().getSessionConfig().sessionIdName());
    }

    /**
     * @return The last received session id, or null if it has expired or been deleted.
     */
    public String getSessionId() {
        Session current = session.get();
        if (current != null && current.cookie() != null && current.cookie().isExpired(new Date())) {
            session.compareAndSet(current, null);
            return null;
        }
        return current == null ? null : current.id();
    }

    /**
     * @return <code>true</code> if a session id has been returned from the server and caught by the filter, <code>false</code> otherwise.
     */
    public boolean hasSessionId() {
        return isNotBlank(getSessionId());
    }
}
