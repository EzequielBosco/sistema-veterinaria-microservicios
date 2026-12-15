package com.veterinaria.duenio.adapter.in.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class DuenioResponse {

    @Schema(description = "ID único del dueño", example = "1")
    private Long id;

    @Schema(description = "Nombre del dueño", example = "Juan")
    private String nombre;

    @Schema(description = "Apellido del dueño", example = "Perez")
    private String apellido;

    @Schema(description = "Cédula o DNI del dueño", example = "12345678")
    private String cedula;

    @Schema(description = "Teléfono de contacto del dueño (solo dígitos)", example = "1145678901")
    private String telefono;

    @Schema(description = "Correo electrónico del dueño", example = "juan.perez@gmail.com")
    private String email;
}
