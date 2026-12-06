package dev.devpath.identity;

import static org.assertj.core.api.Assertions.assertThat;

import dev.devpath.identity.token.TokenCodec;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class TokenCodecTest {

    @Test
    void newTokensAreValidAndDistinct() {
        String a = TokenCodec.newToken();
        assertThat(a).hasSize(43);
        assertThat(TokenCodec.looksValid(a)).isTrue();
        assertThat(TokenCodec.newToken()).isNotEqualTo(a);
    }

    @Test
    void hashIsStableAndNotTheToken() {
        String token = TokenCodec.newToken();
        assertThat(TokenCodec.hash(token))
                .isEqualTo(TokenCodec.hash(token))
                .hasSize(64)
                .isNotEqualTo(token);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(
            strings = {
                " ",
                "short",
                "has spaces has spaces has spaces has spaces ",
                "ünïcödé-ünïcödé-ünïcödé-ünïcödé-ünïcödé",
                "../../etc/passwd"
            })
    void rejectsAnythingThatCannotBeAToken(String value) {
        assertThat(TokenCodec.looksValid(value)).isFalse();
    }

    @Test
    void rejectsHugeInput() {
        assertThat(TokenCodec.looksValid("a".repeat(1_000_000))).isFalse();
    }
}
