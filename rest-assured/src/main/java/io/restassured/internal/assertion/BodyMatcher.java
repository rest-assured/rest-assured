package io.restassured.internal.assertion;

import io.restassured.assertion.StreamVerifier;
import io.restassured.config.RestAssuredConfig;
import io.restassured.config.XmlConfig;
import io.restassured.internal.ResponseParserRegistrar;
import io.restassured.internal.common.spi.path.GPathRootPath;
import io.restassured.internal.common.spi.path.PathProvider;
import io.restassured.internal.path.PathArguments;
import io.restassured.internal.path.PathAssertion;
import io.restassured.internal.path.PathProviders;
import io.restassured.response.Response;
import io.restassured.specification.Argument;
import org.apache.commons.lang3.StringUtils;
import org.hamcrest.Description;
import org.hamcrest.Matcher;
import org.hamcrest.StringDescription;
import org.hamcrest.xml.HasXPath;
import org.w3c.dom.Element;

import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import java.io.ByteArrayInputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import static io.restassured.config.MatcherConfig.ErrorDescriptionType.REST_ASSURED;
import static java.lang.String.format;

public class BodyMatcher {

    // How many levels of wrapped matchers, such as allOf(hasXPath("/a")) inside not(allOf(hasXPath("/a"))), are looked
    // into when an expectation decides between document and text parsing. Deep enough for realistic combinations, and
    // the limit that stops the search if a matcher wrapped itself.
    private static final int WRAPPED_MATCHER_SEARCH_DEPTH = 5;
    private Object key;
    // The root path when the expectation was defined, which the path engine joins with the key, and the arguments of
    // withArgs(..), which are applied to the joined path in order
    private String rootPath;
    private List<List<Argument>> arguments = Collections.emptyList();
    private Matcher matcher;
    private ResponseParserRegistrar rpr;

    /**
     * @return A copy that uses <code>rpr</code>, and <code>rootPath</code> if this expectation has no root path
     */
    BodyMatcher copy(String rootPath, ResponseParserRegistrar rpr) {
        BodyMatcher copy = new BodyMatcher();
        copy.key = key;
        copy.rootPath = this.rootPath == null ? rootPath : this.rootPath;
        copy.arguments = arguments;
        copy.matcher = matcher;
        copy.rpr = rpr;
        return copy;
    }

    public Map<String, Object> validate(Response response, Object contentParser, RestAssuredConfig config) {
        boolean success = true;
        String errorMessage = "";

        contentParser = fallbackToResponseBodyIfContentParserIsNull(response, contentParser);
        if (key == null) {
            if (isXPathMatcher()) {
                XmlConfig xmlConfig = config.getXmlConfig();
                boolean namespaceAware = xmlConfig.isNamespaceAware();
                Map<String, Boolean> features = xmlConfig.features();

                final DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
                factory.setNamespaceAware(namespaceAware);
                if (!features.isEmpty()) {
                    features.forEach((featureName, isEnabled) -> {
                        try {
                            factory.setFeature(featureName, isEnabled);
                        } catch (ParserConfigurationException e) {
                            throw new RuntimeException(e);
                        }
                    });
                }


                Map<String, Object> properties = xmlConfig.properties();
                if (!properties.isEmpty()) {
                    properties.forEach(factory::setAttribute);
                }


                Element node;
                try {
                    node = factory.newDocumentBuilder().parse(new ByteArrayInputStream(response.asByteArray())).getDocumentElement();
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }

                if (!matcher.matches(node)) {
                    success = false;
                    if (config.getMatcherConfig().hasErrorDescriptionType(REST_ASSURED)) {
                        errorMessage = String.format("Expected: %s\n  Actual: %s\n", StringUtils.trim(matcher.toString()), contentParser);
                    } else {
                        errorMessage = getDescription(matcher, contentParser);
                    }
                }

            } else if (!matcher.matches(response.asString())) {
                success = false;
                if (config.getMatcherConfig().hasErrorDescriptionType(REST_ASSURED)) {
                    errorMessage = "Response body doesn't match expectation.\nExpected: " + getMatcher() + "\n  Actual: " + contentParser + "\n";
                } else {
                    errorMessage = String.format("Response body doesn't match expectation.\n%s", getDescription(matcher, response.asString()));
                }

            }

        } else {
            PathAssertion assertion = StreamVerifier.newAssertion(response, key, rpr);
            PathProvider provider = PathProviders.forType(assertion.documentType(), config, getPath());
            String path = PathArguments.applyInOrder(provider.joinRootPath(rootPath, assertion.key()), arguments);
            Object result = null;
            if (contentParser != null) {
                if (contentParser instanceof String) {
                    // This happens for example when expecting JSON/XML assertion but response content is empty
                    boolean isEmpty = ((String) contentParser).isEmpty();
                    errorMessage = format("Cannot assert that path \"%s\" matches %s because the response body %s.", path, matcher, isEmpty ? "is empty" : "equal to \"" + contentParser + "\"");
                    success = false;
                } else {
                    result = PathProviders.valueOf(provider, provider.evaluate(contentParser, assertion.documentType(), path));
                }
            }

            if (success && !matcher.matches(result)) {
                success = false;
                if (config.getMatcherConfig().hasErrorDescriptionType(REST_ASSURED)) {
                    if (result instanceof Object[]) {
                        result = Arrays.stream((Object[]) result).map(Objects::toString).collect(Collectors.joining(","));
                    }
                    errorMessage = String.format("%s %s doesn't match.\nExpected: %s\n  Actual: %s\n", provider.description(assertion.documentType()), path, removeQuotesIfString(matcher.toString()), removeQuotesIfString(new StringDescription().appendValue(result).toString()));
                } else {
                    errorMessage = String.format("%s %s doesn't match.\n%s", provider.description(assertion.documentType()), path, getDescription(matcher, result));
                }

            }

        }

        LinkedHashMap<String, Object> map = new LinkedHashMap<>(2);
        map.put("success", success);
        map.put("errorMessage", errorMessage);
        return map;
    }

