package dev.devpath.platform.mail;

/** Sends one email. Implementations must not retry; callers (such as the outbox) own retry policy. */
public interface EmailSender {

    /**
     * @throws EmailDeliveryException when the message could not be handed to the mail server
     */
    void send(EmailMessage message);
}
