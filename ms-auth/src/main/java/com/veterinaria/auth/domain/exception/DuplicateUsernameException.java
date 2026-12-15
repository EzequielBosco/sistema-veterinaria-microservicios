package com.veterinaria.auth.domain.exception;

public class DuplicateUsernameException extends RuntimeException {
    public DuplicateUsernameException(String username) {
        super("El usuario " + username + " ya esta registrado");
    }
}
