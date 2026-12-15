package com.veterinaria.auth.adapter.in.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** Respuesta de register y login: el cliente manda este token en "Authorization: Bearer <token>". */
public record AuthResponse(
        @Schema(description = "Token JWT firmado (HS256), válido por 24 horas", example = "eyJhbGciOiJIUzI1NiJ9...")
        String token
) {
}
