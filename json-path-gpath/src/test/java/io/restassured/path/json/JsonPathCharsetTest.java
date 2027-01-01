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

package io.restassured.path.json;

import io.restassured.path.json.config.JsonPathConfig;
import io.restassured.path.json.exception.JsonPathException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.io.UnsupportedEncodingException;
import java.net.URL;
import java.net.URLConnection;
import java.net.URLStreamHandler;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class JsonPathCharsetTest {

    private static final String GREETING_WITH_STRANGE_CHARS =  "{ \"greeting\" : { \n" +
          "                \"firstName\" : \"€%#åö\", \n" +
          "                \"lastName\" : \"`ü\" \n" +
          "               }\n" +
          "}";

    @Test public void
    json_path_supports_deserializing_input_stream_using_with_given_charset() throws UnsupportedEncodingException {
        // Given
        InputStream is = new ByteArrayInputStream(GREETING_WITH_STRANGE_CHARS.getBytes("UTF-8"));
        JsonPath jsonPath = new JsonPath(is).using(new JsonPathConfig("UTF-8"));

        // When
        final String firstName = jsonPath.getString("greeting.firstName");
        final String lastName = jsonPath.getString("greeting.lastName");

        // Then
        assertThat(firstName, equalTo("€%#åö"));
        assertThat(lastName, equalTo("`ü"));
    }

    @Test public void
    json_path_cannot_correctly_deserialize_input_stream_using_wrong_charset() throws IOException {
        // Given
        InputStream is = new ByteArrayInputStream(GREETING_WITH_STRANGE_CHARS.getBytes("US-ASCII"));
        JsonPath jsonPath = new JsonPath(is).using(new JsonPathConfig("ISO-8859-1"));

        // When
        final String firstName = jsonPath.getString("greeting.firstName");
        final String lastName = jsonPath.getString("greeting.lastName");

        // Then
        assertThat(firstName, containsString("?%#??"));
        assertThat(lastName, containsString("`?"));
    }

    @Test
    void reads_files_with_the_instance_charset_and_releases_them(@TempDir Path directory) throws IOException {
        Path file = directory.resolve("greeting.json");
        Files.write(file, greetingInLatin1());

        JsonPath json = JsonPath.from(file.toFile()).using(new JsonPathConfig("ISO-8859-1"));

        assertThat(json.getString("greeting"), equalTo("Grüße"));
        Files.delete(file);
        assertThat(json.getString("greeting"), equalTo("Grüße"));
    }

    @Test
    void reads_input_streams_with_the_instance_charset_without_closing_them() {
        TrackingStream stream = new TrackingStream(greetingInLatin1());
        JsonPath json = JsonPath.from(stream).using(new JsonPathConfig("ISO-8859-1"));

        assertThat(json.<String>getJsonObject("greeting"), equalTo("Grüße"));
        assertFalse(stream.closed);
    }

    @Test
    void reads_urls_with_the_instance_charset_and_closes_the_stream() throws IOException {
        TrackingStream stream = new TrackingStream(greetingInLatin1());
        JsonPath json = JsonPath.from(urlReading(stream)).using(new JsonPathConfig("ISO-8859-1"));

        assertThat(json.getString("greeting"), equalTo("Grüße"));
        assertTrue(stream.closed);
    }

    @Test
    void closes_the_url_stream_when_parsing_fails() throws IOException {
        TrackingStream stream = new TrackingStream(new byte[] {'!'});
        JsonPath json = JsonPath.from(urlReading(stream));

        assertThrows(JsonPathException.class, () -> json.getString("greeting"));
        assertTrue(stream.closed);
    }

    @Test
    void keeps_the_caller_input_stream_open_when_the_charset_is_invalid() {
        TrackingStream stream = new TrackingStream(greetingInLatin1());
        JsonPath json = JsonPath.from(stream).using(new JsonPathConfig("not-a-charset"));

        assertThrows(JsonPathException.class, () -> json.getString("greeting"));
        assertFalse(stream.closed);
    }

    @Test
    void keeps_the_caller_reader_open() {
        StringReader reader = new StringReader("{\"greeting\":\"Grüße\"}");
        JsonPath json = JsonPath.from(reader).using(new JsonPathConfig("not-a-charset"));

        assertThat(json.getString("greeting"), equalTo("Grüße"));
        assertDoesNotThrow(() -> { reader.read(); });
    }

    private static byte[] greetingInLatin1() {
        return "{\"greeting\":\"Grüße\"}".getBytes(StandardCharsets.ISO_8859_1);
    }

    private static URL urlReading(InputStream stream) throws IOException {
        return new URL(null, "test:greeting", new URLStreamHandler() {
            @Override
            protected URLConnection openConnection(URL url) {
                return new URLConnection(url) {
                    @Override
                    public void connect() {
                    }

                    @Override
                    public InputStream getInputStream() {
                        return stream;
                    }
                };
            }
        });
    }

    private static class TrackingStream extends ByteArrayInputStream {
        private boolean closed;

        TrackingStream(byte[] body) {
            super(body);
        }

        @Override
        public void close() {
            closed = true;
        }
    }

}
