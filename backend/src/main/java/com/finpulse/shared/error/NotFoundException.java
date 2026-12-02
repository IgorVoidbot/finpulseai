package com.finpulse.shared.error;

/** Recurso inexistente ou pertencente a outro usuário (ambos viram 404 para não revelar existência). */
public class NotFoundException extends RuntimeException {

    public NotFoundException(String message) {
        super(message);
    }
}
