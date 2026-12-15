package com.veterinaria.auth.application;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import io.jsonwebtoken.security.WeakKeyException;
import org.junit.jupiter.api.Test;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.junit.jupiter.api.Assertions.assertThrows;

class JwtServiceTest {

    private static final String SECRET = "clave-de-test-de-al-menos-32-caracteres-para-hs256";
    private static final SecretKey KEY = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));

    private final JwtService jwtService = new JwtService(SECRET);

    @Test
    void generateToken_incluyeUsernameRolYVencimientoA24Horas() {
        String token = jwtService.generateToken("jorge", "ADMIN");

        Claims claims = Jwts.parser().verifyWith(KEY).build().parseSignedClaims(token).getPayload();
        assertThat(claims.getSubject()).isEqualTo("jorge");
        assertThat(claims.get("rol", String.class)).isEqualTo("ADMIN");
        long duracion = claims.getExpiration().getTime() - claims.getIssuedAt().getTime();
        assertThat(duracion).isCloseTo(JwtService.EXPIRACION_MS, within(1000L));
    }

    @Test
    void generateToken_tieneTresPartesFirmadasConHS256() {
        String token = jwtService.generateToken("jorge", "ADMIN");

        assertThat(token.split("\\.")).hasSize(3);
        assertThat(Jwts.parser().verifyWith(KEY).build().parseSignedClaims(token).getHeader().getAlgorithm())
                .isEqualTo("HS256");
    }

    @Test
    void validateToken_conTokenPropio_esValidoYSeExtraeElUsername() {
        String token = jwtService.generateToken("jorge", "ADMIN");

        assertThat(jwtService.validateToken(token)).isTrue();
        assertThat(jwtService.extractUsername(token)).isEqualTo("jorge");
    }

    @Test
    void validateToken_conPayloadModificado_esInvalido() {
        String token = jwtService.generateToken("jorge", "VET");
        String[] partes = token.split("\\.");
        // Mismo header y firma, pero el payload dice ADMIN: la firma ya no coincide
        String payloadFalso = Base64.getUrlEncoder().withoutPadding().encodeToString(
                "{\"sub\":\"jorge\",\"rol\":\"ADMIN\"}".getBytes(StandardCharsets.UTF_8));

        assertThat(jwtService.validateToken(partes[0] + "." + payloadFalso + "." + partes[2])).isFalse();
    }

    @Test
    void validateToken_firmadoConOtraClave_esInvalido() {
        String token = new JwtService("otra-clave-distinta-de-al-menos-32-caracteres!!").generateToken("jorge", "ADMIN");

        assertThat(jwtService.validateToken(token)).isFalse();
    }

    @Test
    void validateToken_vencido_esInvalido() {
        String vencido = Jwts.builder()
                .subject("jorge")
                .issuedAt(new Date(System.currentTimeMillis() - 120_000))
                .expiration(new Date(System.currentTimeMillis() - 60_000))
                .signWith(KEY)
                .compact();

        assertThat(jwtService.validateToken(vencido)).isFalse();
    }

    @Test
    void validateToken_malFormadoVacioONull_esInvalido() {
        assertThat(jwtService.validateToken("eyJhbGcTokenFalso")).isFalse();
        assertThat(jwtService.validateToken("")).isFalse();
        assertThat(jwtService.validateToken(null)).isFalse();
    }

    @Test
    void constructor_conClaveDeMenosDe256Bits_falla() {
        assertThrows(WeakKeyException.class, () -> new JwtService("clave-corta-de-31-caracteres-xx"));
    }
}
