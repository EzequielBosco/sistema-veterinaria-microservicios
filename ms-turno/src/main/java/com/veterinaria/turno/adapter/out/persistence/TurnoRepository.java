package com.veterinaria.turno.adapter.out.persistence;

import com.veterinaria.turno.domain.model.EstadoTurno;
import com.veterinaria.turno.domain.model.Turno;
import com.veterinaria.turno.domain.port.out.TurnoRepositoryPort;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;

/**
 * Adaptador de salida: implementa el puerto de persistencia con Spring Data JPA.
 * Los finders navegan participaciones.veterinarioId, que es una columna local de ms-turno.
 */
@Repository
public interface TurnoRepository extends JpaRepository<Turno, Long>, TurnoRepositoryPort {

    List<Turno> findDistinctByParticipacionesVeterinarioIdAndFechaOrderByHoraAsc(Long veterinarioId, LocalDate fecha);

    List<Turno> findDistinctByParticipacionesVeterinarioIdOrderByFechaAscHoraAsc(Long veterinarioId);

    List<Turno> findByMascotaIdOrderByFechaAscHoraAsc(Long mascotaId);

    /**
     * Pagina ordenada: el Pageable aporta LIMIT/OFFSET y el nombre del metodo el ORDER BY.
     * El id desempata los turnos con la misma fecha y hora: sin un orden total, una fila podria
     * repetirse o saltearse entre una pagina y la siguiente.
     * Devuelve List (no Page): asi Spring Data no ejecuta la consulta de conteo; el total lo da count().
     */
    List<Turno> findAllByOrderByFechaAscHoraAscIdAsc(Pageable pageable);

    /** Derivado del nombre: SELECT ... LIMIT 1 con mascota, fecha y estado distinto al indicado. Sin SQL escrito. */
    boolean existsByMascotaIdAndFechaAndEstadoNot(Long mascotaId, LocalDate fecha, EstadoTurno estado);

    @Override
    default List<Turno> buscarPagina(int pagina, int tamanio) {
        return findAllByOrderByFechaAscHoraAscIdAsc(PageRequest.of(pagina, tamanio));
    }

    @Override
    default long contarTodos() {
        return count();
    }

    @Override
    default Turno buscarPorId(Long id) {
        return findById(id).orElse(null);
    }

    @Override
    default List<Turno> buscarPorVeterinarioYFecha(Long veterinarioId, LocalDate fecha) {
        return findDistinctByParticipacionesVeterinarioIdAndFechaOrderByHoraAsc(veterinarioId, fecha);
    }

    @Override
    default List<Turno> buscarPorVeterinarioId(Long veterinarioId) {
        return findDistinctByParticipacionesVeterinarioIdOrderByFechaAscHoraAsc(veterinarioId);
    }

    @Override
    default List<Turno> buscarPorMascotaId(Long mascotaId) {
        return findByMascotaIdOrderByFechaAscHoraAsc(mascotaId);
    }

    @Override
    default boolean existePorMascotaYFechaExcluyendoEstado(Long mascotaId, LocalDate fecha, EstadoTurno estadoExcluido) {
        return existsByMascotaIdAndFechaAndEstadoNot(mascotaId, fecha, estadoExcluido);
    }

    @Override
    default Turno guardar(Turno turno) {
        return save(turno);
    }

    @Override
    default void eliminarPorId(Long id) {
        deleteById(id);
    }
}
