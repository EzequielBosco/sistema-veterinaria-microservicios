package com.veterinaria.turno.adapter.in.web;

import com.veterinaria.turno.domain.model.RolVeterinario;
import com.veterinaria.turno.domain.model.Turno;
import com.veterinaria.turno.domain.port.in.TurnoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Paginacion de GET /api/turnos: lectura y control de page/size en el adaptador de entrada.
 * MockMvc standalone: solo el controller y el GlobalExceptionHandler, con el puerto de entrada mockeado
 * (sin levantar el contexto de Spring, ni Feign, ni la base).
 */
@ExtendWith(MockitoExtension.class)
class TurnoControllerTest {

    private static final LocalDate FECHA = LocalDate.now().plusDays(7);

    @Mock
    private TurnoService turnoService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new TurnoController(turnoService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void listar_sinParametros_pidePagina0DeTamanio10YDevuelveElTotalEnElHeader() throws Exception {
        when(turnoService.listarPagina(0, 10)).thenReturn(List.of(turno(1L), turno(2L)));
        when(turnoService.contarTodos()).thenReturn(37L);

        mockMvc.perform(get("/api/turnos"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Total-Count", "37"))
                // El cuerpo sigue siendo la lista de turnos (sin envoltorio de pagina)
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[1].id").value(2));
    }

    @Test
    void listar_conPageYSize_pideEsaPagina() throws Exception {
        when(turnoService.listarPagina(1, 5)).thenReturn(List.of(turno(6L)));
        when(turnoService.contarTodos()).thenReturn(12L);

        mockMvc.perform(get("/api/turnos").param("page", "1").param("size", "5"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Total-Count", "12"))
                .andExpect(jsonPath("$[0].id").value(6));
    }

    @ParameterizedTest
    @ValueSource(strings = {"51", "500", "2147483647"})
    void listar_conSizeMayorAlMaximo_loRecortaA50SinError(String size) throws Exception {
        when(turnoService.listarPagina(0, 50)).thenReturn(List.of());
        when(turnoService.contarTodos()).thenReturn(0L);

        mockMvc.perform(get("/api/turnos").param("size", size))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Total-Count", "0"));
        verify(turnoService).listarPagina(0, 50);
    }

    @Test
    void listar_conSizeIgualAlMaximo_loRespeta() throws Exception {
        when(turnoService.listarPagina(0, 50)).thenReturn(List.of());

        mockMvc.perform(get("/api/turnos").param("size", "50"))
                .andExpect(status().isOk());
        verify(turnoService).listarPagina(0, 50);
    }

    @ParameterizedTest
    @ValueSource(strings = {"page=-1", "size=0", "size=-5", "page=-1&size=0"})
    void listar_conParametrosInvalidos_devuelve400SinConsultar(String query) throws Exception {
        mockMvc.perform(get("/api/turnos?" + query))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensaje").value("Parámetros de paginación inválidos"))
                .andExpect(header().doesNotExist("X-Total-Count"));
        verifyNoInteractions(turnoService);
    }

    @Test
    void listar_conVeterinarioYFecha_devuelveLaAgendaSinPaginar() throws Exception {
        when(turnoService.buscarAgenda(2L, FECHA)).thenReturn(List.of(turno(1L)));

        mockMvc.perform(get("/api/turnos")
                        .param("veterinarioId", "2")
                        .param("fecha", FECHA.toString()))
                .andExpect(status().isOk())
                .andExpect(header().doesNotExist("X-Total-Count"))
                .andExpect(jsonPath("$.length()").value(1));
        verify(turnoService, never()).listarPagina(anyInt(), anyInt());
    }

    private Turno turno(Long id) {
        Turno turno = new Turno();
        turno.setId(id);
        turno.setFecha(FECHA);
        turno.setHora(LocalTime.of(10, 0));
        turno.setMotivo("Control anual");
        turno.setDuracionMinutos(30);
        turno.setMascotaId(1L);
        turno.agregarParticipacion(2L, RolVeterinario.PRINCIPAL);
        return turno;
    }
}
