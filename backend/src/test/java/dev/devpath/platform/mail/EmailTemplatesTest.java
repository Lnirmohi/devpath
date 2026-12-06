package dev.devpath.platform.mail;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class EmailTemplatesTest {

    private final EmailTemplates templates = new EmailTemplates("http://localhost:5173");

    @Test
    void verifyEmailLinksToTheFrontendWithAnEncodedToken() {
        EmailMessage m = templates.verifyEmail("a@example.com", "ab+c/d=");

        assertThat(m.to()).isEqualTo("a@example.com");
        assertThat(m.subject()).isNotBlank();
        assertThat(m.textBody()).contains("http://localhost:5173/verify-email?token=ab%2Bc%2Fd%3D");
        assertThat(m.htmlBody()).contains("href=\"http://localhost:5173/verify-email?token=ab%2Bc%2Fd%3D\"");
        assertThat(m.textBody()).doesNotContain("{{");
        assertThat(m.htmlBody()).doesNotContain("{{");
    }

    @Test
    void passwordResetLinksToTheResetPage() {
        EmailMessage m = templates.passwordReset("a@example.com", "tok");

        assertThat(m.textBody()).contains("http://localhost:5173/reset-password?token=tok");
        assertThat(m.htmlBody()).contains("http://localhost:5173/reset-password?token=tok");
    }

    @Test
    void alreadyRegisteredLinksToSignInAndReset() {
        EmailMessage m = templates.alreadyRegistered("a@example.com");

        assertThat(m.textBody()).contains("already have an account");
        assertThat(m.textBody()).contains("http://localhost:5173/sign-in").contains("/forgot-password");
        assertThat(m.htmlBody())
                .contains("href=\"http://localhost:5173/sign-in\"")
                .contains("/forgot-password");
        assertThat(m.htmlBody()).doesNotContain("{{");
    }

    @Test
    void trailingSlashesOnTheBaseUrlAreIgnored() {
        EmailTemplates t = new EmailTemplates("https://devpath.example.com//");

        assertThat(t.verifyEmail("a@example.com", "t").textBody())
                .contains("https://devpath.example.com/verify-email?token=t")
                .doesNotContain("com//verify");
    }

    @Test
    void substitutedValuesAreHtmlEscaped() {
        EmailTemplates hostile = new EmailTemplates("http://x.test/\"><script>alert(1)</script>'&");

        EmailMessage m = hostile.alreadyRegistered("a@example.com");

        assertThat(m.htmlBody()).doesNotContain("<script>").doesNotContain("\"><");
        assertThat(m.htmlBody())
                .contains("&lt;script&gt;")
                .contains("&quot;")
                .contains("&#39;")
                .contains("&amp;");
    }

    @Test
    void tokensCannotBreakOutOfTheLink() {
        EmailMessage m = templates.verifyEmail("a@example.com", "\"><script>alert(1)</script>");

        assertThat(m.htmlBody()).doesNotContain("<script>");
        assertThat(m.textBody()).doesNotContain("<script>");
    }
}
