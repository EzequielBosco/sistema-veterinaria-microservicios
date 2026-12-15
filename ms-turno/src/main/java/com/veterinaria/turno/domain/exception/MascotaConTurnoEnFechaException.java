package com.veterinaria.turno.domain.exception;

/**
 * Regla de negocio: una mascota no puede tener dos turnos el mismo dia, sin importar el veterinario.
 * Es un conflicto con un turno ya registrado (como TurnoSuperpuestoException): el GlobalExceptionHandler
 * la traduce a 409 Conflict.
 */
public class MascotaConTurnoEnFechaException extends RuntimeException {
    public MascotaConTurnoEnFechaException() {
        super("La mascota ya tiene un turno asignado para ese día");
    }
}
