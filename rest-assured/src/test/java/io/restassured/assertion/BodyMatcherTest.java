package io.restassured.assertion;

import io.restassured.builder.ResponseBuilder;
import io.restassured.config.MatcherConfig;
import io.restassured.config.RestAssuredConfig;
import io.restassured.http.ContentType;
import io.restassured.internal.ContentParser;
import io.restassured.internal.ResponseParserRegistrar;
import io.restassured.internal.assertion.BodyMatcher;
import io.restassured.response.Response;
import org.hamcrest.core.IsEqual;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.Arrays;
import java.util.Collection;
import java.util.Map;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasXPath;
import static org.hamcrest.Matchers.not;

public class BodyMatcherTest {
    // Replace @Parameterized.Parameters with @MethodSource
    public static Collection<Object[]> data() {
        return Arrays.asList(new Object[][]{
                {MatcherConfig.ErrorDescriptionType.REST_ASSURED, 123, "123", true, ""},
                {MatcherConfig.ErrorDescriptionType.REST_ASSURED, 123, "123.0", false, "JSON path foo doesn't match.\nExpected: <123>\n  Actual: <123.0F>\n"},
                {MatcherConfig.ErrorDescriptionType.REST_ASSURED, 123L, "123", false, "JSON path foo doesn't match.\nExpected: <123L>\n  Actual: <123>\n"},
                {MatcherConfig.ErrorDescriptionType.REST_ASSURED, 123L, "123.0", false, "JSON path foo doesn't match.\nExpected: <123L>\n  Actual: <123.0F>\n"},
                {MatcherConfig.ErrorDescriptionType.REST_ASSURED, 3.14d, "3.14", false, "JSON path foo doesn't match.\nExpected: <3.14>\n  Actual: <3.14F>\n"},
                {MatcherConfig.ErrorDescriptionType.REST_ASSURED, 3.14f, "3.14", true, ""},
                {MatcherConfig.ErrorDescriptionType.REST_ASSURED, "3.14", "\"3.14\"", true, ""},
                {MatcherConfig.ErrorDescriptionType.REST_ASSURED, "3.14", "\"2.34\"", false, "JSON path foo doesn't match.\nExpected: 3.14\n  Actual: 2.34\n"},
                {MatcherConfig.ErrorDescriptionType.HAMCREST, 123, "123", true, ""},
                {MatcherConfig.ErrorDescriptionType.HAMCREST, 123, "123.0", false, "JSON path foo doesn't match.\n\nExpected: <123>\n  Actual: was <123.0F>"},
                {MatcherConfig.ErrorDescriptionType.HAMCREST, 123L, "123", false, "JSON path foo doesn't match.\n\nExpected: <123L>\n  Actual: was <123>"},
                {MatcherConfig.ErrorDescriptionType.HAMCREST, 123L, "123.0", false, "JSON path foo doesn't match.\n\nExpected: <123L>\n  Actual: was <123.0F>"},
                {MatcherConfig.ErrorDescriptionType.HAMCREST, 3.14d, "3.14", false, "JSON path foo doesn't match.\n\nExpected: <3.14>\n  Actual: was <3.14F>"},
                {MatcherConfig.ErrorDescriptionType.HAMCREST, 3.14f, "3.14", true, ""},
                {MatcherConfig.ErrorDescriptionType.HAMCREST, "3.14", "\"3.14\"", true, ""},
                {MatcherConfig.ErrorDescriptionType.HAMCREST, "3.14", "\"2.34\"", false, "JSON path foo doesn't match.\n\nExpected: \"3.14\"\n  Actual: was \"2.34\""},
        });
    }

    private final ResponseParserRegistrar responseParserRegistrar = new ResponseParserRegistrar();

    @DisplayName("expectedMessageFormatWithTypeDetails")
    @ParameterizedTest(name = "{index}: errorType={0}, isEqualValue={1}, jsonValue={2}, expectedSuccess={3}, expectedMessage={4}")
    @MethodSource("data")
    void expectedMessageFormatWithTypeDetails(MatcherConfig.ErrorDescriptionType errorDescriptionType,
                                              Object isEqualValue,
                                              Object jsonValue,
                                              boolean expectedSuccess,
                                              String expectedMessage) {
        final RestAssuredConfig config = RestAssuredConfig.newConfig()
                .matcherConfig(MatcherConfig.matcherConfig()
                        .errorDescriptionType(errorDescriptionType));

        final BodyMatcher bodyMatcher = new BodyMatcher();
        bodyMatcher.setKey("foo");
        bodyMatcher.setMatcher(new IsEqual<>(isEqualValue));
        bodyMatcher.setRpr(responseParserRegistrar);

        final Response response = new ResponseBuilder()
                .setStatusCode(200)
                .setBody("{\"foo\": " + jsonValue + "}")
                .setContentType(ContentType.JSON)
                .build();

        final Map<String, Object> result = bodyMatcher.validate(response,
                new ContentParser().parse(response, responseParserRegistrar, config, true),
                config);

        assertThat(result.get("success"), equalTo(expectedSuccess));
        assertThat(result.get("errorMessage"), equalTo(expectedMessage));
    }

