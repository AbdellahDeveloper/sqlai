package com.sqlai.core.db.model;

public record View(
        String name,
        String definition
) {
    public View(String name) {
        this(name, null);
    }
}
