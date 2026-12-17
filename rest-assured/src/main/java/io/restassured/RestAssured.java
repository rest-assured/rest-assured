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

package io.restassured;

import io.restassured.authentication.*;
import io.restassured.builder.RequestSpecBuilder;
import io.restassured.builder.ResponseSpecBuilder;
import io.restassured.config.LogConfig;
import io.restassured.config.RestAssuredConfig;
import io.restassured.config.SSLConfig;
import io.restassured.config.SessionConfig;
import io.restassured.filter.Filter;
import io.restassured.filter.log.LogDetail;
import io.restassured.http.Method;
import io.restassured.internal.client.ClientDefaults;
import io.restassured.internal.client.ResponseDefaults;
import io.restassured.internal.support.CommonVersionCheck;
import io.restassured.internal.*;
import io.restassured.internal.common.assertion.AssertParameter;
import io.restassured.internal.http.auth.CertificateAuthenticationContext;
import io.restassured.internal.http.client.ClientSettingsFactory;
import io.restassured.internal.http.client.HttpClientInstances;
import io.restassured.matcher.RestAssuredMatchers;
import io.restassured.parsing.Parser;
import io.restassured.path.json.JsonPath;
import io.restassured.path.xml.XmlPath;
import io.restassured.response.Response;
import io.restassured.specification.*;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.Validate;

import java.io.File;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.security.KeyStore;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import static io.restassured.specification.ProxySpecification.host;

/**
 * REST Assured is a Java DSL for simplifying testing of REST based services built on top of
 * <a href="https://github.com/jgritman/httpbuilder">HTTP Builder</a>.
 * It supports POST, GET, PUT, DELETE, HEAD, PATCH, OPTIONS and QUERY
 * requests and to verify the response of these requests. Usage examples:
 * <ol>
 * <li>
 * Assume that the GET request (to <tt>http://localhost:8080/lotto</tt>) returns JSON as:
 * <pre>
 * {
 * "lotto":{
 *   "lottoId":5,
 *   "winning-numbers":[2,45,34,23,7,5,3],
 *   "winners":[{
 *     "winnerId":23,
 *     "numbers":[2,45,34,23,3,5]
 *   },{
 *     "winnerId":54,
 *     "numbers":[52,3,12,11,18,22]
 *   }]
 *  }
 * }
 * </pre>
 * <p/>
 * REST assured can then help you to easily make the GET request and verify the response. E.g. if you want to verify
 * that <tt>lottoId</tt> is equal to 5 you can do like this:
 * <p/>
 * <pre>
 * get("/lotto").then().assertThat().body("lotto.lottoId", equalTo(5));
 * </pre>
 * <p/>
 * or perhaps you want to check that the winnerId's are 23 and 54:
 * <pre>
 * get("/lotto").then().assertThat().body("lotto.winners.winnerId", hasItems(23, 54));
 * </pre>
 * </li>
 * <li>
 * XML can be verified in a similar way. Imagine that a POST request to <tt>http://localhost:8080/greetXML<tt>  returns:
 * <pre>
 * &lt;greeting&gt;
 *     &lt;firstName&gt;{params("firstName")}&lt;/firstName&gt;
 *     &lt;lastName&gt;{params("lastName")}&lt;/lastName&gt;
 *   &lt;/greeting&gt;
 * </pre>
 * <p/>
 * i.e. it sends back a greeting based on the <tt>firstName</tt> and <tt>lastName</tt> parameter sent in the request.
 * You can easily perform and verify e.g. the <tt>firstName</tt> with REST assured:
 * <pre>
 * with().parameters("firstName", "John", "lastName", "Doe").when().post("/greetXML").then().assertThat().body("greeting.firstName", equalTo("John"));
 * </pre>
 * <p/>
 * If you want to verify both <tt>firstName</tt> and <tt>lastName</tt> you may do like this:
 * <pre>
 * with().parameters("firstName", "John", "lastName", "Doe").when().post("/greetXML").then().assertThat().body("greeting.firstName", equalTo("John")).and().body("greeting.lastName", equalTo("Doe"));
 * </pre>
 * <p/>
 * or a little shorter:
 * <pre>
 * with().parameters("firstName", "John", "lastName", "Doe").when().post("/greetXML").then().assertThat().body("greeting.firstName", equalTo("John"), "greeting.lastName", equalTo("Doe"));
 * </pre>
 * </li>
 * <li>
 * You can also verify XML responses using x-path. For example:
 * <pre>
 * given().parameters("firstName", "John", "lastName", "Doe").when().post("/greetXML").then().assertThat().body(hasXPath("/greeting/firstName", containsString("Jo")));
 * </pre>
 * or
 * <pre>
 * with().parameters("firstName", "John", "lastName", "Doe").post("/greetXML").then().body(hasXPath("/greeting/firstName[text()='John']"));
 * </pre>
 * </li>
 * <li>
 * XML response bodies can also be verified against an XML Schema (XSD) or DTD. <br>XSD example:
 * <pre>
 * get("/carRecords").then().assertThat().body(matchesXsd(xsd));
 * </pre>
 * DTD example:
 * <pre>
 * get("/videos").then().assertThat().body(matchesDtd(dtd));
 * </pre>
 * <code>matchesXsd</code> and <code>matchesDtd</code> are Hamcrest matchers which you can import from {@link RestAssuredMatchers}.
 * </li>
 * <li>
 * Besides specifying request parameters you can also specify headers, cookies, body and content type.<br>
 * <ul>
 * <li>
 * Cookie:
 * <pre>
 * given().cookie("username", "John").when().get("/cookie").then().assertThat().body(equalTo("username"));
 * </pre>
 * </li>
 * <li>
 * Headers:
 * <pre>
 * given().header("MyHeader", "Something").and(). ..
 * given().headers("MyHeader", "Something", "MyOtherHeader", "SomethingElse").and(). ..
 * </pre>
 * </li>
 * <li>
 * Content Type:
 * <pre>
 * given().contentType(ContentType.TEXT). ..
 * </pre>
 * </li>
 * <li>
 * Body:
 * <pre>
 * given().request().body("some body"). .. // E.g. for POST, PUT, PATCH and QUERY requests
 * given().request().body(new byte[]{42}). .. // Works for POST
 * </pre>
 * </li>
 * </ul>
 * </li>
 * <li>
 * You can also verify status code, status line, cookies, headers, content type and body.
 * <ul>
 * <li>
 * Cookie:
 * <pre>
 * expect().cookie("cookieName", "cookieValue"). ..
 * expect().cookies("cookieName1", "cookieValue1", "cookieName2", "cookieValue2"). ..
 * expect().cookies("cookieName1", "cookieValue1", "cookieName2", containsString("Value2")). ..
 * </pre>
 * </li>
 * <li>
 * Status:
 * <pre>
 * get("/x").then().assertThat().statusCode(200). ..
 * get("/x").then().assertThat().statusLine("something"). ..
 * get("/x").then().assertThat().statusLine(containsString("some")). ..
 * </pre>
 * </li>
 * <li>
 * Headers:
 * <pre>
 * get("/x").then().assertThat().header("headerName", "headerValue"). ..
 * get("/x").then().assertThat().headers("headerName1", "headerValue1", "headerName2", "headerValue2"). ..
 * get("/x").then().assertThat().headers("headerName1", "headerValue1", "headerName2", containsString("Value2")). ..
 * </pre>
 * </li>
 * <li>
 * Content-Type:
 * <pre>
 * get("/x").then().assertThat().contentType(ContentType.JSON). ..
 * </pre>
 * </li>
 * <li>
 * REST Assured also supports mapping a request body and response body to and from a Java object using Jackson, Gson or JAXB. Usage example:
 * <pre>
 * Greeting greeting = get("/greeting").as(Greeting.class);
 * </pre>
 * <pre>
 * Greeting greeting = new Greeting();
 * greeting.setFirstName("John");
 * greeting.setLastName("Doe");
 *
 * given().body(greeting).when().post("/greeting");
 * </pre>
 * See the javadoc for the body method for more details.
 * </li>
 * <li>
 * Full body/content matching:
 * <pre>
 * get("/x").then().assertThat().body(equalsTo("something")). ..
 * get("/x").then().assertThat().content(equalsTo("something")). .. // Same as above
 * </pre>
 * </li>
 * </ul>
 * </li>
 * <li>
 * REST assured also supports some authentication schemes, for example basic authentication:
 * <pre>
 * given().auth().basic("username", "password").when().get("/secured/hello").then().statusCode(200);
 * </pre>
 * Other supported schemes are OAuth and certificate authentication.
 * </li>
 * <li>
 * By default REST assured assumes host localhost and port 8080 when doing a request. If you want a different port you can do:
 * <pre>
 * given().port(80). ..
 * </pre>
 * or simply:
 * <pre>
 * .. when().get("http://myhost.org:80/doSomething");
 * </pre>
 * </li>
 * <li>
 * Parameters can also be set directly on the url:
 * <pre>
 * ..when().get("/name?firstName=John&lastName=Doe");
 * </pre>
 * </li>
 * <li>
 * You can use the {@link XmlPath} or {@link JsonPath} to
 * easily parse XML or JSON data from a response.
 * <ol>
 * <li>XML example:
 * <pre>
 *            String xml = post("/greetXML?firstName=John&lastName=Doe").andReturn().asString();
 *            // Now use XmlPath to get the first and last name
 *            String firstName = with(xml).get("greeting.firstName");
 *            String lastName = with(xml).get("greeting.lastName");
 *
 *            // or a bit more efficiently:
 *            XmlPath xmlPath = new XmlPath(xml).setRootPath("greeting");
 *            String firstName = xmlPath.get("firstName");
 *            String lastName = xmlPath.get("lastName");
 *        </pre>
 * </li>
 * <li>JSON example:
 * <pre>
 *            String json = get("/lotto").asString();
 *            // Now use JsonPath to get data out of the JSON body
 *            int lottoId = with(json).getInt("lotto.lottoId);
 *            List<Integer> winnerIds = with(json).get("lotto.winners.winnerId");
 *
 *            // or a bit more efficiently:
 *            JsonPath jsonPath = new JsonPath(json).setRootPath("lotto");
 *            int lottoId = jsonPath.getInt("lottoId");
 *            List<Integer> winnerIds = jsonPath.get("winners.winnerId");
 *        </pre>
 * </li>
 * </ol>
 * </li>
 * <li>
 * REST Assured providers predefined parsers for e.g. HTML, XML and JSON. But you can parse other kinds of content by registering a predefined parser for unsupported content-types by using:
 * <pre>
 * RestAssured.registerParser(&lt;content-type&gt;, &lt;parser&gt;);
 * </pre>
 * E.g. to register that content-type <code>'application/custom'</code> should be parsed using the XML parser do:
 * <pre>
 * RestAssured.registerParser("application/custom", Parser.XML);
 * </pre>
 * You can also unregister a parser using:
 * <pre>
 * RestAssured.unregisterParser("application/custom");
 * </pre>
 * If can also specify a default parser for all content-types that do not match a pre-defined or registered parser. This is also useful if the response doesn't contain a content-type at all:
 * <pre>
 * RestAssured.defaultParser = Parser.JSON;
 * </pre>
 * </li>
 * <li>If you need to re-use a specification in multiple tests or multiple requests you can use the {@link ResponseSpecBuilder}
 * and {@link RequestSpecBuilder} like this:
 * <pre>
 * RequestSpecification requestSpec = new RequestSpecBuilder().addParameter("parameter1", "value1").build();
 * ResponseSpecification responseSpec = new ResponseSpecBuilder().expectStatusCode(200).build();
 *
 * given().
 *         spec(requestSpec).
 * when().
 *        get("/something");
 * then().
 *         spec(responseSpec).
 *         body("x.y.z", equalTo("something"));
 * </pre>
 * </li>
 * <li>You can also create filters and add to the request specification. A filter allows you to inspect and alter a request before it's actually committed and also inspect and alter the
 * response before it's returned to the expectations. You can regard it as an "around advice" in AOP terms. Filters can be used to implement custom authentication schemes, session management, logging etc. E.g.
 * <pre>
 * given().filter(ResponseLoggingFilter.logResponseIfStatusCodeIs(302)). ..
 * </pre>
 * will log/print the response body to after each request.
 * </li>
 * <li>
 * You can also change the default base URI, base path, port, authentication scheme, root path and filters for all subsequent requests:
 * <pre>
 * RestAssured.baseURI = "http://myhost.org";
 * RestAssured.port = 80;
 * RestAssured.basePath = "/resource";
 * RestAssured.authentication = basic("username", "password");
 * RestAssured.rootPath = "store.book";
 * </pre>
 * This means that a request like e.g. <code>get("/hello")</code> goes to: <tt>http://myhost.org:8080/resource/hello</tt>
 * which basic authentication credentials "username" and "password". See {@link #rootPath} for more info about setting the root paths, {@link #filters(java.util.List)} for setting
 * default filters<br>
 * You can reset to the standard baseURI (localhost), basePath (empty), standard port (8080), default authentication scheme (none), default parser (none) and default root path (empty string) using:
 * <pre>
 * RestAssured.reset();
 * </pre>
 * </li>
 * </ol>
 * <h2>Thread safety</h2>
 * <p>
 * The static fields and methods of this class (such as {@link #baseURI}, {@link #port}, {@link #config},
 * {@link #filters(java.util.List)} and {@link #registerParser(String, Parser)}) are settings shared by all threads.
 * When tests run in parallel:
 * <ul>
 * <li>Set the static settings once, before the tests start running in parallel (for example in a <code>@BeforeAll</code>
 * method), and don't change them while requests are being made. Calling {@link #given()} from many threads at once
 * is safe, and each call takes a copy of the settings.</li>
 * <li>When tests that run in parallel need different settings, bind a {@link RestAssuredClient} with the settings of
 * each test to its thread with {@link #useClient(RestAssuredClient)} in a <code>@BeforeEach</code> method, and call
 * {@link #resetClient()} in an <code>@AfterEach</code> method. The tests then use <code>given()</code> as usual:
 * <pre>
 * &#64;BeforeEach void useOwnPort() { RestAssured.useClient(RestAssuredClient.builder().port(port).build()); }
 * &#64;AfterEach void unbindClient() { RestAssured.resetClient(); }
 * </pre>
 * {@link #reset()} unbinds the client too, but it also resets the static settings for all threads, which tests that run
 * at the same time may use.</li>
 * <li>To use a client for one request, name it with {@link #given(RestAssuredClient)}, for example to call a second
 * service. A value for one request can also be set on the request, for example <code>given().port(8081)</code>.</li>
 * <li>A client bound with <code>useClient(..)</code> is used by the requests of the thread that bound it only. A request
 * on another thread, for example in a condition that Awaitility polls on a thread of its own, uses the static settings
 * unless it names the client with <code>given(client)</code>, or Awaitility polls with <code>pollInSameThread()</code>.</li>
 * <li>A client can't be changed once it's built, so it's safe to share one between threads and tests.</li>
 * <li>A request specification can be sent from many threads at once, but don't change one from several threads at
 * once; start a new one with {@link #given()} in each thread.</li>
 * <li>Filters added with {@link #filters(java.util.List)}, and the filters of a client, are used by all their requests
 * and must be thread safe.</li>
 * </ul>
 * <p>
 * In order to use REST assured effectively it's recommended to statically import
 * methods from the following classes:
 * <ul>
 * <li>io.restassured.RestAssured.*</li>
 * <li>io.restassured.matcher.RestAssuredMatchers.*</li>
 * <li>org.hamcrest.Matchers.*</li>
 * </ul>
 * </p>
 */
