package dev.devpath.identity.account;

/** Whether a password appears in known data breaches. Implementations must never fail a sign-up by throwing. */
public interface BreachedPasswords {

    boolean isBreached(String password);
}
