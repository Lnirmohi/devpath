package dev.devpath.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.devpath.IntegrationTest;
import jakarta.servlet.http.Cookie;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Refresh rotation, the grace window, reuse detection and logout (ADR-0029). */
@IntegrationTest
class RefreshIT {

    private static final String PASSWORD = "a-long-enough-passphrase";
    private static final String ORIGIN = "http://localhost:5173";
    private static final String COOKIE = "__Secure-refresh";

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    JsonMapper json;

    @BeforeEach
    void clean() throws Exception {
        jdbc.update("delete from outbox_events");
        jdbc.update("delete from auth_events");
        jdbc.update("delete from users"); // sessions and refresh tokens go with it
        mvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"ada@example.com\",\"password\":\"" + PASSWORD + "\"}"));
        jdbc.update("update users set email_verified_at = now() where email = 'ada@example.com'");
    }

    private static MockHttpServletRequestBuilder guarded(MockHttpServletRequestBuilder request) {
        return request.header("Origin", ORIGIN).header("X-DevPath-CSRF", "1");
    }

    /** Signs in and returns the raw refresh token from the cookie. */
    private String login() throws Exception {
        MockHttpServletResponse response = mvc.perform(guarded(post("/api/auth/login"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", "ada@example.com", "password", PASSWORD))))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse();
        return cookieValue(response.getHeader("Set-Cookie"));
    }

    private static String cookieValue(String setCookie) {
        return setCookie.substring(setCookie.indexOf('=') + 1, setCookie.indexOf(';'));
    }

    private MockHttpServletResponse refresh(String token) throws Exception {
        MockHttpServletRequestBuilder request = guarded(post("/api/auth/refresh"));
        if (token != null) {
            request.cookie(new Cookie(COOKIE, token));
        }
        return mvc.perform(request).andReturn().getResponse();
    }

    private MockHttpServletResponse logout(String token) throws Exception {
        MockHttpServletRequestBuilder request = guarded(post("/api/auth/logout"));
        if (token != null) {
            request.cookie(new Cookie(COOKIE, token));
        }
        return mvc.perform(request).andReturn().getResponse();
    }

    private long count(String sql, Object... args) {
        Long value = jdbc.queryForObject(sql, Long.class, args);
        return value == null ? 0 : value;
    }

    @Test
    void refreshRotatesTheTokenWithinTheSameFamily() throws Exception {
        String first = login();
        jdbc.update("update auth_sessions set last_seen_at = now() - interval '1 hour'");

        MockHttpServletResponse response = refresh(first);

        assertThat(response.getStatus()).isEqualTo(200);
        JsonNode body = json.readTree(response.getContentAsString());
        assertThat(body.get("tokenType").asString()).isEqualTo("Bearer");
        assertThat(body.get("expiresIn").asInt()).isEqualTo(600);
        String setCookie = response.getHeader("Set-Cookie");
        assertThat(setCookie)
                .startsWith(COOKIE + "=")
                .contains("Path=/api/auth", "HttpOnly", "Secure", "SameSite=Strict", "Max-Age=2592000");
        String second = cookieValue(setCookie);
        assertThat(second).isNotEqualTo(first);
        assertThat(response.getContentAsString()).doesNotContain(second);

        assertThat(count("select count(*) from refresh_tokens")).isEqualTo(2);
        assertThat(count("select count(*) from refresh_tokens where used_at is not null"))
                .isEqualTo(1);
        assertThat(count("select count(distinct family_id) from refresh_tokens"))
                .isEqualTo(1);
        assertThat(count("select count(*) from refresh_tokens where parent_id is not null"))
                .isEqualTo(1);
        assertThat(count("select count(*) from refresh_tokens where token_hash = ?", second))
                .isZero(); // only the hash is stored
        assertThat(count("select count(*) from auth_sessions where last_seen_at > now() - interval '1 minute'"))
                .isEqualTo(1);

        // The new access token works, and the new cookie refreshes again.
        mvc.perform(get("/api/auth/me")
                        .header(
                                "Authorization",
                                "Bearer " + body.get("accessToken").asString()))
                .andExpect(status().isOk());
        assertThat(refresh(second).getStatus()).isEqualTo(200);
    }

    @Test
    void twoTabsRefreshingAtOnceStaySignedIn() throws Exception {
        for (int round = 0; round < 5; round++) {
            clean();
            String token = login();

            List<CompletableFuture<MockHttpServletResponse>> calls = new ArrayList<>();
            for (int i = 0; i < 6; i++) {
                calls.add(CompletableFuture.supplyAsync(() -> {
                    try {
                        return refresh(token);
                    } catch (Exception e) {
                        throw new IllegalStateException(e);
                    }
                }));
            }
            List<MockHttpServletResponse> responses =
                    calls.stream().map(CompletableFuture::join).toList();

            assertThat(responses).allSatisfy(r -> assertThat(r.getStatus()).isEqualTo(200));
            assertThat(responses.stream().filter(r -> r.getHeader("Set-Cookie") != null))
                    .hasSize(1); // one winner rotates; the others get an access token only
            assertThat(count("select count(*) from refresh_tokens")).isEqualTo(2);
            assertThat(count("select count(*) from auth_sessions where revoked_at is not null"))
                    .isZero();
        }
    }

    @Test
    void aSecondUseInsideTheGraceWindowGetsAnAccessTokenOnlyAndDoesNotMoveLastSeen() throws Exception {
        String first = login();
        assertThat(refresh(first).getStatus()).isEqualTo(200);
        jdbc.update("update auth_sessions set last_seen_at = now() - interval '1 hour'");

        MockHttpServletResponse replay = refresh(first);

        assertThat(replay.getStatus()).isEqualTo(200);
        assertThat(replay.getHeader("Set-Cookie")).isNull();
        assertThat(json.readTree(replay.getContentAsString()).get("accessToken").asString())
                .isNotBlank();
        assertThat(count("select count(*) from refresh_tokens")).isEqualTo(2);
        assertThat(count("select count(*) from auth_sessions where last_seen_at < now() - interval '30 minutes'"))
                .isEqualTo(1);
    }

    @Test
    void aUsedTokenAfterTheGraceWindowRevokesTheWholeSession() throws Exception {
        String first = login();
        String second = cookieValue(refresh(first).getHeader("Set-Cookie"));
        jdbc.update("update refresh_tokens set used_at = now() - interval '11 seconds' where parent_id is null");

        MockHttpServletResponse replay = refresh(first);

        assertThat(replay.getStatus()).isEqualTo(401);
        assertThat(json.readTree(replay.getContentAsString()).get("code").asString())
                .isEqualTo("INVALID_REFRESH");
        assertThat(replay.getHeader("Set-Cookie")).startsWith(COOKIE + "=;").contains("Max-Age=0");
        // The revoke is committed even though the request failed.
        assertThat(count("select count(*) from auth_sessions where revoked_at is not null"))
                .isEqualTo(1);
        assertThat(count("select count(*) from refresh_tokens where revoked_at is null"))
                .isZero();
        assertThat(jdbc.queryForList("select type from auth_events", String.class))
                .contains("REFRESH_REUSE");
        // The child token died with the family.
        assertThat(refresh(second).getStatus()).isEqualTo(401);
    }

    @Test
    void everyKindOfFailureLooksTheSame() throws Exception {
        String unknown = login(); // well-formed, but its row is deleted below
        jdbc.update("delete from refresh_tokens");

        String expired = login();
        jdbc.update(
                "update refresh_tokens set expires_at = now() - interval '1 minute' where token_hash = ?",
                hashOf(expired));
        String revokedToken = login();
        jdbc.update("update refresh_tokens set revoked_at = now() where token_hash = ?", hashOf(revokedToken));
        String revokedSession = login(); // a live token on a revoked session
        jdbc.update(
                "update auth_sessions set revoked_at = now() where id = (select session_id from refresh_tokens where token_hash = ?)",
                hashOf(revokedSession));
        String replayed = login(); // rotated, then shown again after the grace window
        refresh(replayed);
        jdbc.update(
                "update refresh_tokens set used_at = now() - interval '11 seconds' where token_hash = ?",
                hashOf(replayed));

        List<MockHttpServletResponse> failures = List.of(
                refresh(null),
                refresh("x"),
                refresh("A".repeat(43)),
                refresh(unknown),
                refresh(expired),
                refresh(revokedToken),
                refresh(revokedSession),
                refresh(replayed));

        // The reuse case really took the revoke path, so the comparison below includes it.
        assertThat(jdbc.queryForList("select type from auth_events", String.class))
                .contains("REFRESH_REUSE");
        MockHttpServletResponse first = failures.get(0);
        assertThat(failures).allSatisfy(response -> {
            assertThat(response.getStatus()).isEqualTo(401);
            assertThat(response.getHeader("Set-Cookie")).isEqualTo(first.getHeader("Set-Cookie"));
            assertThat(response.getContentType()).isEqualTo(first.getContentType());
            // The whole body is the same, apart from the per-request id, not just the code and detail.
            assertThat(withoutRequestId(response)).isEqualTo(withoutRequestId(first));
            assertThat(json.readTree(response.getContentAsString()).get("code").asString())
                    .isEqualTo("INVALID_REFRESH");
        });
    }

    @Test
    void aRevokedOrExpiredTokenInsideTheGraceWindowGetsNoGraceAnswer() throws Exception {
        String first = login();
        assertThat(refresh(first).getStatus()).isEqualTo(200); // first is now "just used"
        jdbc.update("update refresh_tokens set revoked_at = now() where parent_id is null");
        assertThat(refresh(first).getStatus()).isEqualTo(401);

        clean();
        String other = login();
        assertThat(refresh(other).getStatus()).isEqualTo(200);
        jdbc.update("update refresh_tokens set expires_at = now() - interval '1 second' where parent_id is null");
        assertThat(refresh(other).getStatus()).isEqualTo(401);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/auth/refresh", "/api/auth/logout"})
    void theCookieEndpointsNeedTheCustomHeaderAndAnAllowedOrigin(String path) throws Exception {
        String token = login();
        mvc.perform(post(path).header("Origin", ORIGIN).cookie(new Cookie(COOKIE, token)))
                .andExpect(status().isForbidden());
        mvc.perform(post(path).header("X-DevPath-CSRF", "1").cookie(new Cookie(COOKIE, token)))
                .andExpect(status().isForbidden());
        mvc.perform(post(path)
                        .header("Origin", "https://evil.example")
                        .header("X-DevPath-CSRF", "1")
                        .cookie(new Cookie(COOKIE, token)))
                .andExpect(status().isForbidden());
        assertThat(count("select count(*) from refresh_tokens where used_at is not null"))
                .isZero(); // nothing ran
    }

    @Test
    void logoutEndsTheSessionAndIsHarmlessToRepeat() throws Exception {
        String token = login();

        MockHttpServletResponse first = logout(token);

        assertThat(first.getStatus()).isEqualTo(204);
        assertThat(first.getHeader("Set-Cookie")).startsWith(COOKIE + "=;").contains("Max-Age=0", "Path=/api/auth");
        assertThat(count("select count(*) from auth_sessions where revoked_at is not null"))
                .isEqualTo(1);
        assertThat(count("select count(*) from refresh_tokens where revoked_at is null"))
                .isZero();
        assertThat(refresh(token).getStatus()).isEqualTo(401);

        assertThat(logout(token).getStatus()).isEqualTo(204);
        assertThat(logout(null).getStatus()).isEqualTo(204);
        assertThat(logout("x").getStatus()).isEqualTo(204);
        assertThat(count("select count(*) from auth_events where type = 'LOGOUT'"))
                .isEqualTo(1);
    }

    @Test
    void aLogoutRacingARefreshLeavesNoLiveToken() throws Exception {
        int refreshWon = 0;
        int refreshLost = 0;
        for (int round = 0; round < 10; round++) {
            clean();
            String token = login();
            CompletableFuture<MockHttpServletResponse> refresh = CompletableFuture.supplyAsync(() -> {
                try {
                    return refresh(token);
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            });
            CompletableFuture<MockHttpServletResponse> logout = CompletableFuture.supplyAsync(() -> {
                try {
                    return logout(token);
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            });
            MockHttpServletResponse refreshed = refresh.join();
            assertThat(logout.join().getStatus()).isEqualTo(204);

            assertThat(count("select count(*) from auth_sessions where revoked_at is null"))
                    .isZero();
            assertThat(count("select count(*) from refresh_tokens where revoked_at is null"))
                    .isZero();
            // The answer agrees with what was stored: a winning refresh left a child (revoked by the logout),
            // a losing one left none.
            if (refreshed.getStatus() == 200) {
                refreshWon++;
                assertThat(count("select count(*) from refresh_tokens")).isEqualTo(2);
            } else {
                refreshLost++;
                assertThat(refreshed.getStatus()).isEqualTo(401);
                assertThat(count("select count(*) from refresh_tokens")).isEqualTo(1);
            }
        }
        assertThat(refreshWon + refreshLost).isEqualTo(10);
    }

    private JsonNode withoutRequestId(MockHttpServletResponse response) throws Exception {
        tools.jackson.databind.node.ObjectNode body =
                (tools.jackson.databind.node.ObjectNode) json.readTree(response.getContentAsString());
        body.remove("requestId");
        return body;
    }

    private static String hashOf(String token) {
        return dev.devpath.identity.token.TokenCodec.hash(token);
    }
}