public class RestAssured {

    static {
        // First, so that an older rest-assured-common gives a message instead of a NoClassDefFoundError
        CommonVersionCheck.verify();
    }

    private static final String SSL = "SSL";
    // Guards changes to the default filters and RESPONSE_PARSER_REGISTRAR. Both are copy-on-write, so given() can copy
    // them from any thread without taking this lock.
    private static final Object DEFAULTS_LOCK = new Object();
    // Never modified after it's assigned (registerParser assigns a modified copy). ResponseSpecBuilder reads it reflectively.
    private static volatile ResponseParserRegistrar RESPONSE_PARSER_REGISTRAR = new ResponseParserRegistrar();
    // The static API: a client that reads the static fields at each call
    private static final RestAssuredClient DEFAULT = new RestAssuredClient(RestAssured::staticDefaults, ResponseDefaults::ofStaticFields);
    // The client of useClient(..). Not inheritable: a thread of a pool, such as a ForkJoinPool worker that JUnit runs
    // tests on, would inherit the client of another test.
    private static final ThreadLocal<RestAssuredClient> BOUND_CLIENT = new ThreadLocal<>();

    public static final String DEFAULT_URI = "http://localhost";
    public static final String DEFAULT_BODY_ROOT_PATH = "";
    public static final int DEFAULT_PORT = 8080;
    public static final int UNDEFINED_PORT = -1;
    public static final String DEFAULT_PATH = "";
    public static final AuthenticationScheme DEFAULT_AUTH = new NoAuthScheme();
    public static final boolean DEFAULT_URL_ENCODING_ENABLED = true;
    public static final String DEFAULT_SESSION_ID_VALUE = null;

    /**
     * The base URI that's used by REST assured when making requests if a non-fully qualified URI is used in the request.
     * Default value is {@value #DEFAULT_URI}.
     */
    public static volatile String baseURI = DEFAULT_URI;

    /**
     * The port that's used by REST assured when it's left out of the specified URI when making a request.
     * Default port will evaluate to {@value #DEFAULT_PORT}.
     */
    public static volatile int port = UNDEFINED_PORT;

    /**
     * A base path that's added to the {@link #baseURI} by REST assured when making requests. E.g. let's say that
     * the {@link #baseURI} is <code>http://localhost</code> and <code>basePath</code> is <code>/resource</code>
     * then
     * <p/>
     * <pre>
     * ..when().get("/something");
     * </pre>
     * <p/>
     * will make a request to <code>http://localhost/resource</code>.
     * Default <code>basePath</code> value is empty.
     */
    public static volatile String basePath = DEFAULT_PATH;

    /**
     * Specifies if Rest Assured should url encode the URL automatically. Usually this is a recommended but in some cases
     * e.g. the query parameters are already be encoded before you provide them to Rest Assured then it's useful to disable
     * URL encoding. For example:
     * <pre>
     * RestAssured.baseURI = "https://jira.atlassian.com";
     * RestAssured.port = 443;
     * RestAssured.urlEncodingEnabled = false; // Because "query" is already url encoded
     * String query = "project%20=%20BAM%20AND%20issuetype%20=%20Bug";
     * String response = get("/rest/api/2.0.alpha1/search?jql={q}",query).andReturn().asString();
     * ...
     * </pre>
     * The <code>query</code> is already url encoded so you need to disable Rest Assureds url encoding to prevent double encoding.
     */
    public static volatile boolean urlEncodingEnabled = DEFAULT_URL_ENCODING_ENABLED;

    /**
     * Set an authentication scheme that should be used for each request. By default no authentication is used.
     * If you have specified an authentication scheme and wish to override it for a single request then
     * you can do this using:
     * <p/>
     * <pre>
     *     given().auth().none()..
     * </pre>
     */
    public static volatile AuthenticationScheme authentication = DEFAULT_AUTH;

    /**
     * Define a configuration for e.g. redirection settings and http client parameters (default is <code>new RestAssuredConfig()</code>). E.g.
     * <pre>
     * RestAssured.config = config().redirect(redirectConfig().followRedirects(true).and().maxRedirects(0));
     * </pre>
     * <p/>
     * <code>config()</code> can be statically imported from {@link RestAssuredConfig}.
     * <p/>
     * </pre>
     */
    public static volatile RestAssuredConfig config = new RestAssuredConfig();

    /**
     * Set the default root path of the response body so that you don't need to write the entire path for each expectation.
     * E.g. instead of writing:
     * <p/>
     * <pre>
     * get(..).then().assertThat().
     *          body("x.y.firstName", is(..)).
     *          body("x.y.lastName", is(..)).
     *          body("x.y.age", is(..)).
     *          body("x.y.gender", is(..));
     * </pre>
     * <p/>
     * you can use a root and do:
     * <pre>
     * RestAssured.rootPath = "x.y";
     * get(..).then().assertThat().
     *          body("firstName", is(..)).
     *          body("lastName", is(..)).
     *          body("age", is(..)).
     *          body("gender", is(..)).
     * </pre>
     */
    public static volatile String rootPath = DEFAULT_BODY_ROOT_PATH;

    /**
     * Specify a default request specification that will be sent with each request. E,g.
     * <pre>
     * RestAssured.requestSpecification = new RequestSpecBuilder().addParameter("parameter1", "value1").build();
     * </pre>
     * <p/>
     * means that for each request by Rest Assured "parameter1" will be equal to "value1".
     */
    public static volatile RequestSpecification requestSpecification = null;

    /**
     * Specify a default parser. This parser will be used if the response content-type
     * doesn't match any pre-registered or custom registered parsers. Also useful if the response
     * doesn't contain a content-type at all.
     */
    public static volatile Parser defaultParser = null;

    /**
     * Specify a default response specification that will be sent with each request. E,g.
     * <pre>
     * RestAssured.responseSpecification = new ResponseSpecBuilder().expectStatusCode(200).build();
     * </pre>
     * <p/>
     * means that for each response Rest Assured will assert that the status code is equal to 200.
     */
    public static volatile ResponseSpecification responseSpecification = null;

