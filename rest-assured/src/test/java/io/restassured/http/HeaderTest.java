package io.restassured.http;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class HeaderTest {

  @Test
  public void header_has_same_name_as_expected() {
    final Header header1 = new Header("foo", "bar");
    final Header header2 = new Header("Foo", "baz");

    assertThat(header2.hasSameNameAs(header1)).isTrue();
  }

  @Test
  public void header_does_not_have_same_name_as_expected() {
    final Header header1 = new Header("foo", "bar");
    final Header header2 = new Header("bar", "baz");

    assertThat(header2.hasSameNameAs(header1)).isFalse();
  }

  @Test
  public void headers_that_are_equal_have_the_same_hash_code() {
    final Header header1 = new Header("Content-Type", "Text/HTML");
    final Header header2 = new Header("content-type", "text/html");

    assertThat(header1).isEqualTo(header2);
    assertThat(header1.hashCode()).isEqualTo(header2.hashCode());
  }

  @Test
  public void hash_code_folds_the_same_characters_as_equals() {
    // equalsIgnoreCase treats a capital I with a dot and a small dotless i as an i
    for (String name : new String[]{"\u0130d", "\u0131d", "ID"}) {
      final Header header = new Header(name, null);

      assertThat(header).isEqualTo(new Header("id", null));
      assertThat(header.hashCode()).isEqualTo(new Header("id", null).hashCode());
    }
  }
}
