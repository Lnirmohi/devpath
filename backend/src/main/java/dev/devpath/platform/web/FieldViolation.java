package dev.devpath.platform.web;

/** One entry of the {@code errors} array on a validation problem. */
public record FieldViolation(String field, String message) {}
