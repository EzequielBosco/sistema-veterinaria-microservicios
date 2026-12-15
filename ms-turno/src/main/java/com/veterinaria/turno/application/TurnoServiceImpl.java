package com.veterinaria.turno.application;

import com.veterinaria.turno.domain.exception.BadRequestException;
import com.veterinaria.turno.domain.exception.EstadoTurnoInvalidoException;
import com.veterinaria.turno.domain.exception.MascotaConTurnoEnFechaException;
import com.veterinaria.turno.domain.exception.MascotaNotFoundException;
import com.veterinaria.turno.domain.exception.TurnoNotFoundException;
import com.veterinaria.turno.domain.exception.TurnoSuperpuestoException;
import com.veterinaria.turno.domain.exception.VeterinarioNotFoundException;
import com.veterinaria.turno.domain.model.EstadoTurno;
import com.veterinaria.turno.domain.model.Participacion;
import com.veterinaria.turno.domain.model.RolVeterinario;
import com.veterinaria.turno.domain.model.Turno;
import com.veterinaria.turno.domain.port.in.TurnoService;
import com.veterinaria.turno.domain.port.out.MascotaServicePort;
import com.veterinaria.turno.domain.port.out.TurnoRepositoryPort;
import com.veterinaria.turno.domain.port.out.VeterinarioServicePort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Lógica de negocio de Turno. Depende SOLO de puertos (in/out), nunca de adapter.*
 * Las reglas de veterinarios por turno, de superposicion y de un turno por dia por mascota se validan
 * localmente: turnos y participaciones viven en la misma BD.
 * La existencia de la mascota y de los veterinarios se valida contra ms-mascota y ms-veterinario
 * a traves de los puertos MascotaServicePort y VeterinarioServicePort (implementados con Feign).
 */
@Service
@RequiredArgsConstructor
public class TurnoServiceImpl implements TurnoService {

    private static final Set<EstadoTurno> ESTADOS_CANCELABLES = Set.of(EstadoTurno.PENDIENTE, EstadoTurno.CONFIRMADO);

    private final TurnoRepositoryPort turnoRepository;
    // Puertos hacia otros microservicios: el servicio no sabe que detras hay llamadas HTTP
    private final MascotaServicePort mascotaService;
    private final VeterinarioServicePort veterinarioService;

    @Override
    @Transactional(readOnly = true)
    public List<Turno> listarPagina(int pagina, int tamanio) {
        return turnoRepository.buscarPagina(pagina, tamanio);
    }

    @Override
    @Transactional(readOnly = true)
    public long contarTodos() {
        return turnoRepository.contarTodos();
    }

    @Override
    @Transactional(readOnly = true)
    public List<Turno> buscarAgenda(Long veterinarioId, LocalDate fecha) {
        if (veterinarioId == null || fecha == null) {
            throw new BadRequestException("Debe indicar veterinarioId y fecha");
        }
        return turnoRepository.buscarPorVeterinarioYFecha(veterinarioId, fecha);
    }

    @Override
    @Transactional(readOnly = true)
    public Turno buscarPorId(Long id) {
        Turno turno = turnoRepository.buscarPorId(id);
        if (turno == null) {
            throw new TurnoNotFoundException(id);
        }
        return turno;
    }

