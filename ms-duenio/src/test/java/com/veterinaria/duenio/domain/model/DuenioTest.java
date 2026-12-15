package com.veterinaria.duenio.domain.model;

import com.veterinaria.duenio.domain.exception.BadRequestException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Regla de dominio del telefono del duenio (Duenio.validarTelefono). */
class DuenioTest {

    private static final String MENSAJE = "El teléfono debe tener entre 10 y 13 dígitos numéricos.";

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "11 4567-8901       | 1145678901",      // caso del enunciado
            "1145678901         | 1145678901",      // ya limpio
            "(011) 4567-8901    | 01145678901",     // parentesis
            "54 9 11 4567-8901  | 5491145678901",   // 13 digitos: limite superior
            "11  4567 -- 8901   | 1145678901"       // formato repetido
    })
    void validarTelefono_conFormatoValido_loDejaSoloConDigitos(String ingresado, String esperado) {
        Duenio duenio = conTelefono(ingresado);

        duenio.validarTelefono();

        assertThat(duenio.getTelefono()).isEqualTo(esperado);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "12345",               // corto
            "114567890",           // 9 digitos: uno menos que el minimo
            "54911456789012",      // 14 digitos: uno mas que el maximo
            "11-abcd-8901",        // letras
            "+54 11 4567-8901",    // el + no es un caracter de formato que se descarte
            "11.4567.8901",        // el punto tampoco
            "   ",                 // solo formato: queda vacio
            "-() -"
    })
    void validarTelefono_conFormatoInvalido_lanzaBadRequestConElMensaje(String telefono) {
        Duenio duenio = conTelefono(telefono);

        BadRequestException ex = assertThrows(BadRequestException.class, duenio::validarTelefono);

        assertThat(ex.getMessage()).isEqualTo(MENSAJE);
        assertThat(duenio.getTelefono()).isEqualTo(telefono);   // no se modifica si es invalido
    }

    @ParameterizedTest
    @NullAndEmptySource
    void validarTelefono_nuloOVacio_lanzaBadRequestConElMensaje(String telefono) {
        Duenio duenio = conTelefono(telefono);

        BadRequestException ex = assertThrows(BadRequestException.class, duenio::validarTelefono);

        assertThat(ex.getMessage()).isEqualTo(MENSAJE);
    }

    @Test
    void validarTelefono_conDiezDigitos_esValido() {
        Duenio duenio = conTelefono("1234567890");

        duenio.validarTelefono();

        assertThat(duenio.getTelefono()).isEqualTo("1234567890");
    }

    private Duenio conTelefono(String telefono) {
        return new Duenio(null, "Ana", "Gomez", telefono, "ana@mail.com", "12345678");
    }
}
