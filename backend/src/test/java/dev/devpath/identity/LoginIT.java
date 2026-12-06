package dev.devpath.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.devpath.IntegrationTest;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@IntegrationTest
class LoginIT {

    private static final String PASSWORD = "a-long-enough-passphrase";
    private static final String ORIGIN = "http://localhost:5173";
    private static final String CHROME_ON_WINDOWS =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/130.0 Safari/537.36";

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
        mvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"unverified@example.com\",\"password\":\"" + PASSWORD + "\"}"));
        jdbc.update("update users set email_verified_at = now() where email = 'ada@example.com'");
    }

    private static MockHttpServletRequestBuilder guarded(MockHttpServletRequestBuilder request) {
        return request.header("Origin", ORIGIN).header("X-DevPath-CSRF", "1");
    }

    private ResultActions login(String email, String password) throws Exception {
        return mvc.perform(guarded(post("/api/auth/login"))
                .header("User-Agent", CHROME_ON_WINDOWS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(java.util.Map.of("email", email, "password", password))));
    }

    @Test
    void loginIssuesAnAccessTokenAndASecureRefreshCookie() throws Exception {
        MvcResult result = login("Ada@Example.com", PASSWORD)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(600))
                .andExpect(jsonPath("$.user.email").value("ada@example.com"))
                .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-store")))
                .andReturn();

        String cookie = result.getResponse().getHeader("Set-Cookie");
        assertThat(cookie)
                .startsWith("__Secure-refresh=")
                .contains("Path=/api/auth", "HttpOnly", "Secure", "SameSite=Strict", "Max-Age=2592000");
        // The body never contains the refresh token.
        assertThat(result.getResponse().getContentAsString()).doesNotContain(cookieValue(cookie));
        // Only a hash is stored.
        assertThat(jdbc.queryForObject(
                        "select count(*) from refresh_tokens where token_hash = ?", Integer.class, cookieValue(cookie)))
                .isZero();
        assertThat(jdbc.queryForObject("select device_label from auth_sessions", String.class))
                .isEqualTo("Chrome on Windows");
        assertThat(jdbc.queryForList("select type from auth_events order by created_at", String.class))
                .contains("LOGIN");
    }

    private static String cookieValue(String setCookie) {
        return setCookie.substring(setCookie.indexOf('=') + 1, setCookie.indexOf(';'));
    }

    @Test
    void theAccessTokenOpensMeAndCarriesTheSessionId() throws Exception {
        JsonNode body = json.readTree(
                login("ada@example.com", PASSWORD).andReturn().getResponse().getContentAsString());
        String token = body.get("accessToken").asString();

        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("ada@example.com"))
                .andExpect(jsonPath("$.emailVerified").value(true));

        String payload = new String(java.util.Base64.getUrlDecoder().decode(token.split("\\.")[1]));
        String header = new String(java.util.Base64.getUrlDecoder().decode(token.split("\\.")[0]));
        UuidCheck.assertSessionClaim(
                json.readTree(payload), jdbc.queryForObject("select id from auth_sessions", String.class));
        assertThat(json.readTree(payload).get("membership_version").asInt()).isZero();
        assertThat(header).contains("\"HS256\"").contains("\"kid\"");
    }

    private static final class UuidCheck {
        static void assertSessionClaim(JsonNode claims, String sessionId) {
            assertThat(claims.get("sid").asString()).isEqualTo(sessionId);
        }
    }

    @Test
    void meNeedsAValidToken() throws Exception {
        mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer not-a-token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void aTamperedTokenIsRejected() throws Exception {
        String token = json.readTree(login("ada@example.com", PASSWORD)
                        .andReturn()
                        .getResponse()
                        .getContentAsString())
                .get("accessToken")
                .asString();
        String[] parts = token.split("\\.");
        String forgedClaims = java.util.Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(
                        "{\"sub\":\"00000000-0000-0000-0000-000000000000\",\"iss\":\"devpath\",\"exp\":4102444800}"
                                .getBytes());
        mvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + parts[0] + "." + forgedClaims + "." + parts[2]))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void everyFailureGivesTheSameAnswer() throws Exception {
        List<String> bodies = new java.util.ArrayList<>();
        for (String[] attempt : new String[][] {
            {"nobody@example.com", PASSWORD}, // unknown address
            {"ada@example.com", "the-wrong-passphrase"}, // wrong password
            {"unverified@example.com", PASSWORD}, // right password, not verified
            {"not-an-email", PASSWORD}, // malformed address
            {"ada@example.com", "x".repeat(500)} // far too long
        }) {
            MvcResult result = login(attempt[0], attempt[1])
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"))
                    .andReturn();
            assertThat(result.getResponse().getHeader("Set-Cookie")).isNull();
            JsonNode problem = json.readTree(result.getResponse().getContentAsString());
            bodies.add(problem.get("status").asInt() + problem.get("detail").asString());
        }
        assertThat(bodies).containsOnly("401Invalid email or password.");
        assertThat(jdbc.queryForObject("select count(*) from auth_sessions", Integer.class))
                .isZero();
    }

    @Test
    void aLockedAccountCannotSignIn() throws Exception {
        jdbc.update("update users set locked_until = now() + interval '1 hour' where email = 'ada@example.com'");
        login("ada@example.com", PASSWORD).andExpect(status().isUnauthorized());
    }

    @Test
    void failedLoginsForARealAccountAreLoggedWithoutTheEmail() throws Exception {
        login("ada@example.com", "the-wrong-passphrase").andExpect(status().isUnauthorized());
        login("nobody@example.com", "the-wrong-passphrase").andExpect(status().isUnauthorized());
        assertThat(jdbc.queryForList("select type from auth_events where type like 'LOGIN%'", String.class))
                .containsExactly("LOGIN_FAILED");
    }

    @Test
    void missingFieldsAreAValidationError() throws Exception {
        mvc.perform(guarded(post("/api/auth/login"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
        mvc.perform(guarded(post("/api/auth/login"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("not json"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void parallelLoginsEachGetTheirOwnSession() {
        List<CompletableFuture<Void>> runs = java.util.stream.IntStream.range(0, 4)
                .mapToObj(i -> CompletableFuture.runAsync(() -> {
                    try {
                        login("ada@example.com", PASSWORD).andExpect(status().isOk());
                    } catch (Exception e) {
                        throw new IllegalStateException(e);
                    }
                }))
                .toList();
        runs.forEach(CompletableFuture::join);
        assertThat(jdbc.queryForObject("select count(distinct id) from auth_sessions", Integer.class))
                .isEqualTo(4);
        assertThat(jdbc.queryForObject("select count(distinct token_hash) from refresh_tokens", Integer.class))
                .isEqualTo(4);
    }

    // --- Cookie endpoint guard (ADR-0012, ADR-0018) ---

    @Test
    void loginWithoutTheCsrfHeaderIsRefused() throws Exception {
        mvc.perform(post("/api/auth/login")
                        .header("Origin", ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"ada@example.com\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        assertThat(jdbc.queryForObject("select count(*) from auth_sessions", Integer.class))
                .isZero();
    }

    @ParameterizedTest
    @ValueSource(
            strings = {"https://evil.example", "null", "http://localhost:5174", "http://localhost:5173.evil.example", ""
            })
    void loginFromAnotherOriginIsRefused(String origin) throws Exception {
        MockHttpServletRequestBuilder request = post("/api/auth/login")
                .header("X-DevPath-CSRF", "1")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"ada@example.com\",\"password\":\"" + PASSWORD + "\"}");
        mvc.perform(origin.isEmpty() ? request : request.header("Origin", origin))
                .andExpect(status().isForbidden());
    }

    @Test
    void theCsrfHeaderMustBeExactlyOne() throws Exception {
        mvc.perform(post("/api/auth/login")
                        .header("Origin", ORIGIN)
                        .header("X-DevPath-CSRF", "0")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"ada@example.com\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void aStaleBearerTokenDoesNotBlockLogin() throws Exception {
        mvc.perform(guarded(post("/api/auth/login"))
                        .header("Authorization", "Bearer expired-or-garbage")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"ada@example.com\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void signUpDoesNotNeedTheCsrfHeader() throws Exception {
        mvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"new@example.com\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isAccepted());
    }
}