    /**
     * Set the default session id value that'll be used for each request. This value will be set in the {@link SessionConfig} so it'll
     * override the session id value previously defined there (if any). If you need to change the sessionId cookie name you need to configure and supply the {@link SessionConfig} to
     * <code>RestAssured.config</code>.
     */
    public static volatile String sessionId = DEFAULT_SESSION_ID_VALUE;

    /**
     * Specify a default proxy that REST Assured will use for all requests (unless overridden by individual tests). For example:
     * <p/>
     * <pre>
     * RestAssured.proxy = host("127.0.0.1").withPort(8888);
     * </pre>
     * where <code>host</code> is statically imported from {@link ProxySpecification#host(String)}.
     *
     * @see #proxy(String)
     * @see #proxy(String, int)
     * @see #proxy(String, int, String)
     * @see #proxy(java.net.URI)
     * @see #proxy(ProxySpecification)
     */
    public static volatile ProxySpecification proxy = null;

    private static volatile List<Filter> filters = new CopyOnWriteArrayList<>();


    /**
     * Add default filters that will be applied to each request.
     *
     * @param filters The filter list
     */
    public static void filters(List<Filter> filters) {
        Validate.notNull(filters, "Filter list cannot be null");
        synchronized (DEFAULTS_LOCK) {
            RestAssured.filters.addAll(filters);
        }
    }

    /**
     * Add default filters to apply to each request.
     *
     * @param filter            The filter to add
     * @param additionalFilters An optional array of additional filters to add
     */
    public static void filters(Filter filter, Filter... additionalFilters) {
        Validate.notNull(filter, "Filter cannot be null");
        filters(asFilterList(filter, additionalFilters));
    }

    /**
     * Sets the default filters to apply to each request.
     *
     * @param filters The filter list
     */
    public static void replaceFiltersWith(List<Filter> filters) {
        Validate.notNull(filters, "Filter list cannot be null");
        synchronized (DEFAULTS_LOCK) {
            // Swap in a new list so that given() sees either the old or the new filters, never an empty list in between
            RestAssured.filters = new CopyOnWriteArrayList<>(filters);
        }
    }

    /**
     * Sets the default filters to apply to each request.
     *
     * @param filter            The filter to set
     * @param additionalFilters An optional array of additional filters to set
     */
    public static void replaceFiltersWith(Filter filter, Filter... additionalFilters) {
        Validate.notNull(filter, "Filter cannot be null");
        replaceFiltersWith(asFilterList(filter, additionalFilters));
    }

    private static List<Filter> asFilterList(Filter filter, Filter... additionalFilters) {
        List<Filter> list = new ArrayList<>();
        list.add(filter);
        if (additionalFilters != null) {
            Collections.addAll(list, additionalFilters);
        }
        return list;
    }

    /**
     * @return The current default filters (read-only)
     */
    public static List<Filter> filters() {
        return Collections.unmodifiableList(filters);
    }

    /**
     * Start building the response part of the test io.restassured.specification. E.g.
     * <p/>
     * <pre>
     * expect().body("lotto.lottoId", equalTo(5)).when().get("/lotto");
     * </pre>
     * <p/>
     * will expect that the response body for the GET request to "/lotto" should
     * contain JSON or XML which has a lottoId equal to 5.
     *
     * @return A response io.restassured.specification.
     */
    public static ResponseSpecification expect() {
        return current().testSpecification().getResponseSpecification();
    }

    /**
     * Start building the request part of the test io.restassured.specification. E.g.
     * <p/>
     * <pre>
     * with().parameters("firstName", "John", "lastName", "Doe").when().post("/greetXML").then().assertThat().body("greeting.firstName", equalTo("John"));
     * </pre>
     * <p/>
     * will send a POST request to "/greetXML" with request parameters <tt>firstName=John</tt> and <tt>lastName=Doe</tt> and
     * expect that the response body containing JSON or XML firstName equal to John.
     * <p/>
     * The only difference between {@link #with()} and {@link #given()} is syntactical.
     *
     * @return A request specification.
     */
    public static RequestSpecification with() {
        return given();
    }

    /**
     * Create a list of arguments that can be used to create parts of the path in a body/content expression.
     * This is useful in situations where you have e.g. pre-defined variables that constitutes the key. For example:
     * <pre>
     * String someSubPath = "else";
     * int index = 1;
     * when().get().then().body("something.%s[%d]", withArgs(someSubPath, index), equalTo("some value")). ..
     * </pre>
     * <p/>
     * or if you have complex root paths and don't wish to duplicate the path for small variations:
     * <pre>
     * get("/x").then().assertThat().
     *          rootPath("filters.filterConfig[%d].filterConfigGroups.find { it.name == 'Gold' }.includes").
     *          body(withArgs(0), hasItem("first")).
     *          body(withArgs(1), hasItem("second")).
     *          ..
     * </pre>
     * <p/>
     * The key and arguments follows the standard <a href="https://docs.oracle.com/javase/7/docs/api/java/util/Formatter.html#syntax">formatting syntax</a> of Java.
     *
     * @return A list of arguments.
     */
    public static List<Argument> withArgs(Object firstArgument, Object... additionalArguments) {
        Validate.notNull(firstArgument, "You need to supply at least one argument");
        final List<Argument> arguments = new LinkedList<Argument>();
        arguments.add(Argument.arg(firstArgument));
        if (additionalArguments != null && additionalArguments.length > 0) {
            for (Object additionalArgument : additionalArguments) {
                arguments.add(Argument.arg(additionalArgument));
            }
        }
        return Collections.unmodifiableList(arguments);
    }

    /**
     * Create a list of no arguments that can be used to create parts of the path in a response specification for JSON, XML or HTML validation.
     * This is useful in situations where you have e.g. pre-defined variables that constitutes the key. For example:
     * <pre>
     * get("/jsonStore").then().
     *          rootPath("store.%s", withArgs("book")).
     *          body("category.size()", equalTo(4)).
     *          appendRootPath("%s.%s", withArgs("author", "size()")).
     *          body(withNoArgs(), equalTo(4));
     *
     * @return A list of no arguments.
     */
    public static List<Argument> withNoArgs() {
        return Collections.unmodifiableList(Collections.<Argument>emptyList());
    }

    /**
     * Start building the request part of the test io.restassured.specification. E.g.
     * <p/>
     * <pre>
     * given().parameters("firstName", "John", "lastName", "Doe").when().post("/greetXML").then().body("greeting.firstName", equalTo("John"));
     * </pre>
     * <p/>
     * will send a POST request to "/greetXML" with request parameters <tt>firstName=John</tt> and <tt>lastName=Doe</tt> and
     * expect that the response body containing JSON or XML firstName equal to John.
     * <p/>
     * The only difference between {@link #with()} and {@link #given()} is syntactical.
     *
     * @return A request specification.
     */
    public static RequestSpecification given() {
        return current().testSpecification().getRequestSpecification();
    }

    /**
     * Start building the DSL expression by sending a request without any parameters or headers etc. E.g.
     * <p/>
     * <pre>
     * when().
     *        get("/x").
     * then().
     *        body("x.y.z1", equalTo("Z1")).
     *        body("x.y.z2", equalTo("Z2"));
     * </pre>
     * <p>
     * Note that if you need to add parameters, headers, cookies or other request properties use the {@link #given()} method.
     * </p>
     *
     * @return A request sender interface that let's you call resources on the server
     */
    public static RequestSender when() {
        return current().testSpecification().getRequestSpecification();
    }

    /**
     * When you have long specifications it can be better to split up the definition of response and request specifications in multiple lines.
     * You can then pass the response and request specifications to this method. E.g.
     * <p/>
     * <pre>
     * RequestSpecification requestSpecification = new RequestSpecBuilder().addParam("firstName", "John").addParam("lastName", "Doe").build();
     * ResponseSpecification responseSpecification = new ResponseSpecBuilder().expectBody("greeting", equalTo("Greetings John Doe")).build();
     * given(requestSpecification, responseSpecification).get("/greet");
     * </pre>
     * <p/>
     * This will perform a GET request to "/greet" and verify it according to the <code>responseSpecification</code>.
     * <p/>
     * It's the same as <code>given().spec(requestSpecification).expect().spec(responseSpecification)</code>: the two
     * specifications are merged into the static settings, or those of the client bound to the thread with
     * {@link #useClient(RestAssuredClient)}, as they are when this method is called. So {@link #responseSpecification}
     * applies too.
     *
     * @return A test io.restassured.specification.
     */
    public static RequestSender given(RequestSpecification requestSpecification, ResponseSpecification responseSpecification) {
        TestSpecificationImpl testSpecification = current().testSpecification();
        testSpecification.getRequestSpecification().spec(requestSpecification);
        testSpecification.getResponseSpecification().spec(responseSpecification);
        return testSpecification;
    }

    /**
     * When you're only interested in supplying a predefined request specification without a response specification then you can use this method.
     * For example:
     * <p/>
     * <pre>
     * RequestSpecification requestSpecification = with().parameters("firstName", "John", "lastName", "Doe");
     * given(requestSpecification).get("/greet"). ..;
     * </pre>
     * <p/>
     * This will perform a GET request to "/greet" and without any validation (only a static response specification has been configured).
     *
     * @return A RequestSender
     */
    public static RequestSpecification given(RequestSpecification requestSpecification) {
        return given().spec(requestSpecification);
    }

    /**
     * Starts a request with the defaults of <code>client</code> instead of the static settings, or of a client bound to
     * the thread with {@link #useClient(RestAssuredClient)}. For example, to call a second service:
     * <pre>
     * RestAssuredClient orders = RestAssuredClient.builder().baseUri("http://orders").port(8081).build();
     *
     * given(orders).queryParam("status", "open").when().get("/orders").then().statusCode(200);
     * </pre>
     * Naming the client also works on another thread, for example in a condition that Awaitility polls on a thread of its
     * own, where the client bound to the test's thread doesn't apply.
     *
     * @param client The client whose defaults the request uses
     * @return A request specification
     * @see RestAssuredClient
     */
    public static RequestSpecification given(RestAssuredClient client) {
        return AssertParameter.notNull(client, RestAssuredClient.class).testSpecification().getRequestSpecification();
    }

    /**
     * Perform a GET request to a <code>path</code>. Normally the path doesn't have to be fully-qualified e.g. you don't need to
     * specify the path as <tt>http://localhost:8080/path</tt>. In this case it's enough to use <tt>/path</tt>.
     *
     * @param path       The path to send the request to.
     * @param pathParams The path parameters. E.g. if path is "/book/{hotelId}/{roomNumber}" you can do <code>get("/book/{hotelName}/{roomNumber}", "Hotels R Us", 22);</code>.
     * @return The response of the GET request.
     */
    public static Response get(String path, Object... pathParams) {
        return given().get(path, pathParams);
    }

