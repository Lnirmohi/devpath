package dev.devpath.identity.account;

import dev.devpath.platform.mail.EmailSender;
import dev.devpath.platform.mail.EmailTemplates;
import dev.devpath.platform.outbox.OutboxHandler;
import dev.devpath.platform.outbox.OutboxMessage;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/** Tells the owner of an address that someone tried to sign up with it again. Nothing is revealed to the requester. */
@Component
class AlreadyRegisteredEmailHandler implements OutboxHandler {

    private final UserRepository users;
    private final ObjectProvider<EmailSender> sender;
    private final ObjectProvider<EmailTemplates> templates;

    AlreadyRegisteredEmailHandler(
            UserRepository users, ObjectProvider<EmailSender> sender, ObjectProvider<EmailTemplates> templates) {
        this.users = users;
        this.sender = sender;
        this.templates = templates;
    }

    @Override
    public String type() {
        return EmailTypes.ALREADY_REGISTERED;
    }

    @Override
    public void handle(OutboxMessage message) {
        users.findById(message.aggregateId())
                .ifPresent(user -> sender.getObject().send(templates.getObject().alreadyRegistered(user.getEmail())));
    }
}
