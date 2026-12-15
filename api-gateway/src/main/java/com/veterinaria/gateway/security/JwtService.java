package com.veterinaria.gateway.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;

/**
 * Verifica los tokens que emite ms-auth. El gateway NO genera tokens: solo comprueba la firma con la
 * MISMA clave (jwt.secret) y lee los claims. No consulta la base de usuarios ni llama a ms-auth.
 */
@Component
public class JwtService {

    private final SecretKey signingKey;

    public JwtService(@Value("${jwt.secret}") String secret) {
        this.signingKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    /** true si la firma es correcta y el token no vencio; false si fue alterado, vencio o esta mal formado. */
    public boolean validateToken(String token) {
        try {
            getClaims(token);
            return true;
        } catch (JwtException | IllegalArgumentException e) {
            return false;
        }
    }

    /** Username (claim "sub"): se reenvia a los microservicios en el header X-Auth-User. */
    public String extractUsername(String token) {
        return getClaims(token).getSubject();
    }

    /** Rol (claim "rol"): se reenvia en el header X-Auth-Rol. */
    public String extractRol(String token) {
        return getClaims(token).get("rol", String.class);
    }

    private Claims getClaims(String token) {
        return Jwts.parser()
                .verifyWith(signingKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }
}
