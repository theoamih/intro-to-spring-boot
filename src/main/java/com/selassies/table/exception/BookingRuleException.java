package com.selassies.table.exception;

import java.util.Objects;

public class BookingRuleException extends RuntimeException {
    private final String field;

    public BookingRuleException(String field, String message) {
        super(message);
        this.field = Objects.requireNonNull(field, "field");
    }

    public String getField() {
        return this.field;
    }
}
