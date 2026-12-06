package dev.devpath.platform.mail;

/**
 * The mail server did not accept the message. The cause is kept for logs only; the message is generic so SMTP detail
 * never reaches a user.
 */
public class EmailDeliveryException extends RuntimeException {

    public EmailDeliveryException(Throwable cause) {
        super("Email could not be delivered", cause);
    }
}
