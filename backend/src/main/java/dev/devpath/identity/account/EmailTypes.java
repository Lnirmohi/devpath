package dev.devpath.identity.account;

/** Outbox event types written by identity; handlers send the matching emails. */
public final class EmailTypes {

    public static final String AGGREGATE = "user";
    public static final String VERIFY_EMAIL = "identity.verify-email";
    public static final String ALREADY_REGISTERED = "identity.already-registered";

    private EmailTypes() {}
}
