package dev.devpath.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import dev.devpath.IntegrationTest;
import jakarta.servlet.http.Cookie;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.json.JsonMapper;

/** The grace comparison is strict, so a grace of zero turns the window off (ADR-0029). */
@IntegrationTest
@TestPropertySource(properties = "devpath.auth.refresh-grace=PT0S")
class RefreshGraceZeroIT {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    JsonMapper json;

    @Test
    void withNoGraceASecondUseIsReuse() throws Exception {
        jdbc.update("delete from outbox_events");
        jdbc.update("delete from auth_events");
        jdbc.update("delete from users");
        mvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"grace@example.com\",\"password\":\"a-long-enough-passphrase\"}"));
        jdbc.update("update users set email_verified_at = now() where email = 'grace@example.com'");
        String setCookie = mvc.perform(post("/api/auth/login")
                        .header("Origin", "http://localhost:5173")
                        .header("X-DevPath-CSRF", "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(
                                Map.of("email", "grace@example.com", "password", "a-long-enough-passphrase"))))
                .andReturn()
                .getResponse()
                .getHeader("Set-Cookie");
        String token = setCookie.substring(setCookie.indexOf('=') + 1, setCookie.indexOf(';'));

        int first = refresh(token);
        int second = refresh(token);

        assertThat(first).isEqualTo(200);
        assertThat(second).isEqualTo(401);
        assertThat(jdbc.queryForObject("select count(*) from auth_sessions where revoked_at is not null", Long.class))
                .isEqualTo(1);
    }

    private int refresh(String token) throws Exception {
        return mvc.perform(post("/api/auth/refresh")
                        .header("Origin", "http://localhost:5173")
                        .header("X-DevPath-CSRF", "1")
                        .cookie(new Cookie("__Secure-refresh", token)))
                .andReturn()
                .getResponse()
                .getStatus();
    }
}
