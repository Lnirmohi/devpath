package dev.devpath.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.devpath.IntegrationTest;
import dev.devpath.identity.account.UserRepository;
import dev.devpath.identity.token.AuthToken;
import dev.devpath.identity.token.AuthTokenPurpose;
import dev.devpath.identity.token.AuthTokenRepository;
import dev.devpath.identity.token.TokenCodec;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@IntegrationTest
class RegistrationIT {

    private static final String PASSWORD = "a-long-enough-passphrase";

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    UserRepository users;

    @Autowired
    AuthTokenRepository tokens;

    @BeforeEach
    void clean() {
        jdbc.update("delete from outbox_events");
        jdbc.update("delete from auth_events");
        jdbc.update("delete from users");
    }

    private ResultActions register(String email, String password) throws Exception {
        return mvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":" + quote(email) + ",\"password\":" + quote(password) + "}"));
    }

    private ResultActions verify(String token) throws Exception {
        return mvc.perform(post("/api/auth/verify-email")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":" + quote(token) + "}"));
    }

    private static String quote(String value) {
        if (value == null) {
            return "null";
        }
        String escaped = value.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\r", "\\r")
                .replace("\n", "\\n");
        return "\"" + escaped + "\"";
    }

    private List<String> outboxTypes() {
        return jdbc.queryForList("select type from outbox_events order by created_at", String.class);
    }

    @Test
    void newAddressCreatesAnUnverifiedUserAndQueuesAVerificationEmail() throws Exception {
        register("New.Person@Example.com", PASSWORD).andExpect(status().isAccepted());

        var user = users.findByEmail("new.person@example.com").orElseThrow();
        assertThat(user.isEmailVerified()).isFalse();
        assertThat(user.getPasswordHash()).startsWith("$argon2id$").doesNotContain(PASSWORD);
        assertThat(outboxTypes()).containsExactly("identity.verify-email");
        assertThat(jdbc.queryForList("select type from auth_events", String.class))
                .containsExactly("SIGN_UP");
    }

    @Test
    void existingAddressGetsTheSameAnswerAndNothingChanges() throws Exception {
        String first =
                register("same@example.com", PASSWORD).andReturn().getResponse().getContentAsString();
        users.findByEmail("same@example.com")
                .ifPresent(u -> jdbc.update("update users set email_verified_at = now() where id = ?", u.getId()));
        String hashBefore = users.findByEmail("same@example.com").orElseThrow().getPasswordHash();
        jdbc.update("update outbox_events set created_at = now() - interval '1 hour'");

        String second = register("SAME@example.com", "another-long-passphrase")
                .andExpect(status().isAccepted())
                .andReturn()
                .getResponse()
                .getContentAsString();

        assertThat(second).isEqualTo(first);
        assertThat(users.count()).isEqualTo(1);
        assertThat(users.findByEmail("same@example.com").orElseThrow().getPasswordHash())
                .isEqualTo(hashBefore);
        assertThat(outboxTypes()).containsExactly("identity.verify-email", "identity.already-registered");
    }

    @Test
    void repeatingSignUpDoesNotFloodAnInbox() throws Exception {
        for (int i = 0; i < 5; i++) {
            register("flood@example.com", PASSWORD).andExpect(status().isAccepted());
        }
        assertThat(outboxTypes()).containsExactly("identity.verify-email");
    }

    @Test
    void simultaneousSignUpsCreateOneUser() throws Exception {
        var calls = IntStream.range(0, 12)
                .mapToObj(i -> CompletableFuture.supplyAsync(() -> {
                    try {
                        return register("race@example.com", PASSWORD)
                                .andReturn()
                                .getResponse()
                                .getStatus();
                    } catch (Exception e) {
                        throw new IllegalStateException(e);
                    }
                }))
                .toList();
        for (var call : calls) {
            assertThat(call.get()).isEqualTo(202);
        }
        assertThat(users.count()).isEqualTo(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "not-an-email", "a@b", "x@y.z\r\nBcc: attacker@example.com"})
    void badAddressesAreRejectedPerField(String email) throws Exception {
        register(email, PASSWORD)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("email"));
        assertThat(users.count()).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "short", "elevenchars"})
    void shortPasswordsAreRejected(String password) throws Exception {
        register("pw@example.com", password)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("password"));
    }

    @Test
    void hugePasswordsAreRejectedBeforeHashing() throws Exception {
        register("huge@example.com", "x".repeat(500))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("password"));
        register("huge@example.com", "x".repeat(2_000_000)).andExpect(status().is4xxClientError());
    }

    @Test
    void breachedPasswordsAreRejected() throws Exception {
        register("pwned@example.com", "breached-passphrase-1")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("password"))
                .andExpect(jsonPath("$.errors[0].message").value(org.hamcrest.Matchers.containsString("breach")));
    }

    @Test
    void missingFieldsAndMalformedBodiesGetProblems() throws Exception {
        mvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        mvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{nope"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/auth/register").contentType(MediaType.TEXT_PLAIN).content("x"))
                .andExpect(status().isUnsupportedMediaType());
    }

    // ---- verification ----

    private String issueToken(String email, Instant expiresAt) {
        var user = users.findByEmail(email).orElseThrow();
        String token = TokenCodec.newToken();
        tokens.save(
                new AuthToken(user.getId(), AuthTokenPurpose.EMAIL_VERIFICATION, TokenCodec.hash(token), expiresAt));
        return token;
    }

    @Test
    void validTokenVerifiesTheEmailOnceOnly() throws Exception {
        register("verify@example.com", PASSWORD).andExpect(status().isAccepted());
        String token = issueToken("verify@example.com", Instant.now().plus(Duration.ofMinutes(30)));

        verify(token).andExpect(status().isNoContent());
        assertThat(users.findByEmail("verify@example.com").orElseThrow().isEmailVerified())
                .isTrue();

        verify(token)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_TOKEN"));
    }

    @Test
    void expiredAndUnknownTokensLookTheSame() throws Exception {
        register("expired@example.com", PASSWORD).andExpect(status().isAccepted());
        String expired = issueToken("expired@example.com", Instant.now().minusSeconds(1));

        String a = verify(expired)
                .andExpect(status().isBadRequest())
                .andReturn()
                .getResponse()
                .getContentAsString();
        String b = verify(TokenCodec.newToken())
                .andExpect(status().isBadRequest())
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertThat(a.replaceAll("\"requestId\":\"[^\"]+\"", ""))
                .isEqualTo(b.replaceAll("\"requestId\":\"[^\"]+\"", ""));
        assertThat(users.findByEmail("expired@example.com").orElseThrow().isEmailVerified())
                .isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "short", "' OR '1'='1", "ünïcödé", "../../x"})
    void malformedTokensAreRejectedWithoutErrors(String token) throws Exception {
        verify(token)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_TOKEN"));
    }

    @Test
    void hugeAndMissingTokensGetProblemResponses() throws Exception {
        verify("a".repeat(100_000)).andExpect(status().isBadRequest());
        verify(null).andExpect(status().isBadRequest());
    }

    @Test
    void aTokenCanOnlyBeUsedOnceWhenTwoRequestsRace() throws Exception {
        register("twice@example.com", PASSWORD).andExpect(status().isAccepted());
        String token = issueToken("twice@example.com", Instant.now().plus(Duration.ofMinutes(30)));
        var calls = IntStream.range(0, 8)
                .mapToObj(i -> CompletableFuture.supplyAsync(() -> {
                    try {
                        return verify(token).andReturn().getResponse().getStatus();
                    } catch (Exception e) {
                        throw new IllegalStateException(e);
                    }
                }))
                .toList();
        long ok = calls.stream()
                .map(CompletableFuture::join)
                .filter(s -> s == 204)
                .count();
        assertThat(ok).isEqualTo(1);
    }

    @Test
    void passwordResetTokensCannotVerifyAnEmail() throws Exception {
        register("purpose@example.com", PASSWORD).andExpect(status().isAccepted());
        var user = users.findByEmail("purpose@example.com").orElseThrow();
        String token = TokenCodec.newToken();
        tokens.save(new AuthToken(
                user.getId(),
                AuthTokenPurpose.PASSWORD_RESET,
                TokenCodec.hash(token),
                Instant.now().plusSeconds(600)));
        verify(token).andExpect(status().isBadRequest());
    }
}