    @Override
    @Transactional(readOnly = true)
    public List<Turno> buscarPorVeterinarioId(Long veterinarioId) {
        return turnoRepository.buscarPorVeterinarioId(veterinarioId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Turno> buscarPorMascotaId(Long mascotaId) {
        return turnoRepository.buscarPorMascotaId(mascotaId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Participacion> buscarParticipaciones(Long turnoId) {
        return buscarPorId(turnoId).getParticipaciones().stream()
                .sorted(Comparator
                        .comparing(Participacion::getRol)
                        .thenComparing(Participacion::getVeterinarioId))
                .toList();
    }

    @Override
    @Transactional
    public Turno registrar(Turno turno) {
        validarTurno(turno);
        validarReferencias(turno);
        validarDisponibilidad(turno, null);
        validarUnTurnoPorDia(turno);
        // Regla de negocio: todo turno nace PENDIENTE
        turno.setEstado(EstadoTurno.PENDIENTE);
        return turnoRepository.guardar(turno);
    }

    @Override
    @Transactional
    public Turno actualizar(Long id, Turno turno) {
        validarTurno(turno);
        Turno existente = buscarPorId(id);
        validarReferencias(turno);
        validarDisponibilidad(turno, id);
        // Si el PUT no cambia la mascota ni la fecha, no puede agregarle un segundo turno a ese dia.
        // Si cambia alguna, el propio turno todavia no esta en (mascota, fecha) nuevas: la consulta no lo encuentra.
        if (!existente.getMascotaId().equals(turno.getMascotaId()) || !existente.getFecha().equals(turno.getFecha())) {
            validarUnTurnoPorDia(turno);
        }

        existente.setFecha(turno.getFecha());
        existente.setHora(turno.getHora());
        existente.setMotivo(turno.getMotivo());
        existente.setDuracionMinutos(turno.getDuracionMinutos());
        existente.setMascotaId(turno.getMascotaId());

        existente.getParticipaciones().clear();
        turno.getParticipaciones().forEach(participacion ->
                existente.agregarParticipacion(participacion.getVeterinarioId(), participacion.getRol()));
        return turnoRepository.guardar(existente);
    }

    @Override
    @Transactional
    public Turno cancelar(Long id) {
        Turno turno = buscarPorId(id);
        // Regla de negocio: solo se cancela un turno que todavia no ocurrio ni fue cancelado
        if (!ESTADOS_CANCELABLES.contains(turno.getEstado())) {
            throw new EstadoTurnoInvalidoException(id, turno.getEstado(), "cancelar");
        }
        turno.setEstado(EstadoTurno.CANCELADO);
        return turnoRepository.guardar(turno);
    }

    @Override
    @Transactional
    public void eliminarPorId(Long id) {
        buscarPorId(id); // valida que exista antes de eliminar
        turnoRepository.eliminarPorId(id);
    }

    private void validarTurno(Turno turno) {
        if (turno.getFecha() == null
                || turno.getHora() == null
                || turno.getDuracionMinutos() == null
                || turno.getMascotaId() == null
                || turno.getMotivo() == null
                || turno.getMotivo().isBlank()) {
            throw new BadRequestException("Debe indicar fecha, hora, duracion, motivo y mascotaId");
        }
        if (turno.getDuracionMinutos() < 10) {
            throw new BadRequestException("La duracion debe ser de al menos 10 minutos");
        }

        Set<Participacion> participaciones = turno.getParticipaciones();
        if (participaciones == null || participaciones.isEmpty()) {
            throw new BadRequestException("Debe indicar al menos un veterinario");
        }
        if (participaciones.stream().anyMatch(participacion -> participacion.getVeterinarioId() == null
                || participacion.getRol() == null)) {
            throw new BadRequestException("Debe indicar veterinarioId y rol para cada veterinario");
        }

        long cantidadVeterinariosUnicos = participaciones.stream()
                .map(Participacion::getVeterinarioId)
                .distinct()
                .count();
        if (cantidadVeterinariosUnicos != participaciones.size()) {
            throw new BadRequestException("No se puede repetir el mismo veterinario en un turno");
        }

        long cantidadPrincipales = participaciones.stream()
                .filter(participacion -> RolVeterinario.PRINCIPAL.equals(participacion.getRol()))
                .count();
        if (cantidadPrincipales != 1) {
            throw new BadRequestException("Debe indicar exactamente un veterinario con rol PRINCIPAL");
        }
    }

    /**
     * Validacion cruzada: la mascota y los veterinarios viven en OTROS microservicios.
     * Se ejecuta despues de las validaciones locales para no hacer llamadas HTTP con un request invalido.
     */
    private void validarReferencias(Turno turno) {
        if (!mascotaService.existsById(turno.getMascotaId())) {
            throw new MascotaNotFoundException(turno.getMascotaId());
        }
        for (Participacion participacion : turno.getParticipaciones()) {
            if (!veterinarioService.existsById(participacion.getVeterinarioId())) {
                throw new VeterinarioNotFoundException(participacion.getVeterinarioId());
            }
        }
    }

    /**
     * Regla de negocio: una mascota no puede tener dos turnos el mismo dia, con ningun veterinario.
     * Es una consulta de existencia en la base (no trae los turnos a memoria) y corre antes del guardado,
     * despues de las demas validaciones: un request que ya fallaba por otra regla sigue dando el mismo error.
     * Los turnos CANCELADOS no cuentan, igual que en la superposicion: cancelar libera el dia.
     */
    private void validarUnTurnoPorDia(Turno turno) {
        if (turnoRepository.existePorMascotaYFechaExcluyendoEstado(
                turno.getMascotaId(), turno.getFecha(), EstadoTurno.CANCELADO)) {
            throw new MascotaConTurnoEnFechaException();
        }
    }

    private void validarDisponibilidad(Turno turno, Long turnoId) {
        for (Participacion participacion : turno.getParticipaciones()) {
            buscarTurnoSuperpuesto(participacion.getVeterinarioId(), turno, turnoId)
                    .ifPresent(conflictivo -> {
                        throw new TurnoSuperpuestoException(participacion.getVeterinarioId(), conflictivo);
                    });
        }
    }

    private Optional<Turno> buscarTurnoSuperpuesto(Long veterinarioId, Turno turno, Long turnoId) {
        LocalTime inicioNuevo = turno.getHora();
        LocalTime finNuevo = inicioNuevo.plusMinutes(turno.getDuracionMinutos());

        return turnoRepository.buscarPorVeterinarioYFecha(veterinarioId, turno.getFecha())
                .stream()
                .filter(existente -> turnoId == null || !turnoId.equals(existente.getId()))
                // Un turno cancelado libera el horario del veterinario
                .filter(existente -> existente.getEstado() != EstadoTurno.CANCELADO)
                .filter(existente -> {
                    LocalTime inicioExistente = existente.getHora();
                    LocalTime finExistente = inicioExistente.plusMinutes(existente.getDuracionMinutos());
                    return inicioExistente.isBefore(finNuevo) && inicioNuevo.isBefore(finExistente);
                })
                .findFirst();
    }
}