    /**
     * Perform a GET request to a <code>path</code>. Normally the path doesn't have to be fully-qualified e.g. you don't need to
     * specify the path as <tt>http://localhost:8080/path</tt>. In this case it's enough to use <tt>/path</tt>.
     *
     * @param path       The path to send the request to.
     * @param pathParams The path parameters.
     * @return The response of the GET request.
     */
    public static Response get(String path, Map<String, ?> pathParams) {
        return given().get(path, pathParams);
    }

    /**
     * Perform a POST request to a <code>path</code>. Normally the path doesn't have to be fully-qualified e.g. you don't need to
     * specify the path as <tt>http://localhost:8080/path</tt>. In this case it's enough to use <tt>/path</tt>.
     *
     * @param path       The path to send the request to.
     * @param pathParams The path parameters. E.g. if path is "/book/{hotelId}/{roomNumber}" you can do <code>post("/book/{hotelName}/{roomNumber}", "Hotels R Us", 22);</code>.
     * @return The response of the request.
     */
    public static Response post(String path, Object... pathParams) {
        return given().post(path, pathParams);
    }

    /**
     * Perform a POST request to a <code>path</code>. Normally the path doesn't have to be fully-qualified e.g. you don't need to
     * specify the path as <tt>http://localhost:8080/path</tt>. In this case it's enough to use <tt>/path</tt>.
     *
     * @param path       The path to send the request to.
     * @param pathParams The path parameters.
     * @return The response of the request.
     */
    public static Response post(String path, Map<String, ?> pathParams) {
        return given().post(path, pathParams);
    }

    /**
     * Perform a PUT request to a <code>path</code>. Normally the path doesn't have to be fully-qualified e.g. you don't need to
     * specify the path as <tt>http://localhost:8080/path</tt>. In this case it's enough to use <tt>/path</tt>.
     *
     * @param path       The path to send the request to.
     * @param pathParams The path parameters. E.g. if path is "/book/{hotelId}/{roomNumber}" you can do <code>put("/book/{hotelName}/{roomNumber}", "Hotels R Us", 22);</code>.
     * @return The response of the request.
     */
    public static Response put(String path, Object... pathParams) {
        return given().put(path, pathParams);
    }

    /**
     * Perform a DELETE request to a <code>path</code>. Normally the path doesn't have to be fully-qualified e.g. you don't need to
     * specify the path as <tt>http://localhost:8080/path</tt>. In this case it's enough to use <tt>/path</tt>.
     *
     * @param path       The path to send the request to.
     * @param pathParams The path parameters. E.g. if path is "/book/{hotelId}/{roomNumber}" you can do <code>delete("/book/{hotelName}/{roomNumber}", "Hotels R Us", 22);</code>.
     * @return The response of the request.
     */
    public static Response delete(String path, Object... pathParams) {
        return given().delete(path, pathParams);
    }

    /**
     * Perform a DELETE request to a <code>path</code>. Normally the path doesn't have to be fully-qualified e.g. you don't need to
     * specify the path as <tt>http://localhost:8080/path</tt>. In this case it's enough to use <tt>/path</tt>.
     *
     * @param path       The path to send the request to.
     * @param pathParams The path parameters.
     * @return The response of the request.
     */
    public static Response delete(String path, Map<String, ?> pathParams) {
        return given().delete(path, pathParams);
    }

    /**
     * Perform a HEAD request to a <code>path</code>. Normally the path doesn't have to be fully-qualified e.g. you don't need to
     * specify the path as <tt>http://localhost:8080/path</tt>. In this case it's enough to use <tt>/path</tt>.
     *
     * @param path       The path to send the request to.
     * @param pathParams The path parameters. E.g. if path is "/book/{hotelId}/{roomNumber}" you can do <code>head("/book/{hotelName}/{roomNumber}", "Hotels R Us", 22);</code>.
     * @return The response of the request.
     */
    public static Response head(String path, Object... pathParams) {
        return given().head(path, pathParams);
    }

    /**
     * Perform a HEAD request to a <code>path</code>. Normally the path doesn't have to be fully-qualified e.g. you don't need to
     * specify the path as <tt>http://localhost:8080/path</tt>. In this case it's enough to use <tt>/path</tt>.
     *
     * @param path       The path to send the request to.
     * @param pathParams The path parameters.
     * @return The response of the request.
     */
    public static Response head(String path, Map<String, ?> pathParams) {
        return given().head(path, pathParams);
    }

    /**
     * Perform a PATCH request to a <code>path</code>. Normally the path doesn't have to be fully-qualified e.g. you don't need to
     * specify the path as <tt>http://localhost:8080/path</tt>. In this case it's enough to use <tt>/path</tt>.
     *
     * @param path       The path to send the request to.
     * @param pathParams The path parameters. E.g. if path is "/book/{hotelId}/{roomNumber}" you can do <code>head("/book/{hotelName}/{roomNumber}", "Hotels R Us", 22);</code>.
     * @return The response of the request.
     */
    public static Response patch(String path, Object... pathParams) {
        return given().patch(path, pathParams);
    }

    /**
     * Perform a PATCH request to a <code>path</code>. Normally the path doesn't have to be fully-qualified e.g. you don't need to
     * specify the path as <tt>http://localhost:8080/path</tt>. In this case it's enough to use <tt>/path</tt>.
     *
     * @param path       The path to send the request to.
     * @param pathParams The path parameters.
     * @return The response of the request.
     */
    public static Response patch(String path, Map<String, ?> pathParams) {
        return given().patch(path, pathParams);
    }

    /**
     * Perform a OPTIONS request to a <code>path</code>. Normally the path doesn't have to be fully-qualified e.g. you don't need to
     * specify the path as <tt>http://localhost:8080/path</tt>. In this case it's enough to use <tt>/path</tt>.
     *
     * @param path       The path to send the request to.
     * @param pathParams The path parameters. E.g. if path is "/book/{hotelId}/{roomNumber}" you can do <code>head("/book/{hotelName}/{roomNumber}", "Hotels R Us", 22);</code>.
     * @return The response of the request.
     */
    public static Response options(String path, Object... pathParams) {
        return given().options(path, pathParams);
    }

    /**
     * Perform a OPTIONS request to a <code>path</code>. Normally the path doesn't have to be fully-qualified e.g. you don't need to
     * specify the path as <tt>http://localhost:8080/path</tt>. In this case it's enough to use <tt>/path</tt>.
     *
     * @param path       The path to send the request to.
     * @param pathParams The path parameters.
     * @return The response of the request.
     */
    public static Response options(String path, Map<String, ?> pathParams) {
        return given().options(path, pathParams);
    }

    /**
     * Perform a QUERY request to a <code>path</code>. Normally the path doesn't have to be fully-qualified e.g. you don't need to
     * specify the path as <tt>http://localhost:8080/path</tt>. In this case it's enough to use <tt>/path</tt>.
     *
     * @param path       The path to send the request to.
     * @param pathParams The path parameters. E.g. if path is "/book/{hotelId}/{roomNumber}" you can do <code>query("/book/{hotelName}/{roomNumber}", "Hotels R Us", 22);</code>.
     * @return The response of the request.
     */
    public static Response query(String path, Object... pathParams) {
        return given().query(path, pathParams);
    }

    /**
     * Perform a QUERY request to a <code>path</code>. Normally the path doesn't have to be fully-qualified e.g. you don't need to
     * specify the path as <tt>http://localhost:8080/path</tt>. In this case it's enough to use <tt>/path</tt>.
     *
     * @param path       The path to send the request to.
     * @param pathParams The path parameters.
     * @return The response of the request.
     */
    public static Response query(String path, Map<String, ?> pathParams) {
        return given().query(path, pathParams);
    }

    /**
     * Perform a GET request to a <code>uri</code>.
     *
     * @param uri The uri to send the request to.
     * @return The response of the GET request.
     */
    public static Response get(URI uri) {
        return given().get(uri);
    }

    /**
     * Perform a POST request to a <code>uri</code>.
     *
     * @param uri The uri to send the request to.
     * @return The response of the request.
     */
    public static Response post(URI uri) {
        return given().post(uri);
    }

    /**
     * Perform a PUT request to a <code>uri</code>.
     *
     * @param uri The uri to send the request to.
     * @return The response of the request.
     */
    public static Response put(URI uri) {
        return given().put(uri);
    }

    /**
     * Perform a DELETE request to a <code>uri</code>.
     *
     * @param uri The uri to send the request to.
     * @return The response of the request.
     */
    public static Response delete(URI uri) {
        return given().delete(uri);
    }

    /**
     * Perform a HEAD request to a <code>uri</code>.
     *
     * @param uri The uri to send the request to.
     * @return The response of the request.
     */
    public static Response head(URI uri) {
        return given().head(uri);
    }

    /**
     * Perform a PATCH request to a <code>uri</code>.
     *
     * @param uri The uri to send the request to.
     * @return The response of the request.
     */
    public static Response patch(URI uri) {
        return given().patch(uri);
    }

    /**
     * Perform a OPTIONS request to a <code>uri</code>.
     *
     * @param uri The uri to send the request to.
     * @return The response of the request.
     */
    public static Response options(URI uri) {
        return given().options(uri);
    }

    /**
     * Perform a QUERY request to a <code>uri</code>.
     *
     * @param uri The uri to send the request to.
     * @return The response of the request.
     */
    public static Response query(URI uri) {
        return given().query(uri);
    }

    /**
     * Perform a GET request to a <code>url</code>.
     *
     * @param url The url to send the request to.
     * @return The response of the GET request.
     */
    public static Response get(URL url) {
        return given().get(url);
    }

    /**
     * Perform a POST request to a <code>url</code>.
     *
     * @param url The url to send the request to.
     * @return The response of the request.
     */
    public static Response post(URL url) {
        return given().post(url);
    }

    /**
     * Perform a PUT request to a <code>url</code>.
     *
     * @param url The url to send the request to.
     * @return The response of the request.
     */
    public static Response put(URL url) {
        return given().put(url);
    }

    /**
     * Perform a DELETE request to a <code>url</code>.
     *
     * @param url The url to send the request to.
     * @return The response of the request.
     */
    public static Response delete(URL url) {
        return given().delete(url);
    }

    /**
     * Perform a HEAD request to a <code>url</code>.
     *
     * @param url The url to send the request to.
     * @return The response of the request.
     */
    public static Response head(URL url) {
        return given().head(url);
    }

    /**
     * Perform a PATCH request to a <code>url</code>.
     *
     * @param url The url to send the request to.
     * @return The response of the request.
     */
    public static Response patch(URL url) {
        return given().patch(url);
    }

    /**
     * Perform a OPTIONS request to a <code>url</code>.
     *
     * @param url The url to send the request to.
     * @return The response of the request.
     */
    public static Response options(URL url) {
        return given().options(url);
    }

