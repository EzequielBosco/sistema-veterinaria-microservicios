package com.veterinaria.duenio.domain.exception;

/**
 * Una regla de negocio rechaza los datos recibidos -> 400 Bad Request.
 * Es la excepcion de validacion del proyecto (la misma que ya usan ms-turno y ms-mascota):
 * cada microservicio tiene su propia copia porque no comparten codigo de dominio.
 */
public class BadRequestException extends RuntimeException {
    public BadRequestException(String mensaje) {
        super(mensaje);
    }
}
