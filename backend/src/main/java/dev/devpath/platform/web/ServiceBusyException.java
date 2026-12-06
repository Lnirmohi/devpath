package dev.devpath.platform.web;

/** Work was refused because a scarce resource is saturated. Becomes a 503 problem with Retry-After. */
public class ServiceBusyException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public ServiceBusyException(String message) {
        super(message);
    }
}
