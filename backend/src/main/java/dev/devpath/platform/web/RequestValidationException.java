package dev.devpath.platform.web;

import java.util.List;

/** Thrown by services when input is invalid in a way bean validation cannot express. Becomes a 400 problem. */
public class RequestValidationException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final transient List<FieldViolation> violations;

    public RequestValidationException(List<FieldViolation> violations) {
        super("Some fields are invalid.");
        this.violations = List.copyOf(violations);
    }

    public List<FieldViolation> violations() {
        return violations;
    }
}
