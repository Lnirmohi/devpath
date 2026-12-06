package dev.devpath.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.devpath.IntegrationTest;
import dev.devpath.TestcontainersConfiguration.CapturedEmail;
import dev.devpath.identity.account.UserRepository;
import dev.devpath.platform.mail.EmailDeliveryException;
import dev.devpath.platform.mail.EmailMessage;
import dev.devpath.platform.outbox.OutboxProcessor;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;

/** Sign-up end to end: request, outbox, email, link, verification. */
@IntegrationTest
class EmailFlowIT {

    private static final Pattern TOKEN = Pattern.compile("token=([A-Za-z0-9_-]{43})");

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    UserRepository users;

    @Autowired
    OutboxProcessor outbox;

    @MockitoSpyBean
    CapturedEmail email;

    @BeforeEach
    void clean() {
        jdbc.update("delete from outbox_events");
        jdbc.update("delete from users");
        email.clear();
    }

    private void register(String address) throws Exception {
        mvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + address + "\",\"password\":\"a-long-enough-passphrase\"}"))
                .andExpect(status().isAccepted());
    }

    private String tokenIn(EmailMessage message) {
        Matcher matcher = TOKEN.matcher(message.textBody());
        assertThat(matcher.find()).isTrue();
        return matcher.group(1);
    }

    @Test
    void theLinkInTheEmailVerifiesTheAccount() throws Exception {
        register("flow@example.com");
        assertThat(outbox.drain(10)).isEqualTo(1);

        assertThat(email.sent()).hasSize(1);
        EmailMessage message = email.sent().getFirst();
        assertThat(message.to()).isEqualTo("flow@example.com");
        assertThat(message.textBody()).contains("http://localhost:5173/verify-email?token=");
        assertThat(jdbc.queryForObject(
                        "select count(*) from outbox_events where published_at is not null", Integer.class))
                .isEqualTo(1);

        mvc.perform(post("/api/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + tokenIn(message) + "\"}"))
                .andExpect(status().isNoContent());
        assertThat(users.findByEmail("flow@example.com").orElseThrow().isEmailVerified())
                .isTrue();
    }

    @Test
    void theDatabaseNeverHoldsTheRawToken() throws Exception {
        register("secret@example.com");
        outbox.drain(10);
        String token = tokenIn(email.sent().getFirst());

        assertThat(jdbc.queryForObject("select count(*) from auth_tokens where token_hash = ?", Integer.class, token))
                .isZero();
        assertThat(jdbc.queryForObject(
                        "select count(*) from outbox_events where payload::text like ?",
                        Integer.class,
                        "%" + token + "%"))
                .isZero();
    }

    @Test
    void aFailedSendIsRetriedWithANewTokenAndTheOldOneStopsWorking() throws Exception {
        register("retry@example.com");
        org.mockito.Mockito.doThrow(new EmailDeliveryException(new RuntimeException("smtp down")))
                .doCallRealMethod()
                .when(email)
                .send(org.mockito.ArgumentMatchers.any());

        assertThat(outbox.drain(10)).isZero();
        assertThat(jdbc.queryForObject("select attempts from outbox_events", Integer.class))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from auth_tokens", Integer.class))
                .as("the failed attempt rolled its token back")
                .isZero();

        jdbc.update("update outbox_events set next_attempt_at = now()");
        assertThat(outbox.drain(10)).isEqualTo(1);
        assertThat(email.sent()).hasSize(1);
    }

    @Test
    void anEventIsDeadLetteredAfterTooManyFailures() throws Exception {
        register("dead@example.com");
        org.mockito.Mockito.doThrow(new EmailDeliveryException(new RuntimeException("smtp down")))
                .when(email)
                .send(org.mockito.ArgumentMatchers.any());
        for (int i = 0; i < 8; i++) {
            jdbc.update("update outbox_events set next_attempt_at = now() where dead_at is null");
            outbox.drain(10);
        }
        assertThat(jdbc.queryForObject("select count(*) from outbox_events where dead_at is not null", Integer.class))
                .isEqualTo(1);
        jdbc.update("update outbox_events set next_attempt_at = now()");
        assertThat(outbox.drain(10)).isZero();
    }

    @Test
    void existingVerifiedAddressGetsAnAlreadyRegisteredNoticeNotALink() throws Exception {
        register("again@example.com");
        outbox.drain(10);
        mvc.perform(post("/api/auth/verify-email")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"" + tokenIn(email.sent().getFirst()) + "\"}"));
        email.clear();
        jdbc.update("update outbox_events set created_at = now() - interval '1 hour'");

        register("again@example.com");
        outbox.drain(10);

        assertThat(email.sent()).hasSize(1);
        assertThat(email.sent().getFirst().textBody()).doesNotContain("token=");
    }

    @Test
    void anUnverifiedRepeatGetsAFreshLinkAndTheOldLinkDies() throws Exception {
        register("fresh@example.com");
        outbox.drain(10);
        String oldToken = tokenIn(email.sent().getFirst());
        jdbc.update("update outbox_events set created_at = now() - interval '1 hour'");

        register("fresh@example.com");
        outbox.drain(10);
        String newToken = tokenIn(email.sent().getLast());
        assertThat(newToken).isNotEqualTo(oldToken);

        mvc.perform(post("/api/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + oldToken + "\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + newToken + "\"}"))
                .andExpect(status().isNoContent());
    }
}
