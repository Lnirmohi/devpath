package dev.devpath.identity;

import static org.assertj.core.api.Assertions.assertThat;

import dev.devpath.identity.account.EmailAddress;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class EmailAddressTest {

    @Test
    void trimsAndLowercases() {
        assertThat(EmailAddress.normalize("  Dev.User@Example.COM ")).contains("dev.user@example.com");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(
            strings = {
                " ",
                "plain",
                "a@b",
                "@example.com",
                "a@@example.com",
                "a b@example.com",
                "a@exa mple.com",
                "a\n@example.com",
                "a@example.com\r\nBcc: x@y.zz"
            })
    void rejectsMalformed(String value) {
        assertThat(EmailAddress.normalize(value)).isEmpty();
    }

    @Test
    void rejectsOverlongAddresses() {
        assertThat(EmailAddress.normalize("a".repeat(250) + "@example.com")).isEmpty();
        assertThat(EmailAddress.normalize("a".repeat(65) + "@example.com")).isEmpty();
    }

    @Test
    void acceptsInternationalAddresses() {
        assertThat(EmailAddress.normalize("józef@exämple.pl")).contains("józef@exämple.pl");
    }
}
