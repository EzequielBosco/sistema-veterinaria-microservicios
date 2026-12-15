package com.veterinaria.auth.application;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;

/**
 * Crea y verifica tokens JWT (Header.Payload.Signature) firmados con HMAC-SHA256.
 * El payload lleva sub = username, rol, iat (emision) y exp (vencimiento a las 24 h).
 * La firma depende de jwt.secret: quien tenga la misma clave (el api-gateway) puede verificar
 * que el token no fue modificado sin consultar la base de datos.
 */
@Service
public class JwtService {

    /** Validez del token: 86.400.000 ms = 24 horas. */
    static final long EXPIRACION_MS = 86_400_000L;

    private final SecretKey signingKey;

    /**
     * @param secret jwt.secret del Config Server. Minimo 256 bits (32 caracteres) para HS256: con menos,
     *               JJWT 0.12 lanza WeakKeyException y el servicio no arranca.
     */
    public JwtService(@Value("${jwt.secret}") String secret) {
        this.signingKey = getSigningKey(secret);
    }

    /** Genera el token del usuario: subject = username y el rol como claim propio. */
    public String generateToken(String username, String rol) {
        Date ahora = new Date();
        return Jwts.builder()
                .subject(username)
                .claim("rol", rol)
                .issuedAt(ahora)
                .expiration(new Date(ahora.getTime() + EXPIRACION_MS))
                // HS256 explicito: con signWith(key) solo, JJWT elige el algoritmo por el largo de la clave
                // (la de 60 caracteres = 480 bits daria HS384)
                .signWith(signingKey, Jwts.SIG.HS256)
                .compact();
    }

    /** true si la firma es correcta y el token no vencio; false si fue alterado, vencio o esta mal formado. */
    public boolean validateToken(String token) {
        try {
            getClaims(token);
            return true;
        } catch (JwtException | IllegalArgumentException e) {
            // IllegalArgumentException: token null o vacio
            return false;
        }
    }

    /** Username (claim "sub") de un token valido. */
    public String extractUsername(String token) {
        return getClaims(token).getSubject();
    }

    private Claims getClaims(String token) {
        return Jwts.parser()
                .verifyWith(signingKey)
                .build()
                .parseSignedClaims(token)      // lanza JwtException si la firma no coincide o vencio
                .getPayload();
    }

    private static SecretKey getSigningKey(String secret) {
        return Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }
}
