package com.veterinaria.auth.adapter.in.web.dto;

import com.veterinaria.auth.domain.model.Rol;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Body de POST /auth/register. */
public record RegisterRequest(

        @Schema(description = "Nombre de usuario (único)", example = "jorge")
        @NotBlank(message = "El username es obligatorio")
        @Size(max = 50, message = "El username no puede superar los 50 caracteres")
        String username,

        @Schema(description = "Contraseña en texto plano: se guarda con BCrypt", example = "1234")
        @NotBlank(message = "La contrasena es obligatoria")
        String password,

        @Schema(description = "Rol del usuario", example = "ADMIN")
        @NotNull(message = "El rol es obligatorio")
        Rol rol
) {
}
