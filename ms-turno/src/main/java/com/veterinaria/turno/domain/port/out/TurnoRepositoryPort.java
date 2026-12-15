package com.veterinaria.turno.domain.port.out;

import com.veterinaria.turno.domain.model.EstadoTurno;
import com.veterinaria.turno.domain.model.Turno;

import java.time.LocalDate;
import java.util.List;

/** Puerto de salida: contrato de persistencia de Turno. */
public interface TurnoRepositoryPort {
    /**
     * Una pagina de turnos ordenados por fecha ascendente (y por hora e id dentro de la misma fecha).
     * La pagina y el orden los resuelve la consulta a la base: no se traen todos los turnos a memoria.
     * pagina empieza en 0.
     */
    List<Turno> buscarPagina(int pagina, int tamanio);

    /** Cantidad total de turnos (no la de una pagina). */
    long contarTodos();

    Turno buscarPorId(Long id);
    List<Turno> buscarPorVeterinarioYFecha(Long veterinarioId, LocalDate fecha);
    List<Turno> buscarPorVeterinarioId(Long veterinarioId);
    List<Turno> buscarPorMascotaId(Long mascotaId);

    /** true si la mascota tiene algun turno en esa fecha cuyo estado no sea estadoExcluido (consulta de existencia). */
    boolean existePorMascotaYFechaExcluyendoEstado(Long mascotaId, LocalDate fecha, EstadoTurno estadoExcluido);

    Turno guardar(Turno turno);
    void eliminarPorId(Long id);
}
