package com.sqlai.core.project.security;

import com.sqlai.core.project.exception.ProjectException;

public class EncryptionException extends ProjectException {

    public EncryptionException(String message) {
        super(message);
    }

    public EncryptionException(String message, Throwable cause) {
        super(message, cause);
    }
}
