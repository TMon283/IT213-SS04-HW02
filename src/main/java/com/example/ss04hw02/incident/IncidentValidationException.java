package com.example.ss04hw02.incident;

import java.util.List;

public class IncidentValidationException extends IllegalArgumentException {

    private final List<String> errors;

    public IncidentValidationException(List<String> errors) {
        super("Invalid incident extraction: " + String.join("; ", errors));
        this.errors = List.copyOf(errors);
    }

    public List<String> getErrors() {
        return errors;
    }
}
