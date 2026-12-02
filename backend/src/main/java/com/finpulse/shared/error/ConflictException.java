package com.finpulse.shared.error;

/** Conflito com o estado atual (HTTP 409), ex.: e-mail já cadastrado. */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