    /**
     * Perform a QUERY request to a <code>url</code>.
     *
     * @param url The url to send the request to.
     * @return The response of the request.
     */
    public static Response query(URL url) {
        return given().query(url);
    }

    /**
     * Perform a GET request to the statically configured path (by default <code>http://localhost:8080</code>).
     *
     * @return The response of the GET request.
     */
    public static Response get() {
        return given().get();
    }

    /**
     * Perform a POST request to the statically configured path (by default <code>http://localhost:8080</code>).
     *
     * @return The response of the request.
     */
    public static Response post() {
        return given().post();
    }

    /**
     * Perform a PUT request to the statically configured path (by default <code>http://localhost:8080</code>).
     *
     * @return The response of the request.
     */
    public static Response put() {
        return given().put();
    }

    /**
     * Perform a DELETE request to the statically configured path (by default <code>http://localhost:8080</code>).
     *
     * @return The response of the request.
     */
    public static Response delete() {
        return given().delete();
    }

    /**
     * Perform a HEAD request to the statically configured path (by default <code>http://localhost:8080</code>).
     *
     * @return The response of the request.
     */
    public static Response head() {
        return given().head();
    }

    /**
     * Perform a PATCH request to the statically configured path (by default <code>http://localhost:8080</code>).
     *
     * @return The response of the request.
     */
    public static Response patch() {
        return given().patch();
    }

    /**
     * Perform a OPTIONS request to the statically configured path (by default <code>http://localhost:8080</code>).
     *
     * @return The response of the request.
     */
    public static Response options() {
        return given().options();
    }

    /**
     * Perform a QUERY request to the statically configured path (by default <code>http://localhost:8080</code>).
     *
     * @return The response of the request.
     */
    public static Response query() {
        return given().query();
    }

    /**
     * Perform a request to the pre-configured path (by default <code>http://localhost:8080</code>).
     *
     * @param method The HTTP method to use
     * @return The response of the request.
     */
    public static Response request(Method method) {
        return given().request(method);
    }

    /**
     * Perform a custom HTTP request to the pre-configured path (by default <code>http://localhost:8080</code>).
     *
     * @param method The HTTP method to use
     * @return The response of the request.
     */
    public static Response request(String method) {
        return given().request(method);
    }

    /**
     * Perform a HTTP request to a <code>path</code>. Normally the path doesn't have to be fully-qualified e.g. you don't need to
     * specify the path as <tt>http://localhost:8080/path</tt>. In this case it's enough to use <tt>/path</tt>.
     *
     * @param method     The HTTP method to use
     * @param path       The path to send the request to.
     * @param pathParams The path parameters. E.g. if path is "/book/{hotelId}/{roomNumber}" you can do <code>request(Method.TRACE,"/book/{hotelName}/{roomNumber}", "Hotels R Us", 22);</code>.
     * @return The response of the request.
     */
    public static Response request(Method method, String path, Object... pathParams) {
        return given().request(method, path, pathParams);
    }

    /**
     * Perform a custom HTTP request to a <code>path</code>. Normally the path doesn't have to be fully-qualified e.g. you don't need to
     * specify the path as <tt>http://localhost:8080/path</tt>. In this case it's enough to use <tt>/path</tt>.
     *
     * @param method     The HTTP method to use
     * @param path       The path to send the request to.
     * @param pathParams The path parameters. E.g. if path is "/book/{hotelId}/{roomNumber}" you can do <code>request("method","/book/{hotelName}/{roomNumber}", "Hotels R Us", 22);</code>.
     * @return The response of the request.
     */
    public static Response request(String method, String path, Object... pathParams) {
        return given().request(method, path, pathParams);
    }

    /**
     * Perform a request to a <code>uri</code>.
     *
     * @param method The HTTP method to use
     * @param uri    The uri to send the request to.
     * @return The response of the GET request.
     */
    public static Response request(Method method, URI uri) {
        return given().request(method, uri);
    }

    /**
     * Perform a request to a <code>url</code>.
     *
     * @param method The HTTP method to use
     * @param url    The url to send the request to.
     * @return The response of the GET request.
     */
    public static Response request(Method method, URL url) {
        return given().request(method, url);
    }

    /**
     * Perform a custom HTTP request to a <code>uri</code>.
     *
     * @param method The HTTP method to use
     * @param uri    The uri to send the request to.
     * @return The response of the GET request.
     */
    public static Response request(String method, URI uri) {
        return given().request(method, uri);
    }

    /**
     * Perform a custom HTTP request to a <code>url</code>.
     *
     * @param method The HTTP method to use
     * @param url    The url to send the request to.
     * @return The response of the GET request.
     */
    public static Response request(String method, URL url) {
        return given().request(method, url);
    }

    /**
     * Create a http basic authentication scheme.
     *
     * @param userName The user name.
     * @param password The password.
     * @return The authentication scheme
     */
    public static AuthenticationScheme basic(String userName, String password) {
        final BasicAuthScheme scheme = new BasicAuthScheme();
        scheme.setUserName(userName);
        scheme.setPassword(password);
        return scheme;
    }

    /**
     * Create a NTLM authentication scheme.
     *
     * @param userName The user name.
     * @param password The password.
     * @param workstation The NTLM workstation.
     * @param domain The NTLM workstation.
     * @return The authentication scheme
     */
    public static AuthenticationScheme ntlm(String userName, String password, String workstation, String domain) {
        final NTLMAuthScheme scheme = new NTLMAuthScheme();
        scheme.setUserName(userName);
        scheme.setPassword(password);
        scheme.setWorkstation(workstation);
        scheme.setDomain(domain);
        return scheme;
    }

    /**
     * Use form authentication. Rest Assured will try to parse the response
     * login page and determine and try find the action, username and password input
     * field automatically.
     * <p>
     * Note that the request will be much faster if you also supply a form auth configuration.
     * </p>
     *
     * @param userName The user name.
     * @param password The password.
     * @return The authentication scheme
     * @see #form(String, String, FormAuthConfig)
     */
    public static AuthenticationScheme form(String userName, String password) {
        return form(userName, password, null);
    }

    /**
     * Use form authentication with the supplied configuration.
     *
     * @param userName The user name.
     * @param password The password.
     * @param config   The form authentication config
     * @return The authentication scheme
     */
    public static AuthenticationScheme form(String userName, String password, FormAuthConfig config) {
        if (userName == null) {
            throw new IllegalArgumentException("Username cannot be null");
        }
        if (password == null) {
            throw new IllegalArgumentException("Password cannot be null");
        }
        final FormAuthScheme scheme = new FormAuthScheme();
        scheme.setUserName(userName);
        scheme.setPassword(password);
        scheme.setConfig(config);
        return scheme;
    }

    /**
     * Return the http preemptive authentication specification for setting up preemptive authentication requests.
     * This means that the authentication details are sent in the request header regardless if the server challenged
     * for authentication or not.
     *
     * @return The authentication scheme
     */
    public static PreemptiveAuthProvider preemptive() {
        return new PreemptiveAuthProvider();
    }

    /**
     * Sets a certificate to be used for SSL authentication. See {@link java.lang.Class#getResource(String)}
     * for how to get a URL from a resource on the classpath.
     * <p>
     * The file at <code>certURL</code> is used both as key store and as trust store: the client certificate (and its
     * private key) in it is sent to servers that ask for one, and the server's certificate must be trusted by one of
     * the certificates in it.
     * </p>
     * <p>
     * Uses the SSL settings of the {@link SSLConfig} of the request, as they are when the request is sent: that of
     * <code>given().config(..)</code> if the request has one, else that of the client of the request (see
     * {@link RestAssuredClient}), else that of {@link #config}. A key store or trust store set there with
     * {@link SSLConfig#keyStore(java.security.KeyStore)} or {@link SSLConfig#trustStore(java.security.KeyStore)} is used
     * instead of the file for that purpose. The keys of such a key store are read with the key store password of the
     * {@link SSLConfig} ({@link SSLConfig#keyStore(String)}) if there is one, and otherwise with <code>password</code>.
     * The file is read as key store with the trust store type, unless the key store type is set. With
     * {@link SSLConfig#relaxedHTTPSValidation()}, the client certificate is still sent, and every server certificate
     * and host name is trusted.
     * </p>
     *
     * @param certURL  URL to a key store (for example a JKS or PKCS12 file) with the client certificate, also used as trust store.
     * @param password The password for the key store and its private key
     * @return The request io.restassured.specification
     */
    public static AuthenticationScheme certificate(String certURL, String password) {
        return new SSLConfigCertAuthScheme(certURL, password);
    }

    /**
     * Sets a certificate to be used for SSL authentication. See {@link Class#getResource(String)} for how to get a URL from a resource
     * on the classpath.
     * <p>
     * The file at <code>certURL</code> is used both as key store and as trust store: the client certificate (and its
     * private key) in it is sent to servers that ask for one, and the server's certificate must be trusted by one of
     * the certificates in it. A key store or trust store given with
     * {@link CertificateAuthSettings#keyStore(java.security.KeyStore)} or {@link CertificateAuthSettings#trustStore(java.security.KeyStore)}
     * is used instead of the file for that purpose. Use {@link #certificate(String, String, String, String, CertificateAuthSettings)}
     * to use different files as trust store and key store, or an empty trust store path to use the JVM's default trust store.
     * The file is read as key store with the trust store type, unless the key store type is set.
     * </p>
     *
     * @param certURL                 URL to a key store (for example a JKS or PKCS12 file) with the client certificate, also used as trust store.
     * @param password                The password for the key store and its private key
     * @param certificateAuthSettings More advanced settings for the certificate authentication
     */
    public static AuthenticationScheme certificate(String certURL, String password, CertificateAuthSettings certificateAuthSettings) {
        return certificateFromKeyStoreFile(certURL, password, password, certificateAuthSettings);
    }

    private static AuthenticationScheme certificateFromKeyStoreFile(String certURL, String password, String keyStorePassword,
                                                                    CertificateAuthSettings settings) {
        AssertParameter.notNull(settings, CertificateAuthSettings.class);
        // The file was only read as trust store before, so it's read as key store with the trust store type, unless the key
        // store type was changed from its default (the same in CertificateAuthSettings and SSLConfig)
        String keyStoreType = KeyStore.getDefaultType().equals(settings.getKeyStoreType()) ? settings.getTrustStoreType() : settings.getKeyStoreType();
        return certificate(certURL, password, certURL, keyStorePassword, settings.keyStoreType(keyStoreType));
    }

