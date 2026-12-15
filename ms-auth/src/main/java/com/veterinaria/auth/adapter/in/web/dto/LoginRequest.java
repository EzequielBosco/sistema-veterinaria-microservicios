package com.veterinaria.auth.adapter.in.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

/** Body de POST /auth/login. */
public record LoginRequest(

        @Schema(description = "Nombre de usuario", example = "jorge")
        @NotBlank(message = "El username es obligatorio")
        String username,

        @Schema(description = "Contraseña", example = "1234")
        @NotBlank(message = "La contrasena es obligatoria")
        String password
) {
}
