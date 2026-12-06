package dev.devpath.platform.mail;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Builds the transactional emails. Plain string replacement; every value is HTML-escaped in the HTML part. */
@Component
@ConditionalOnProperty("devpath.public-base-url")
public class EmailTemplates {

    private final String baseUrl;

    public EmailTemplates(@Value("${devpath.public-base-url}") String publicBaseUrl) {
        this.baseUrl = publicBaseUrl.strip().replaceAll("/+$", "");
    }

    public EmailMessage verifyEmail(String to, String token) {
        return build(to, "Verify your DevPath email", """
                Welcome to DevPath.

                Confirm your email address by opening this link:
                {{link}}

                If you did not create an account, ignore this email.
                """, """
                <p>Welcome to DevPath.</p>
                <p><a href="{{link}}">Confirm your email address</a></p>
                <p>Or paste this link into your browser:<br>{{link}}</p>
                <p>If you did not create an account, ignore this email.</p>
                """, link("/verify-email", token), "");
    }

    public EmailMessage alreadyRegistered(String to) {
        return build(
                to, "You already have a DevPath account", """
                Someone tried to sign up to DevPath with this email address, but you already have an account.

                Sign in: {{link}}
                Forgot your password? Reset it: {{reset}}

                If this was not you, ignore this email.
                """, """
                <p>Someone tried to sign up to DevPath with this email address, but you already have an account.</p>
                <p><a href="{{link}}">Sign in</a> or <a href="{{reset}}">reset your password</a>.</p>
                <p>If this was not you, ignore this email.</p>
                """, baseUrl + "/sign-in", baseUrl + "/forgot-password");
    }

    public EmailMessage passwordReset(String to, String token) {
        return build(to, "Reset your DevPath password", """
                Reset your DevPath password by opening this link:
                {{link}}

                If you did not ask for this, ignore this email. Your password stays the same.
                """, """
                <p><a href="{{link}}">Reset your DevPath password</a></p>
                <p>Or paste this link into your browser:<br>{{link}}</p>
                <p>If you did not ask for this, ignore this email. Your password stays the same.</p>
                """, link("/reset-password", token), "");
    }

    private String link(String path, String token) {
        return baseUrl + path + "?token=" + URLEncoder.encode(token, StandardCharsets.UTF_8);
    }

    private static EmailMessage build(String to, String subject, String text, String html, String link, String reset) {
        return new EmailMessage(
                to,
                subject,
                text.replace("{{link}}", link).replace("{{reset}}", reset),
                html.replace("{{link}}", escapeHtml(link)).replace("{{reset}}", escapeHtml(reset)));
    }

    static String escapeHtml(String value) {
        StringBuilder out = new StringBuilder(value.length() + 16);
        for (char c : value.toCharArray()) {
            switch (c) {
                case '&' -> out.append("&amp;");
                case '<' -> out.append("&lt;");
                case '>' -> out.append("&gt;");
                case '"' -> out.append("&quot;");
                case '\'' -> out.append("&#39;");
                default -> out.append(c);
            }
        }
        return out.toString();
    }
}
