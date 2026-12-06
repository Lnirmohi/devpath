package dev.devpath.platform.mail;

import java.util.regex.Pattern;

/** A single outgoing email with both a plain-text and an HTML part. */
public record EmailMessage(String to, String subject, String textBody, String htmlBody) {

    static final int MAX_ADDRESS_LENGTH = 254;
    static final int MAX_SUBJECT_LENGTH = 200;
    static final int MAX_BODY_LENGTH = 100_000;

    // Deliberately simple: one @, no whitespace, a dotted domain. The SMTP server has the final say.
    private static final Pattern ADDRESS = Pattern.compile("[^@\\s<>,;\"]+@[^@\\s<>,;\"]+\\.[^@\\s<>,;\"]+");

    public EmailMessage {
        requireText(to, "to");
        requireText(subject, "subject");
        requireText(textBody, "textBody");
        requireText(htmlBody, "htmlBody");
        rejectLineBreaks(to, "to");
        rejectLineBreaks(subject, "subject");
        if (to.length() > MAX_ADDRESS_LENGTH || !ADDRESS.matcher(to).matches()) {
            throw new IllegalArgumentException("to is not a valid email address");
        }
        requireMax(subject, MAX_SUBJECT_LENGTH, "subject");
        requireMax(textBody, MAX_BODY_LENGTH, "textBody");
        requireMax(htmlBody, MAX_BODY_LENGTH, "htmlBody");
    }

    private static void requireText(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " must not be blank");
        }
    }

    private static void rejectLineBreaks(String value, String name) {
        if (value.indexOf('\r') >= 0 || value.indexOf('\n') >= 0) {
            throw new IllegalArgumentException(name + " must not contain line breaks");
        }
    }

    private static void requireMax(String value, int max, String name) {
        if (value.length() > max) {
            throw new IllegalArgumentException(name + " must be at most " + max + " characters");
        }
    }
}