    @Test
    void whole_body_matcher_whose_description_only_mentions_xpath_is_matched_against_the_response_body_text() {
        final RestAssuredConfig config = RestAssuredConfig.newConfig();

        final BodyMatcher containsStringMatcher = new BodyMatcher();
        containsStringMatcher.setMatcher(containsString("XPath"));
        containsStringMatcher.setRpr(responseParserRegistrar);

        // The body both contains the text "XPath" and is XML, so only the matcher decides which representation is matched
        final Response response = new ResponseBuilder()
                .setStatusCode(200)
                .setBody("<doc><text>An XPath example</text></doc>")
                .setContentType(ContentType.XML)
                .build();

        // No key means the expectation is about the whole body, which is handed to the matcher as text
        final Map<String, Object> containsStringResult = containsStringMatcher.validate(response, null, config);

        assertThat(containsStringResult.get("success"), equalTo(true));

        final BodyMatcher equalToMatcher = new BodyMatcher();
        equalToMatcher.setMatcher(equalTo("XPath"));
        equalToMatcher.setRpr(responseParserRegistrar);

        final Map<String, Object> equalToResult = equalToMatcher.validate(response, null, config);

        assertThat(equalToResult.get("success"), equalTo(false));
    }

    @Test
    void has_xpath_matcher_wrapped_in_another_matcher_is_still_matched_against_the_document() {
        final RestAssuredConfig config = RestAssuredConfig.newConfig();

        final Response response = new ResponseBuilder()
                .setStatusCode(200)
                .setBody("<doc><text>An XPath example</text></doc>")
                .setContentType(ContentType.XML)
                .build();

        final BodyMatcher wrappedMatching = new BodyMatcher();
        wrappedMatching.setMatcher(allOf(hasXPath("/doc/text[text()='An XPath example']")));
        wrappedMatching.setRpr(responseParserRegistrar);

        final Map<String, Object> wrappedMatchingResult = wrappedMatching.validate(response, null, config);

        assertThat(wrappedMatchingResult.get("success"), equalTo(true));

        final BodyMatcher wrappedNotMatching = new BodyMatcher();
        wrappedNotMatching.setMatcher(not(hasXPath("/doc/missing")));
        wrappedNotMatching.setRpr(responseParserRegistrar);

        final Map<String, Object> wrappedNotMatchingResult = wrappedNotMatching.validate(response, null, config);

        assertThat(wrappedNotMatchingResult.get("success"), equalTo(true));

        final BodyMatcher wrappedFailing = new BodyMatcher();
        wrappedFailing.setMatcher(allOf(hasXPath("/doc/missing")));
        wrappedFailing.setRpr(responseParserRegistrar);

        final Map<String, Object> wrappedFailingResult = wrappedFailing.validate(response, null, config);

        assertThat(wrappedFailingResult.get("success"), equalTo(false));
    }

    @Test
    void path_assertion_failure_message_includes_response_body_when_body_was_parsed_to_a_string() {
        final RestAssuredConfig config = RestAssuredConfig.newConfig();

        final BodyMatcher bodyMatcher = new BodyMatcher();
        bodyMatcher.setKey("foo");
        bodyMatcher.setMatcher(new IsEqual<>("bar"));
        bodyMatcher.setRpr(responseParserRegistrar);

        // A JSON string literal is parsed to a java.lang.String, which cannot be navigated with a path
        final Response response = new ResponseBuilder()
                .setStatusCode(200)
                .setBody("\"some text\"")
                .setContentType(ContentType.JSON)
                .build();

        final Map<String, Object> result = bodyMatcher.validate(response,
                new ContentParser().parse(response, responseParserRegistrar, config, true),
                config);

        assertThat(result.get("success"), equalTo(false));
        assertThat(result.get("errorMessage"), equalTo("Cannot assert that path \"foo\" matches \"bar\" because the response body equal to \"some text\"."));
    }
}
