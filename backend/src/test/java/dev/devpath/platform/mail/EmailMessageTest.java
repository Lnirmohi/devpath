package dev.devpath.platform.mail;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class EmailMessageTest {

    @Test
    void acceptsAValidMessage() {
        EmailMessage m = new EmailMessage("a@example.com", "Hi", "text", "<p>html</p>");
        assertThat(m.to()).isEqualTo("a@example.com");
    }

    @Test
    void acceptsUnicodeInSubjectAndBodies() {
        assertThatCode(() -> new EmailMessage("a@example.com", "Grüße 日本語 🚀", "Zoë", "<p>Zoë</p>"))
                .doesNotThrowAnyException();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"  ", "plain", "a@b", "@example.com", "a@@example.com", "a b@example.com", "<a@b.com>"})
    void rejectsBlankOrMalformedRecipient(String to) {
        assertThatThrownBy(() -> new EmailMessage(to, "Hi", "t", "h")).isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"a@example.com\r\nBcc: evil@example.com", "a@example.com\nBcc: x@y.com", "a@example.com\r"})
    void rejectsLineBreaksInRecipient(String to) {
        assertThatThrownBy(() -> new EmailMessage(to, "Hi", "t", "h"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("line breaks");
    }

    @ParameterizedTest
    @ValueSource(strings = {"Hi\r\nBcc: evil@example.com", "Hi\nthere", "Hi\rthere"})
    void rejectsLineBreaksInSubject(String subject) {
        assertThatThrownBy(() -> new EmailMessage("a@example.com", subject, "t", "h"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("line breaks");
    }

    @Test
    void rejectsBlankSubjectAndBodies() {
        assertThatThrownBy(() -> new EmailMessage("a@example.com", " ", "t", "h"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new EmailMessage("a@example.com", "s", "", "h"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new EmailMessage("a@example.com", "s", "t", null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsHugeInput() {
        String huge = "x".repeat(EmailMessage.MAX_BODY_LENGTH + 1);
        assertThatThrownBy(() -> new EmailMessage("a@example.com", "s", huge, "h"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new EmailMessage("a@example.com", "s", "t", huge))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new EmailMessage("a@example.com", "x".repeat(201), "t", "h"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new EmailMessage("x".repeat(250) + "@example.com", "s", "t", "h"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void acceptsBodiesAtTheLimit() {
        String max = "x".repeat(EmailMessage.MAX_BODY_LENGTH);
        assertThatCode(() -> new EmailMessage("a@example.com", "s", max, max)).doesNotThrowAnyException();
    }
}