    /**
     * Sets a certificate to be used for SSL authentication. See {@link Class#getResource(String)} for how to get a URL from a resource
     * on the classpath.
     * <p/>
     *
     * @param trustStorePath          URL to a JKS trust store where the certificate is stored.
     * @param trustStorePassword      The password for the trust store
     * @param keyStorePath            URL to a JKS keystore where the certificate is stored.
     * @param keyStorePassword        The password for the keystore
     * @param certificateAuthSettings More advanced settings for the certificate authentication
     */
    public static AuthenticationScheme certificate(String trustStorePath, String trustStorePassword,
                                                   String keyStorePath, String keyStorePassword,
                                                   CertificateAuthSettings certificateAuthSettings) {
        AssertParameter.notNull(keyStorePath, "Keystore path");
        AssertParameter.notNull(keyStorePassword, "Keystore password");
        AssertParameter.notNull(trustStorePath, "Trust store path");
        AssertParameter.notNull(trustStorePassword, "Keystore password");
        AssertParameter.notNull(certificateAuthSettings, CertificateAuthSettings.class);
        final CertAuthScheme scheme = new CertAuthScheme();
        scheme.setPathToKeyStore(keyStorePath);
        scheme.setKeyStorePassword(keyStorePassword);
        scheme.setKeystoreType(certificateAuthSettings.getKeyStoreType());
        scheme.setKeyStore(certificateAuthSettings.getKeyStore());
        scheme.setTrustStore(certificateAuthSettings.getTrustStore());
        scheme.setTrustStoreType(certificateAuthSettings.getTrustStoreType());
        scheme.setPathToTrustStore(trustStorePath);
        scheme.setTrustStorePassword(trustStorePassword);
        scheme.setHostnameVerifier(certificateAuthSettings.getHostnameVerifier());
        scheme.setSslContext(certificateAuthSettings.getSSLContext());
        return scheme;
    }

    /**
     * Use http digest authentication. The credentials are only sent in answer to a Digest challenge from the server
     * (<code>WWW-Authenticate: Digest ..</code>). A server that only asks for Basic authentication doesn't get them, so
     * the password is never sent in clear text, and the request returns the server's 401 response. Use
     * {@link #basic(String, String)} to answer both Basic and Digest challenges.
     *
     * @param userName The user name.
     * @param password The password.
     * @return The authentication scheme
     */
    public static AuthenticationScheme digest(String userName, String password) {
        final DigestAuthScheme scheme = new DigestAuthScheme();
        scheme.setUserName(userName);
        scheme.setPassword(password);
        return scheme;
    }

    /**
     * Excerpt from the HttpBuilder docs:<br>
     * OAuth sign the request. Note that this currently does not wait for a WWW-Authenticate challenge before sending the the OAuth header.
     * All requests to all domains will be signed for this instance.
     * This assumes you've already generated an accessToken and secretToken for the site you're targeting.
     * REST Assured signs the request itself with HMAC-SHA1 (<a href="https://www.rfc-editor.org/rfc/rfc5849">RFC 5849</a>), so no OAuth library is needed.
     *
     * @param consumerKey
     * @param consumerSecret
     * @param accessToken
     * @param secretToken
     * @return The authentication scheme
     */
    public static AuthenticationScheme oauth(String consumerKey, String consumerSecret, String accessToken, String secretToken) {
        OAuthScheme scheme = new OAuthScheme();
        scheme.setConsumerKey(consumerKey);
        scheme.setConsumerSecret(consumerSecret);
        scheme.setAccessToken(accessToken);
        scheme.setSecretToken(secretToken);
        return scheme;
    }

    /**
     * Excerpt from the HttpBuilder docs:<br>
     * OAuth sign the request. Note that this currently does not wait for a WWW-Authenticate challenge before sending the the OAuth header.
     * All requests to all domains will be signed for this instance.
     * This assumes you've already generated an accessToken and secretToken for the site you're targeting.
     * REST Assured signs the request itself with HMAC-SHA1 (<a href="https://www.rfc-editor.org/rfc/rfc5849">RFC 5849</a>), so no OAuth library is needed.
     *
     * @param consumerKey
     * @param consumerSecret
     * @param accessToken
     * @param secretToken
     * @param signature
     * @return The authentication scheme
     */
    public static AuthenticationScheme oauth(String consumerKey, String consumerSecret, String accessToken, String secretToken, OAuthSignature signature) {
        OAuthScheme scheme = new OAuthScheme();
        scheme.setConsumerKey(consumerKey);
        scheme.setConsumerSecret(consumerSecret);
        scheme.setAccessToken(accessToken);
        scheme.setSecretToken(secretToken);
        scheme.setSignature(signature);
        return scheme;
    }

    /**
     * OAuth sign the request. Note that this currently does not wait for a WWW-Authenticate challenge before sending the the OAuth header.
     * All requests to all domains will be signed for this instance.
     *
     * @param accessToken The access token to use
     * @return The authentication scheme
     */
    public static AuthenticationScheme oauth2(String accessToken) {
        PreemptiveOAuth2HeaderScheme myScheme = new PreemptiveOAuth2HeaderScheme();
        myScheme.setAccessToken(accessToken);
        return myScheme;
    }

    /**
     * OAuth sign the request. Note that this currently does not wait for a WWW-Authenticate challenge before sending the the OAuth header.
     * <p>
     * With {@link OAuthSignature#HEADER} the access token is sent as a bearer token in the <code>Authorization</code> header.
     * With {@link OAuthSignature#QUERY_STRING} it's added to the request URI as the <code>access_token</code> query
     * parameter (RFC 6750, section 2.3) and no <code>Authorization</code> header is sent. The query parameter isn't
     * added to a redirect to another host, unless
     * {@link io.restassured.config.RedirectConfig#stripSensitiveHeadersOnCrossHostRedirect(boolean)} is turned off.
     * </p>
     *
     * @param accessToken The access token
     * @param signature   Where to send the access token
     * @return The authentication scheme
     */
    public static AuthenticationScheme oauth2(String accessToken, OAuthSignature signature) {
        OAuth2Scheme scheme = new OAuth2Scheme();
        scheme.setAccessToken(accessToken);
        scheme.setSignature(signature);
        return scheme;
    }

    /**
     * Register a custom content-type to be parsed using a predefined parser. E.g. let's say you want parse
     * content-type <tt>application/custom</tt> with the XML parser to be able to verify the response using the XML dot notations:
     * <pre>
     * get("/x").then().assertThat().body("document.child", equalsTo("something"))..
     * </pre>
     * Since <tt>application/custom</tt> is not registered to be processed by the XML parser by default you need to explicitly
     * tell REST Assured to use this parser before making the request:
     * <pre>
     * RestAssured.registerParser("application/custom, Parser.XML");
     * </pre>
     *
     * @param contentType The content-type to register
     * @param parser      The parser to use when verifying the response.
     */
    public static void registerParser(String contentType, Parser parser) {
        synchronized (DEFAULTS_LOCK) {
            ResponseParserRegistrar registrar = new ResponseParserRegistrar(RESPONSE_PARSER_REGISTRAR);
            registrar.registerParser(contentType, parser);
            RESPONSE_PARSER_REGISTRAR = registrar;
        }
    }

    /**
     * Unregister the parser associated with the provided content-type
     *
     * @param contentType The content-type associated with the parser to unregister.
     */
    public static void unregisterParser(String contentType) {
        synchronized (DEFAULTS_LOCK) {
            ResponseParserRegistrar registrar = new ResponseParserRegistrar(RESPONSE_PARSER_REGISTRAR);
            registrar.unregisterParser(contentType);
            RESPONSE_PARSER_REGISTRAR = registrar;
        }
    }

    /**
     * Resets the {@link #baseURI}, {@link #basePath}, {@link #port}, {@link #authentication} and {@link #rootPath},
     * {@link #filters(java.util.List)}, {@link #requestSpecification}, {@link #responseSpecification},
     * {@link #urlEncodingEnabled}, {@link #config}, {@link #sessionId} and {@link #proxy} to their default values of {@value #DEFAULT_URI}, {@value #DEFAULT_PATH}, {@value #UNDEFINED_PORT},
     * <code>no authentication</code>, &lt;empty string&gt;, <code>null</code>, <code>null</code>,
     * &lt;empty list&gt;, <code>null</code>, <code>null</code>, <code>none</code>, <code>true</code>, <code>new RestAssuredConfig()</code>, <code>null</code> and <code>null</code>.
     * It also unbinds the client that <code>useClient(..)</code> bound to the current thread, with {@link #resetClient()}.
     * The static fields are reset for all threads, but the clients bound to other threads stay.
     */
    public static void reset() {
        resetClient();
        baseURI = DEFAULT_URI;
        port = UNDEFINED_PORT;
        basePath = DEFAULT_PATH;
        authentication = DEFAULT_AUTH;
        rootPath = DEFAULT_BODY_ROOT_PATH;
        synchronized (DEFAULTS_LOCK) {
            filters = new CopyOnWriteArrayList<>();
            RESPONSE_PARSER_REGISTRAR = new ResponseParserRegistrar();
        }
        requestSpecification = null;
        responseSpecification = null;
        urlEncodingEnabled = DEFAULT_URL_ENCODING_ENABLED;
        defaultParser = null;
        config = new RestAssuredConfig();
        sessionId = DEFAULT_SESSION_ID_VALUE;
        proxy = null;
    }

    /**
     * Creates a client with the current values of the static fields, the filters and the registered parsers, the values
     * that {@link #given()} starts from when no client is bound to the thread. Later changes to them don't reach the
     * client. The client has the static config, so with <code>httpClientConfig().reuseHttpClientInstance()</code> its
     * requests share the reused HTTP client, and with <code>keepResponseCookies(true)</code> the kept cookies, with those of
     * the static API, as all copies of a config do. For example:
     * <pre>
     * RestAssuredClient admin = RestAssured.client().toBuilder().authentication(basic("admin", "secret")).build();
     * </pre>
     *
     * @return A new client
     * @see RestAssuredClient
     */
    public static RestAssuredClient client() {
        return new RestAssuredClient.Builder(staticDefaults()).build();
    }

    /**
     * Binds <code>client</code> to the current thread. While a client is bound, {@link #given()}, {@link #with()},
     * {@link #when()}, {@link #expect()}, {@link #given(RequestSpecification)},
     * {@link #given(RequestSpecification, ResponseSpecification)} and the static methods that send a request, such as
     * {@link #get(String, Object...)}, use the client instead of the static settings on this thread, until
     * {@link #resetClient()} or {@link #reset()} unbinds it. A client named with {@link #given(RestAssuredClient)} wins
     * over the bound one.
     * <p>
     * The binding isn't inherited by other threads: a request on another thread, for example in a condition that
     * Awaitility polls on its own thread, uses the static settings unless it names the client with
     * {@link #given(RestAssuredClient)} (or Awaitility polls with <code>pollInSameThread()</code>). {@link #client()},
     * {@link #config()}, {@link #filters()} and the other static fields and setters are the static settings, whether a
     * client is bound or not.
     * <p>
     * For example, for tests that run in parallel and each use their own settings with the usual DSL:
     * <pre>
     * &#64;BeforeEach void useOwnPort() { RestAssured.useClient(RestAssuredClient.builder().port(port).build()); }
     * &#64;AfterEach void unbindClient() { RestAssured.resetClient(); }
     *
     * &#64;Test void shows_open_orders() {
     *     given().queryParam("status", "open").when().get("/orders").then().statusCode(200);
     * }
     * </pre>
     * Unbind the client with {@link #resetClient()} after each test, since the thread may run other tests later.
     * {@link #reset()} unbinds it too, but it also resets the static settings for all threads, which tests that run at
     * the same time may use.
     *
     * @param client The client to use on the current thread. Use {@link #resetClient()} to unbind it.
     * @see RestAssuredClient
     */
    public static void useClient(RestAssuredClient client) {
        BOUND_CLIENT.set(AssertParameter.notNull(client, RestAssuredClient.class));
    }