    private static String getDescription(Matcher matcher, Object actual) {
        Description description = new StringDescription();
        description.appendText("\nExpected: ").appendDescriptionOf(matcher).appendText("\n  Actual: ");
        matcher.describeMismatch(actual, description);
        return description.toString();
    }

    private static String removeQuotesIfString(String string) {
        if (StringUtils.startsWith(string, "\"") && StringUtils.endsWith(string, "\"")) {
            String start = StringUtils.removeStart(string, "\"");
            string = StringUtils.removeEnd(start, "\"");
        }

        return string;
    }

    public static Object fallbackToResponseBodyIfContentParserIsNull(Response response, Object contentParser) {
        if (contentParser == null) {
            return response.asString();
        }

        return contentParser;
    }

    private boolean isXPathMatcher() {
        return isOrWrapsHasXPath(matcher, WRAPPED_MATCHER_SEARCH_DEPTH);
    }

    /**
     * @return Whether the matcher is a {@link HasXPath} or keeps one in a matcher or other value it holds, such as
     * <code>allOf(hasXPath("/a"))</code> or <code>not(hasXPath("/a"))</code>, so that it matches the parsed document
     * instead of the body text. Hamcrest has no way to ask a matcher for the matchers it wraps, so the non-static
     * fields of the matcher are looked into, including matchers in arrays and iterables. A matcher whose description
     * only mentions XPath, such as <code>containsString("XPath")</code>, is not an XPath matcher.
     */
    private static boolean isOrWrapsHasXPath(Object candidate, int depth) {
        if (!(candidate instanceof Matcher<?> matcher)) {
            return false;
        }
        if (matcher instanceof HasXPath) {
            return true;
        }
        if (depth <= 0) {
            return false;
        }
        for (Class<?> type = matcher.getClass(); type != null && type != Object.class; type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers())) {
                    continue;
                }
                Object value;
                try {
                    field.setAccessible(true);
                    value = field.get(matcher);
                } catch (ReflectiveOperationException | RuntimeException ignored) {
                    // A field that can't be read isn't one this search depends on
                    continue;
                }
                if (isOrWrapsHasXPath(value, depth - 1)) {
                    return true;
                }
                if (value instanceof Matcher<?>[] matchers) {
                    for (Matcher<?> wrapped : matchers) {
                        if (isOrWrapsHasXPath(wrapped, depth - 1)) {
                            return true;
                        }
                    }
                } else if (value instanceof Iterable<?> values) {
                    for (Object wrapped : values) {
                        if (isOrWrapsHasXPath(wrapped, depth - 1)) {
                            return true;
                        }
                    }
                }
            }
        }
        return false;
    }

    public boolean requiresTextParsing() {
        return key == null || isXPathMatcher();
    }

    public boolean requiresPathParsing() {
        return !requiresTextParsing();
    }

    public Object getKey() {
        return key;
    }

    /**
     * @return The path of the expectation, joined from the root path and the key as GPath joins them, with the arguments
     * applied, for messages that are needed before a path engine is found
     */
    public String getPath() {
        return PathArguments.applyInOrder(GPathRootPath.join(rootPath, String.valueOf(key)), arguments);
    }

    public void setKey(Object key) {
        this.key = key;
    }

    /**
     * @param rootPath The root path to join with the key, or {@code null} for none.
     */
    public void setRootPath(String rootPath) {
        this.rootPath = rootPath;
    }

    /**
     * @param arguments The lists of arguments to apply, in order, to the path joined from the root path and the key.
     */
    public void setArguments(List<List<Argument>> arguments) {
        this.arguments = arguments;
    }

    public Matcher getMatcher() {
        return matcher;
    }

    public void setMatcher(Matcher matcher) {
        this.matcher = matcher;
    }

    public ResponseParserRegistrar getRpr() {
        return rpr;
    }

    public void setRpr(ResponseParserRegistrar rpr) {
        this.rpr = rpr;
    }
}
