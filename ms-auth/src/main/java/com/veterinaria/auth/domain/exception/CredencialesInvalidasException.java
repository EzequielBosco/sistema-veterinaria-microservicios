package com.veterinaria.auth.domain.exception;

/**
 * Usuario inexistente o contrasena incorrecta. Es el mismo mensaje en los dos casos a proposito:
 * asi no se revela si un username esta registrado.
 */
public class CredencialesInvalidasException extends RuntimeException {
    public CredencialesInvalidasException() {
        super("Usuario o contrasena incorrectos");
    }
}