    /**
     * Unbinds the client that {@link #useClient(RestAssuredClient)} bound to the current thread, if there is one, so that
     * the requests of this thread use the static settings again. The clients bound to other threads stay.
     * {@link #reset()} does this too.
     */
    public static void resetClient() {
        BOUND_CLIENT.remove();
    }

    /**
     * Closes the HTTP clients that REST Assured shares between requests, such as those of the JDK HTTP client, each one
     * once the responses that use it are done. The requests that are sent after this get new HTTP clients, so it's safe
     * to call at any time, but the new clients have to open new connections.
     * <p>
     * Call it when the code that loaded REST Assured is discarded, for example when a framework stops a test application
     * that has its own class loader, or before a hot reload. Otherwise the threads of the shared HTTP clients keep running
     * and keep that class loader in memory. There is no need to call it after each test: {@link #reset()} doesn't close
     * the HTTP clients, so that the tests reuse their connections.
     */
    public static void closeHttpClients() {
        HttpClientInstances.global().closeShared();
    }

    // The client bound to the current thread, or else the default client of the static settings
    private static RestAssuredClient current() {
        RestAssuredClient bound = BOUND_CLIENT.get();
        return bound == null ? DEFAULT : bound;
    }

    // Only reads the static fields: given() is called from many threads at once when tests run in parallel
    private static ClientDefaults staticDefaults() {
        return new ClientDefaults(baseURI, port, basePath, urlEncodingEnabled, authentication, configWithoutSessionId(), rootPath,
                requestSpecification, responseSpecification, defaultParser, sessionId, proxy, filters, RESPONSE_PARSER_REGISTRAR);
    }

    private static RestAssuredConfig withSessionIdIfApplicable(RestAssuredConfig restAssuredConfig) {
        final String sessionIdToUse = sessionId;
        if (StringUtils.equals(sessionIdToUse, DEFAULT_SESSION_ID_VALUE)) {
            return restAssuredConfig;
        }
        return restAssuredConfig.sessionConfig(restAssuredConfig.getSessionConfig().sessionIdValue(sessionIdToUse));
    }

    /**
     * Use relaxed HTTP validation with protocol {@value #SSL}. This means that you'll trust all hosts regardless if the SSL certificate is invalid. By using this
     * method you don't need to specify a keystore (see {@link #keyStore(String, String)} or trust store (see {@link #trustStore(java.security.KeyStore)}.
     * <p>
     * This is just a shortcut for:
     * </p>
     * <pre>
     * RestAssured.config = RestAssured.config().sslConfig(sslConfig().relaxedHTTPSValidation());
     * </pre>
     */
    public static void useRelaxedHTTPSValidation() {
        useRelaxedHTTPSValidation(SSL);
    }

    /**
     * Use relaxed HTTP validation with a specific protocol. This means that you'll trust all hosts regardless if the SSL certificate is invalid. By using this
     * method you don't need to specify a keystore (see {@link #keyStore(String, String)} or trust store (see {@link #trustStore(java.security.KeyStore)}.
     * <p>
     * This is just a shortcut for:
     * </p>
     * <pre>
     * RestAssured.config = RestAssured.config().sslConfig(sslConfig().relaxedHTTPSValidation(&lt;protocol&gt;));
     * </pre>
     *
     * @param protocol The standard name of the requested protocol. See the SSLContext section in the <a href="https://docs.oracle.com/javase/8/docs/technotes/guides/security/StandardNames.html#SSLContext">Java Cryptography Architecture Standard Algorithm Name Documentation</a> for information about standard protocol names.
     */
    public static void useRelaxedHTTPSValidation(String protocol) {
        config = configWithoutSessionId().sslConfig(SSLConfig.sslConfig().relaxedHTTPSValidation(protocol));
    }

    /**
     * Enable logging of both the request and the response if REST Assureds test validation fails with log detail equal to {@link LogDetail#ALL}.
     * <p/>
     * <p>
     * This is just a shortcut for:
     * </p>
     * <pre>
     * RestAssured.config = RestAssured.config().logConfig(logConfig().enableLoggingOfRequestAndResponseIfValidationFails());
     * </pre>
     */
    public static void enableLoggingOfRequestAndResponseIfValidationFails() {
        enableLoggingOfRequestAndResponseIfValidationFails(LogDetail.ALL);
    }

    /**
     * Enable logging of both the request and the response if REST Assureds test validation fails with the specified log detail.
     * <p/>
     * <p>
     * This is just a shortcut for:
     * </p>
     * <pre>
     * RestAssured.config = RestAssured.config().logConfig(logConfig().enableLoggingOfRequestAndResponseIfValidationFails(logDetail));
     * </pre>
     *
     * @param logDetail The log detail to show in the log
     */
    public static void enableLoggingOfRequestAndResponseIfValidationFails(LogDetail logDetail) {
        LogConfig logConfig = LogConfig.logConfig().enableLoggingOfRequestAndResponseIfValidationFails(logDetail);
        config = configWithoutSessionId().logConfig(logConfig);

        // Update request specification if already defined otherwise it'll override the configs.
        // Note that request spec also influence response spec when it comes to logging if validation fails due to the way filters work
        if (requestSpecification != null && requestSpecification instanceof RequestSpecificationImpl) {
            RestAssuredConfig restAssuredConfig = ((RequestSpecificationImpl) requestSpecification).getConfig();
            if (restAssuredConfig == null) {
                restAssuredConfig = config;
            } else {
                LogConfig logConfigForRequestSpec = restAssuredConfig.getLogConfig().enableLoggingOfRequestAndResponseIfValidationFails(logDetail);
                restAssuredConfig = restAssuredConfig.logConfig(logConfigForRequestSpec);
            }
            requestSpecification.config(restAssuredConfig);
        }
    }

    /**
     * Apply a key store for all requests. The key store holds the client certificate (and its private key) that is sent
     * to a server that asks for one (client certificate authentication, also known as mutual TLS). For example
     * <pre>
     * RestAssured.keyStore("/client_keystore.p12", "test1234");
     * </pre>
     * The password is used both for the key store and for the private key in it. The key store doesn't affect which
     * server certificates are trusted: that's decided by the trust store if one is configured (see
     * {@link #trustStore(String, String)}) and by the JVM's default trust otherwise.
     * <p>
     * Note that this is just a shortcut for:
     * </p>
     * <pre>
     * RestAssured.config = RestAssured.config().sslConfig(sslConfig().keyStore(pathToJks, password));
     * </pre>
     * <p>
     * Host names are verified as configured in the SSL config, strictly by default, so a server certificate whose host
     * name doesn't match the host of the request fails the request. To allow all host names, use for example
     * <pre>
     * RestAssured.config = RestAssured.config().sslConfig(sslConfig().keyStore(pathToJks, password).allowAllHostnames());
     * </pre>
     * </p>
     *
     * @param pathToJks The path to the JKS. REST Assured will first look in the classpath and if not found it will look for the JKS in the local file-system
     * @param password  The store pass
     */
    public static void keyStore(String pathToJks, String password) {
        Validate.notEmpty(password, "Password cannot be empty");
        applyKeyStore(pathToJks, password);
    }

    /**
     * The following documentation is taken from <a href="HTTP Builder">https://github.com/jgritman/httpbuilder/wiki/SSL</a>:
     * <p>
     * <h1>SSL Configuration</h1>
     * <p/>
     * SSL should, for the most part, "just work." There are a few situations where it is not completely intuitive. You can follow the example below.
     * <p/>
     * <h1>SSLPeerUnverifiedException</h1>
     * <p/>
     * If you can't connect to an SSL website, it is likely because the certificate chain is not trusted. This is an Apache HttpClient issue, but explained here for convenience. To correct the untrusted certificate, you need to import a certificate into an SSL truststore.
     * <p/>
     * First, export a certificate from the website using your browser. For example, if you go to https://dev.java.net in Firefox, you will probably get a warning in your browser. Choose "Add Exception," "Get Certificate," "View," "Details tab." Choose a certificate in the chain and export it as a PEM file. You can view the details of the exported certificate like so:
     * <pre>
     * $ keytool -printcert -file EquifaxSecureGlobaleBusinessCA-1.crt
     * Owner: CN=Equifax Secure Global eBusiness CA-1, O=Equifax Secure Inc., C=US
     * Issuer: CN=Equifax Secure Global eBusiness CA-1, O=Equifax Secure Inc., C=US
     * Serial number: 1
     * Valid from: Mon Jun 21 00:00:00 EDT 1999 until: Sun Jun 21 00:00:00 EDT 2020
     * Certificate fingerprints:
     * MD5:  8F:5D:77:06:27:C4:98:3C:5B:93:78:E7:D7:7D:9B:CC
     * SHA1: 7E:78:4A:10:1C:82:65:CC:2D:E1:F1:6D:47:B4:40:CA:D9:0A:19:45
     * Signature algorithm name: MD5withRSA
     * Version: 3
     * ....
     * </pre>
     * Now, import that into a Java keystore file:
     * <pre>
     * $ keytool -importcert -alias "equifax-ca" -file EquifaxSecureGlobaleBusinessCA-1.crt -keystore truststore_javanet.jks -storepass test1234
     * Owner: CN=Equifax Secure Global eBusiness CA-1, O=Equifax Secure Inc., C=US
     * Issuer: CN=Equifax Secure Global eBusiness CA-1, O=Equifax Secure Inc., C=US
     * Serial number: 1
     * Valid from: Mon Jun 21 00:00:00 EDT 1999 until: Sun Jun 21 00:00:00 EDT 2020
     * Certificate fingerprints:
     * MD5:  8F:5D:77:06:27:C4:98:3C:5B:93:78:E7:D7:7D:9B:CC
     * SHA1: 7E:78:4A:10:1C:82:65:CC:2D:E1:F1:6D:47:B4:40:CA:D9:0A:19:45
     * Signature algorithm name: MD5withRSA
     * Version: 3
     * ...
     * Trust this certificate? [no]:  yes
     * Certificate was added to keystore
     * </pre>
     * Now you want to use this truststore in your client:
     * <pre>
     * RestAssured.trustStore("/truststore_javanet.jks", "test1234");
     * </pre>
     * or
     * <pre>
     * given().trustStore("/truststore_javanet.jks", "test1234"). ..
     * </pre>
     * </p>
     * <p>
     * Note that this is just a shortcut for:
     * </p>
     * <pre>
     * RestAssured.config = RestAssured.config().sslConfig(sslConfig().trustStore(pathToJks, password));
     * </pre>
     * <p>
     * Host names are verified as configured in the SSL config, strictly by default, so a server certificate whose host
     * name doesn't match the host of the request fails the request. To allow all host names, use for example
     * <pre>
     * RestAssured.config = RestAssured.config().sslConfig(sslConfig().trustStore(pathToJks, password).allowAllHostnames());
     * </pre>
     * </p>
     *
     * @param pathToJks The path to the JKS. REST Assured will first look in the classpath and if not found it will look for the JKS in the local file-system
     * @param password  The store pass
     */
    public static void trustStore(String pathToJks, String password) {
        Validate.notEmpty(password, "Password cannot be empty");
        applyTrustStore(pathToJks, password);
    }

