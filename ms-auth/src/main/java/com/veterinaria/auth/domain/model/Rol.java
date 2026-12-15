package com.veterinaria.auth.domain.model;

/** Roles de los usuarios del sistema. Viaja dentro del token JWT como claim "rol". */
public enum Rol {
    ADMIN,
    VET,
    RECEPCIONISTA
}
