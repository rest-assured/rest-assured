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

package io.restassured.internal.http.cookie;

import io.restassured.common.spi.http.HttpHeader;
import io.restassured.common.spi.http.HttpResponse;
import io.restassured.filter.FilterContext;
import io.restassured.http.Cookie;
import io.restassured.http.Cookies;

import java.net.URI;
import java.util.ArrayList;
import java.util.Collections;
import java.util.TreeSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Connects the cookie filters that ran for one request to its exchange. Filters still see the initial request's
 * cookies, but the exchange matches the stored cookies again for each hop, after storing the previous response.
 * Nothing here is shared between requests; the stores belong to the filters that registered them.
 */
public final class FilterCookies {
    private static final String CONTEXT_KEY = FilterCookies.class.getName();
    private final List<Source> sources = new ArrayList<>();
    private final Map<Cookie, Source> injected = new IdentityHashMap<>();
    private Set<String> explicitNames = Set.of();
    // The names of the cookies that the filters sent during this exchange
    private final Set<String> handled = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);

    public static void register(FilterContext ctx, Source source, Map<Cookie, StoredCookie> added) {
        FilterCookies cookies = ctx.getValue(CONTEXT_KEY);
        if (cookies == null) {
            cookies = new FilterCookies();
            ctx.setValue(CONTEXT_KEY, cookies);
        }
        cookies.sources.add(source);
        source.injected.putAll(added);
        for (Cookie cookie : added.keySet()) {
            cookies.injected.put(cookie, source);
        }
    }

    public static void unregister(FilterContext ctx, Source source) {
        FilterCookies cookies = ctx.getValue(CONTEXT_KEY);
        if (cookies != null) {
            cookies.sources.remove(source);
            if (cookies.sources.isEmpty()) {
                ctx.setValue(CONTEXT_KEY, null);
            }
        }
    }

    public static FilterCookies from(Map<String, Object> properties) {
        return properties == null ? null : (FilterCookies) properties.get(CONTEXT_KEY);
    }

    /** Keeps explicitly supplied cookies in the template; filter contributions are matched for each hop instead. */
    public List<Cookie> explicitCookies(Cookies cookies) {
        List<Cookie> explicit = new ArrayList<>();
        Set<String> names = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        Set<Cookie> present = Collections.newSetFromMap(new IdentityHashMap<>());
        present.addAll(cookies.asList());
        injected.forEach((cookie, source) -> {
            if (!present.contains(cookie)) {
                source.suppressed.add(source.injected.get(cookie));
            }
        });
        for (Cookie cookie : cookies) {
            if (!injected.containsKey(cookie)) {
                explicit.add(cookie);
                names.add(cookie.getName());
            }
        }
        explicitNames = names;
        return explicit;
    }

    public void addTo(List<HttpHeader> headers, URI uri) {
        Set<String> names = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        names.addAll(explicitNames);
        List<String> pairs = new ArrayList<>();
        for (Source source : sources) {
            for (StoredCookie cookie : source.store.match(source.spec, CookieOrigin.of(uri))) {
                if (source.suppressed.contains(cookie) || source.names != null && !source.names.contains(cookie.getName())) {
                    continue;
                }
                boolean alreadyDefined = !names.add(cookie.getName());
                if (source.multiple || !alreadyDefined) {
                    handled.add(cookie.getName());
                    pairs.add(cookie.getName() + "=" + (cookie.getValue() == null ? "" : cookie.getValue()));
                }
            }
        }
        if (pairs.isEmpty()) {
            return;
        }
        // Request headers precede the filter's cookies, as when CookieFilter adds them to the specification.
        List<String> values = new ArrayList<>();
        headers.removeIf(header -> {
            if (header.name().equalsIgnoreCase("Cookie")) {
                values.add(header.value());
                return true;
            }
            return false;
        });
        values.addAll(pairs);
        headers.add(new HttpHeader("Cookie", String.join("; ", values)));
    }

    /**
     * @return Whether the cookie filters handle the cookies with the name: a filter sent one during this exchange, or
     * has stored one, also if it has been deleted since. The cookies that the HTTP client keeps then don't send it a
     * second time, or again after a filter has stored its deletion.
     */
    public boolean handles(String name) {
        return handled.contains(name) || sources.stream().anyMatch(source -> source.store.hasHadCookieNamed(name));
    }

    /** Stores an intermediate response before it is closed. Filters store the final response as usual. */
    public void store(HttpResponse response, URI uri) {
        CookieOrigin origin = CookieOrigin.of(uri);
        for (Source source : sources) {
            for (HttpHeader header : response.headers()) {
                if (header.name().equalsIgnoreCase("Set-Cookie")) {
                    StoredCookie cookie = source.spec.parse(header.value(), origin);
                    if (cookie != null && (source.names == null || source.names.contains(cookie.getName()))) {
                        source.store.add(cookie);
                        source.onStored.accept(cookie);
                    }
                }
            }
        }
    }

    public static final class Source {
        private final CookieStore store;
        private final CookieSpec spec;
        private final boolean multiple;
        private final Set<String> names;
        private final Consumer<StoredCookie> onStored;
        private final Map<Cookie, StoredCookie> injected = new IdentityHashMap<>();
        private final Set<StoredCookie> suppressed = Collections.newSetFromMap(new IdentityHashMap<>());

        public Source(CookieStore store, CookieSpec spec, boolean multiple) {
            this(store, spec, multiple, null, cookie -> {});
        }

        public Source(CookieStore store, CookieSpec spec, boolean multiple, Set<String> names, Consumer<StoredCookie> onStored) {
            this.store = store;
            this.spec = spec;
            this.multiple = multiple;
            this.names = names;
            this.onStored = onStored;
        }
    }
}