    /**
     * Specify a trust store that'll be used for HTTPS requests. A trust store is a {@link java.security.KeyStore} that has been loaded with the password.
     * If you wish that REST Assured loads the KeyStore store and applies the password (thus making it a trust store) please see some of the
     * <code>keystore</code> methods such as {@link #keyStore(java.io.File, String)}.
     *
     * @param truststore A pre-loaded {@link java.security.KeyStore}.
     * @see #keyStore(String, String)
     */
    public static void trustStore(KeyStore truststore) {
        Validate.notNull(truststore, "Truststore cannot be null");
        config = configWithoutSessionId().sslConfig(SSLConfig.sslConfig().trustStore(truststore));
    }

    /**
     * Use a keystore located on the file-system. See {@link #keyStore(String, String)} for more details.
     * * <p>
     * Note that this is just a shortcut for:
     * </p>
     * <pre>
     * RestAssured.config = RestAssured.config().sslConfig(sslConfig().keyStore(pathToJks, password));
     * </pre>
     * <p>
     * Host names are verified as configured in the SSL config, strictly by default, so a server certificate whose host
     * name doesn't match the host of the request fails the request. To allow all host names, use for example
     * <pre>
     * RestAssured.config = RestAssured.config().sslConfig(sslConfig().keyStore(pathToJks, password).allowAllHostnames());
     * </pre>
     * </p>
     *
     * @param pathToJks The path to JKS file on the file-system
     * @param password  The password for the keystore
     * @see #keyStore(String, String)
     */
    public static void keyStore(File pathToJks, String password) {
        Validate.notNull(pathToJks, "Path to JKS on the file system cannot be null");
        applyKeyStore(pathToJks, password);
    }

    /**
     * Use a trust store located on the file-system. See {@link #trustStore(String, String)} for more details.
     * * <p>
     * Note that this is just a shortcut for:
     * </p>
     * <pre>
     * RestAssured.config = RestAssured.config().sslConfig(sslConfig().trustStore(pathToJks, password));
     * </pre>
     * <p>
     * Host names are verified as configured in the SSL config, strictly by default, so a server certificate whose host
     * name doesn't match the host of the request fails the request. To allow all host names, use for example
     * <pre>
     * RestAssured.config = RestAssured.config().sslConfig(sslConfig().trustStore(pathToJks, password).allowAllHostnames());
     * </pre>
     * </p>
     *
     * @param pathToJks The path to JKS file on the file-system
     * @param password  The password for the keystore
     * @see #keyStore(String, String)
     */
    public static void trustStore(File pathToJks, String password) {
        Validate.notNull(pathToJks, "Path to JKS on the file system cannot be null");
        applyTrustStore(pathToJks, password);
    }

    /**
     * Uses the user default keystore stored in @{user.home}/.keystore
     * * <p>
     * Note that this is just a shortcut for:
     * </p>
     * <pre>
     * RestAssured.config = RestAssured.config().sslConfig(sslConfig().keyStore(password));
     * </pre>
     *
     * @param password The password of the keystore
     */
    public static void keyStore(String password) {
        RestAssuredConfig restAssuredConfig = configWithoutSessionId();
        config = restAssuredConfig.sslConfig(restAssuredConfig.getSSLConfig().keyStore(password));
    }

    /**
     * Instruct REST Assured to connect to a proxy on the specified host and port.
     *
     * @param host The hostname of the proxy to connect to (for example <code>127.0.0.1</code>)
     * @param port The port of the proxy to connect to (for example <code>8888</code>)
     */
    public static void proxy(String host, int port) {
        proxy(host(host).withPort(port));
    }

    /**
     * Instruct REST Assured to connect to a proxy on the specified host on port <code>8888</code>.
     *
     * @param host The hostname of the proxy to connect to (for example <code>127.0.0.1</code>). Can also be a URI represented as a String.
     * @see #proxy(String, int)
     */
    public static void proxy(String host) {
        if (UriValidator.isUri(host)) {
            try {
                proxy(new URI(host));
            } catch (URISyntaxException e) {
                throw new RuntimeException("Internal error in REST Assured when constructing URI for Proxy.", e);
            }
        } else {
            proxy(host(host));
        }
    }

    /**
     * Instruct REST Assured to connect to a proxy on the specified port on localhost.
     *
     * @param port The port of the proxy to connect to (for example <code>8888</code>)
     * @see #proxy(String, int)
     */
    public static void proxy(int port) {
        proxy(ProxySpecification.port(port));
    }

    /**
     * Instruct REST Assured to connect to a proxy on the specified port on localhost with a specific scheme.
     *
     * @param host   The hostname of the proxy to connect to (for example <code>127.0.0.1</code>)
     * @param port   The port of the proxy to connect to (for example <code>8888</code>)
     * @param scheme The http scheme (http or https)
     */
    public static void proxy(String host, int port, String scheme) {
        proxy(new ProxySpecification(host, port, scheme));
    }

    /**
     * Instruct REST Assured to connect to a proxy using a URI.
     *
     * @param uri The URI of the proxy
     */
    public static void proxy(URI uri) {
        if (uri == null) {
            throw new IllegalArgumentException("Proxy URI cannot be null");
        }
        proxy(new ProxySpecification(uri.getHost(), uri.getPort(), uri.getScheme()));
    }

    /**
     * Instruct REST Assured to connect to a proxy using a {@link ProxySpecification}.
     *
     * @param proxySpecification The proxy specification to use.
     * @see RequestSpecification#proxy(ProxySpecification)
     */
    public static void proxy(ProxySpecification proxySpecification) {
        RestAssured.proxy = proxySpecification;
    }

    private static void applyKeyStore(Object pathToJks, String password) {
        RestAssuredConfig restAssuredConfig = configWithoutSessionId();
        final SSLConfig updatedSSLConfig;
        if (pathToJks instanceof File) {
            updatedSSLConfig = restAssuredConfig.getSSLConfig().keyStore((File) pathToJks, password);
        } else {
            updatedSSLConfig = restAssuredConfig.getSSLConfig().keyStore((String) pathToJks, password);
        }
        config = restAssuredConfig.sslConfig(updatedSSLConfig);
    }

    private static void applyTrustStore(Object pathToJks, String password) {
        RestAssuredConfig restAssuredConfig = configWithoutSessionId();
        final SSLConfig updatedSSLConfig;
        if (pathToJks instanceof File) {
            updatedSSLConfig = restAssuredConfig.getSSLConfig().trustStore((File) pathToJks, password);
        } else {
            updatedSSLConfig = restAssuredConfig.getSSLConfig().trustStore((String) pathToJks, password);
        }
        config = restAssuredConfig.sslConfig(updatedSSLConfig);
    }

    /**
     * @return The assigned config or a new config is no config is assigned. If {@link #sessionId} is set, the returned
     * config uses it as session id value (see {@link SessionConfig#sessionIdValue(String)}), but {@link #config} itself
     * isn't changed.
     */
    public static RestAssuredConfig config() {
        return withSessionIdIfApplicable(configWithoutSessionId());
    }

    // The static config as assigned, for methods that assign a changed copy of it to RestAssured.config, so that the
    // session id is never stored in RestAssured.config
    private static RestAssuredConfig configWithoutSessionId() {
        RestAssuredConfig currentConfig = config;
        return currentConfig == null ? new RestAssuredConfig() : currentConfig;
    }

    // The scheme of certificate(certURL, password), which takes the SSL settings of the request's config when it's sent
    private static final class SSLConfigCertAuthScheme extends CertAuthScheme {
        private final String certURL;
        private final String password;

        private SSLConfigCertAuthScheme(String certURL, String password) {
            this.certURL = AssertParameter.notNull(certURL, "Keystore path");
            this.password = AssertParameter.notNull(password, "Keystore password");
            // The file is both the key store and the trust store, as in certificateFromKeyStoreFile(..)
            setPathToKeyStore(certURL);
            setKeyStorePassword(password);
            setPathToTrustStore(certURL);
            setTrustStorePassword(password);
        }

        @Override
        public void authenticate(AuthenticationContext context) {
            if (context instanceof CertificateAuthenticationContext certificateContext) {
                SSLConfig sslConfig = certificateContext.sslConfig();
                certificateContext.certificate(ClientSettingsFactory.certificateTlsSettings(scheme(sslConfig), sslConfig.getRelaxedHTTPSValidationProtocol()));
                return;
            }
            // A context that isn't REST Assured's own has no request, so it gets the SSL settings of RestAssured.config
            SSLConfig sslConfig = config().getSSLConfig();
            if (sslConfig.getRelaxedHTTPSValidationProtocol() != null) {
                throw new IllegalStateException("Certificate authentication with the relaxed HTTPS validation of RestAssured.config " +
                        "can't be applied to " + context.getClass().getName() + ".");
            }
            scheme(sslConfig).authenticate(context);
        }

        private CertAuthScheme scheme(SSLConfig sslConfig) {
            CertificateAuthSettings settings = CertificateAuthSettings.certAuthSettings().keyStoreType(sslConfig.getKeyStoreType()).trustStore(sslConfig.getTrustStore()).
                    keyStore(sslConfig.getKeyStore()).trustStoreType(sslConfig.getTrustStoreType()).hostnameVerifier(sslConfig.getHostnameVerifier());
            settings = sslConfig.getSSLContext() == null ? settings : settings.sslContext(sslConfig.getSSLContext());
            // A key store set in SSLConfig is used instead of the file, so its keys are read with its own password when SSLConfig has one
            String keyStorePassword = sslConfig.getKeyStore() != null && sslConfig.getKeyStorePassword() != null ? sslConfig.getKeyStorePassword() : password;
            return (CertAuthScheme) certificateFromKeyStoreFile(certURL, password, keyStorePassword, settings);
        }
    }
}
