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

package io.restassured.openrewrite;

import org.junit.jupiter.api.Test;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static io.restassured.openrewrite.BuildTestSupport.VERSION;
import static io.restassured.openrewrite.BuildTestSupport.gradleProject;
import static org.openrewrite.gradle.Assertions.buildGradleKts;
import static org.openrewrite.java.Assertions.mavenProject;
import static org.openrewrite.kotlin.Assertions.kotlin;
import static org.openrewrite.kotlin.Assertions.srcTestKotlin;

class KotlinMigrationTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        RecipeTestSupport.defaults(spec);
        BuildTestSupport.offlineRepository(spec);
        spec.recipeFromResources("io.restassured.UpgradeToRestAssured7");
    }

    @Test
    void upgrades_gradle_kotlin_build_and_migrates_kotlin_dsl_root_path_methods() {
        rewriteRun(
                RecipeTestSupport::defaultsWithRestAssured6RootPathMethods,
                mavenProject("app",
                        buildGradleKts(
                                """
                                plugins {
                                    kotlin("jvm") version "2.1.0"
                                }

                                dependencies {
                                    testImplementation("io.rest-assured:rest-assured:6.3.0")
                                    testImplementation("io.rest-assured:kotlin-extensions:6.3.0")
                                }
                                """,
                                """
                                plugins {
                                    kotlin("jvm") version "2.1.0"
                                }

                                dependencies {
                                    testImplementation("io.rest-assured:json-path-gpath:%1$s")
                                    testImplementation("io.rest-assured:rest-assured:%1$s")
                                    testImplementation("io.rest-assured:kotlin-extensions:%1$s")
                                }
                                """.formatted(VERSION),
                                spec -> spec.markers(gradleProject(
                                        "io.rest-assured:rest-assured:6.3.0",
                                        "io.rest-assured:kotlin-extensions:6.3.0"))
                        ),
                        srcTestKotlin(
                                kotlin(
                                        """
                                        import io.restassured.module.kotlin.extensions.Extract
                                        import io.restassured.module.kotlin.extensions.Given
                                        import io.restassured.module.kotlin.extensions.Then
                                        import io.restassured.module.kotlin.extensions.When
                                        import org.hamcrest.Matchers.equalTo

                                        class GreetingTest {
                                            fun greets(): String {
                                                return Given {
                                                    port(8080)
                                                    header("Accept", "application/json")
                                                } When {
                                                    get("/greeting")
                                                } Then {
                                                    statusCode(200)
                                                    root("greeting")
                                                    body("firstName", equalTo("John"))
                                                    noRoot()
                                                } Extract {
                                                    path("greeting.firstName")
                                                }
                                            }
                                        }
                                        """,
                                        """
                                        import io.restassured.module.kotlin.extensions.Extract
                                        import io.restassured.module.kotlin.extensions.Given
                                        import io.restassured.module.kotlin.extensions.Then
                                        import io.restassured.module.kotlin.extensions.When
                                        import org.hamcrest.Matchers.equalTo

                                        class GreetingTest {
                                            fun greets(): String {
                                                return Given {
                                                    port(8080)
                                                    header("Accept", "application/json")
                                                } When {
                                                    get("/greeting")
                                                } Then {
                                                    statusCode(200)
                                                    rootPath("greeting")
                                                    body("firstName", equalTo("John"))
                                                    noRootPath()
                                                } Extract {
                                                    path("greeting.firstName")
                                                }
                                            }
                                        }
                                        """
                                )
                        )
                )
        );
    }

    @Test
    void adds_xml_path_gpath_when_kotlin_dsl_extracts_xml_path() {
        rewriteRun(
                mavenProject("app",
                        buildGradleKts(
                                """
                                plugins {
                                    kotlin("jvm") version "2.1.0"
                                }

                                dependencies {
                                    testImplementation("io.rest-assured:rest-assured:6.3.0")
                                    testImplementation("io.rest-assured:kotlin-extensions:6.3.0")
                                }
                                """,
                                """
                                plugins {
                                    kotlin("jvm") version "2.1.0"
                                }

                                dependencies {
                                    testImplementation("io.rest-assured:rest-assured:%1$s")
                                    testImplementation("io.rest-assured:xml-path-gpath:%1$s")
                                    testImplementation("io.rest-assured:kotlin-extensions:%1$s")
                                }
                                """.formatted(VERSION),
                                spec -> spec.markers(gradleProject(
                                        "io.rest-assured:rest-assured:6.3.0",
                                        "io.rest-assured:kotlin-extensions:6.3.0"))
                        ),
                        srcTestKotlin(
                                kotlin(
                                        """
                                        import io.restassured.module.kotlin.extensions.Extract
                                        import io.restassured.module.kotlin.extensions.When

                                        class XmlTest {
                                            fun title(): String {
                                                val xml = When {
                                                    get("/book")
                                                } Extract {
                                                    xmlPath()
                                                }
                                                return xml.getString("book.title")
                                            }
                                        }
                                        """
                                )
                        )
                )
        );
    }

    @Test
    void migrates_http_client_and_ssl_config_in_kotlin_dsl() {
        rewriteRun(
                RecipeTestSupport::defaultsWithRestAssured6Configuration,
                kotlin(
                        """
                        import io.restassured.config.HttpClientConfig
                        import io.restassured.config.RestAssuredConfig
                        import io.restassured.config.SSLConfig
                        import io.restassured.module.kotlin.extensions.Given
                        import io.restassured.module.kotlin.extensions.Then
                        import io.restassured.module.kotlin.extensions.When
                        import org.apache.http.client.params.ClientPNames
                        import org.apache.http.client.params.CookiePolicy
                        import org.apache.http.conn.ssl.SSLSocketFactory
                        import org.apache.http.entity.mime.HttpMultipartMode
                        import org.apache.http.params.CoreConnectionPNames
                        import org.apache.http.params.CoreProtocolPNames

                        class ConfigTest {
                            fun configuredRequest(readTimeoutMs: Int, managerTimeoutMs: Long) {
                                val httpConfig = HttpClientConfig.httpClientConfig()
                                    .httpMultipartMode(HttpMultipartMode.BROWSER_COMPATIBLE)
                                    .setParam(CoreConnectionPNames.CONNECTION_TIMEOUT, 5000)
                                    .setParam(CoreConnectionPNames.SO_TIMEOUT, readTimeoutMs)
                                    .setParam(ClientPNames.CONN_MANAGER_TIMEOUT, managerTimeoutMs)
                                    .setParam(ClientPNames.COOKIE_POLICY, CookiePolicy.IGNORE_COOKIES)
                                    .setParam(CoreProtocolPNames.USE_EXPECT_CONTINUE, false)
                                val sslConfig = SSLConfig.sslConfig()
                                    .port(8443)
                                    .x509HostnameVerifier(SSLSocketFactory.ALLOW_ALL_HOSTNAME_VERIFIER)

                                Given {
                                    config(RestAssuredConfig.config().httpClient(httpConfig).sslConfig(sslConfig))
                                } When {
                                    get("/secure")
                                } Then {
                                    statusCode(200)
                                }
                            }
                        }
                        """,
                        """
                        import io.restassured.config.HttpClientConfig
                        import io.restassured.config.MultipartMode
                        import io.restassured.config.RestAssuredConfig
                        import io.restassured.config.SSLConfig
                        import io.restassured.module.kotlin.extensions.Given
                        import io.restassured.module.kotlin.extensions.Then
                        import io.restassured.module.kotlin.extensions.When
                        import org.apache.http.conn.ssl.SSLSocketFactory

                        import java.time.Duration

                        class ConfigTest {
                            fun configuredRequest(readTimeoutMs: Int, managerTimeoutMs: Long) {
                                val httpConfig = HttpClientConfig.httpClientConfig()
                                    .multipartMode(MultipartMode.BROWSER_COMPATIBLE)
                                    .connectTimeout(Duration.ofMillis(5000L))
                                    .readTimeout(Duration.ofMillis(readTimeoutMs.toLong()))
                                    .connectionRequestTimeout(Duration.ofMillis(managerTimeoutMs))
                                    .keepResponseCookies(false)
                                    .expectContinue(false)
                                val sslConfig = SSLConfig.sslConfig()
                                    .hostnameVerifier(SSLSocketFactory.ALLOW_ALL_HOSTNAME_VERIFIER)

                                Given {
                                    config(RestAssuredConfig.config().httpClient(httpConfig).sslConfig(sslConfig))
                                } When {
                                    get("/secure")
                                } Then {
                                    statusCode(200)
                                }
                            }
                        }
                        """
                )
        );
    }

    @Test
    void migrates_moved_types_and_number_return_type_getters_in_kotlin_dsl() {
        rewriteRun(
                RecipeTestSupport::allowingRemovedMethods,
                kotlin(
                        """
                        import io.restassured.authentication.AuthenticationContext
                        import io.restassured.authentication.ContextAuthenticationScheme
                        import io.restassured.config.JsonConfig
                        import io.restassured.config.RestAssuredConfig
                        import io.restassured.module.kotlin.extensions.Given
                        import io.restassured.module.kotlin.extensions.Then
                        import io.restassured.module.kotlin.extensions.When
                        import io.restassured.path.json.config.JsonPathConfig.NumberReturnType

                        class ApiKeyScheme : ContextAuthenticationScheme {
                            override fun authenticate(context: AuthenticationContext) {
                                context.header("X-Api-Key", "secret")
                            }
                        }

                        class NumberTypeTest {
                            fun isBigDecimal(jsonConfig: JsonConfig): Boolean {
                                val current: NumberReturnType = jsonConfig.numberReturnType()
                                Given {
                                    config(RestAssuredConfig.config().jsonConfig(JsonConfig.jsonConfig().numberReturnType(NumberReturnType.BIG_DECIMAL)))
                                } When {
                                    get("/prices")
                                } Then {
                                    statusCode(200)
                                }
                                return current == NumberReturnType.BIG_DECIMAL
                            }
                        }
                        """,
                        """
                        import io.restassured.authentication.AuthenticationContext
                        import io.restassured.authentication.AuthenticationScheme
                        import io.restassured.config.JsonConfig
                        import io.restassured.config.RestAssuredConfig
                        import io.restassured.module.kotlin.extensions.Given
                        import io.restassured.module.kotlin.extensions.Then
                        import io.restassured.module.kotlin.extensions.When
                        import io.restassured.common.config.NumberReturnType

                        class ApiKeyScheme : AuthenticationScheme {
                            override fun authenticate(context: AuthenticationContext) {
                                context.header("X-Api-Key", "secret")
                            }
                        }

                        class NumberTypeTest {
                            fun isBigDecimal(jsonConfig: JsonConfig): Boolean {
                                val current: NumberReturnType = NumberReturnType.valueOf(jsonConfig.numberReturnType().name)
                                Given {
                                    config(RestAssuredConfig.config().jsonConfig(JsonConfig.jsonConfig().numberReturnType(NumberReturnType.BIG_DECIMAL)))
                                } When {
                                    get("/prices")
                                } Then {
                                    statusCode(200)
                                }
                                return current == NumberReturnType.BIG_DECIMAL
                            }
                        }
                        """
                )
        );
    }
}
