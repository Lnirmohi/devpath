package dev.devpath.platform.mail;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * Sends through the SMTP server in {@code spring.mail.*}. Only exists when {@code spring.mail.host} is set, so the
 * application context starts without a mail server (for example in tests).
 */
@Component
@ConditionalOnProperty("spring.mail.host")
@EnableConfigurationProperties(DevPathMailProperties.class)
public class SmtpEmailSender implements EmailSender {

    private static final Logger log = LoggerFactory.getLogger(SmtpEmailSender.class);

    private final JavaMailSender mailSender;
    private final DevPathMailProperties properties;

    public SmtpEmailSender(JavaMailSender mailSender, DevPathMailProperties properties) {
        if (!StringUtils.hasText(properties.from())) {
            throw new IllegalStateException("devpath.mail.from (DEVPATH_MAIL_FROM) must be set");
        }
        this.mailSender = mailSender;
        this.properties = properties;
    }

    @Override
    public void send(EmailMessage message) {
        try {
            MimeMessage mime = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mime, true, StandardCharsets.UTF_8.name());
            if (StringUtils.hasText(properties.fromName())) {
                helper.setFrom(properties.from(), properties.fromName());
            } else {
                helper.setFrom(properties.from());
            }
            helper.setTo(message.to());
            helper.setSubject(message.subject());
            helper.setText(message.textBody(), message.htmlBody());
            mailSender.send(mime);
        } catch (MailException | MessagingException | UnsupportedEncodingException e) {
            // The cause stays in the log; callers and users only see the generic exception.
            log.warn("Email delivery failed: {}", e.getClass().getSimpleName());
            throw new EmailDeliveryException(e);
        }
    }
}
