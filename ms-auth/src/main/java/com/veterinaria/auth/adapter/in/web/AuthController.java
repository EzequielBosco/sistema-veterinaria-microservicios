package com.veterinaria.auth.adapter.in.web;

import com.veterinaria.auth.adapter.in.web.dto.AuthResponse;
import com.veterinaria.auth.adapter.in.web.dto.LoginRequest;
import com.veterinaria.auth.adapter.in.web.dto.RegisterRequest;
import com.veterinaria.auth.domain.port.in.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Adaptador de ENTRADA: endpoints publicos de autenticacion. El gateway los deja pasar sin token
 * (son la forma de obtener uno) y los enruta aca por /auth/**.
 */
@Tag(name = "Autenticación", description = "Registro y login: devuelven un token JWT")
@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @Operation(summary = "Registrar usuario", description = "Crea el usuario con la contraseña encriptada (BCrypt) y devuelve su token")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Usuario registrado"),
        @ApiResponse(responseCode = "400", description = "Datos inválidos o rol inexistente",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
        @ApiResponse(responseCode = "409", description = "El username ya está registrado",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest request) {
        String token = authService.register(request.username(), request.password(), request.rol());
        return ResponseEntity.ok(new AuthResponse(token));
    }

    @Operation(summary = "Iniciar sesión", description = "Verifica usuario y contraseña y devuelve un token válido por 24 horas")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Credenciales correctas"),
        @ApiResponse(responseCode = "400", description = "Faltan datos",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
        @ApiResponse(responseCode = "401", description = "Usuario o contraseña incorrectos",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok(new AuthResponse(authService.login(request.username(), request.password())));
    }
}
