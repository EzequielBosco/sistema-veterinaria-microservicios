package com.veterinaria.gateway.filters;

import com.veterinaria.gateway.security.JwtService;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class AuthenticationFilterTest {

    private static final String SECRET = "clave-de-test-de-al-menos-32-caracteres-para-hs256";
    private static final SecretKey KEY = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));

    private final AuthenticationFilter filter = new AuthenticationFilter(new JwtService(SECRET));

    /** Cadena falsa: guarda el exchange que le llega (null si el filtro corto la cadena). */
    private final AtomicReference<ServerWebExchange> reenviado = new AtomicReference<>();
    private final GatewayFilterChain chain = ex -> {
        reenviado.set(ex);
        return Mono.empty();
    };

    @Test
    void rutasDeAuth_pasanSinToken() {
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.post("/auth/login"));

        StepVerifier.create(filter.filter(exchange, chain)).verifyComplete();

        assertThat(reenviado.get()).isNotNull();
        assertThat(exchange.getResponse().getStatusCode()).isNull();
    }

    @Test
    void sinHeaderAuthorization_responde401YNoReenvia() {
        assertRechazado(MockServerHttpRequest.get("/api/mascotas"));
    }

    @Test
    void authorizationSinPrefijoBearer_responde401() {
        assertRechazado(MockServerHttpRequest.get("/api/mascotas")
                .header(HttpHeaders.AUTHORIZATION, tokenValido("jorge", "ADMIN")));
        assertRechazado(MockServerHttpRequest.get("/api/mascotas")
                .header(HttpHeaders.AUTHORIZATION, "Basic am9yZ2U6MTIzNA=="));
    }

    @Test
    void tokenFalso_responde401() {
        assertRechazado(conBearer("/api/mascotas", "eyJhbGcTokenFalso"));
        assertRechazado(conBearer("/api/mascotas", ""));
    }

    @Test
    void tokenVencido_responde401() {
        String vencido = Jwts.builder()
                .subject("jorge")
                .claim("rol", "ADMIN")
                .issuedAt(new Date(System.currentTimeMillis() - 120_000))
                .expiration(new Date(System.currentTimeMillis() - 60_000))
                .signWith(KEY)
                .compact();

        assertRechazado(conBearer("/api/mascotas", vencido));
    }

    @Test
    void tokenFirmadoConOtraClave_responde401() {
        SecretKey otraClave = Keys.hmacShaKeyFor("otra-clave-distinta-de-al-menos-32-caracteres!!".getBytes(StandardCharsets.UTF_8));
        String token = Jwts.builder().subject("jorge").claim("rol", "ADMIN")
                .expiration(new Date(System.currentTimeMillis() + 60_000)).signWith(otraClave).compact();

        assertRechazado(conBearer("/api/mascotas", token));
    }

    @Test
    void tokenValido_reenviaConUsuarioYRolEnHeaders() {
        MockServerWebExchange exchange = MockServerWebExchange.from(conBearer("/api/turnos/1", tokenValido("jorge", "VET")));

        StepVerifier.create(filter.filter(exchange, chain)).verifyComplete();

        assertThat(reenviado.get()).isNotNull();
        HttpHeaders headers = reenviado.get().getRequest().getHeaders();
        assertThat(headers.get(AuthenticationFilter.HEADER_USUARIO)).containsExactly("jorge");
        assertThat(headers.get(AuthenticationFilter.HEADER_ROL)).containsExactly("VET");
        assertThat(exchange.getResponse().getStatusCode()).isNull();
    }

    @Test
    void tokenValido_reemplazaLosHeadersXAuthQueMandeElCliente() {
        MockServerWebExchange exchange = MockServerWebExchange.from(conBearer("/api/turnos", tokenValido("jorge", "VET"))
                .header(AuthenticationFilter.HEADER_USUARIO, "admin")
                .header(AuthenticationFilter.HEADER_ROL, "ADMIN"));

        StepVerifier.create(filter.filter(exchange, chain)).verifyComplete();

        HttpHeaders headers = reenviado.get().getRequest().getHeaders();
        assertThat(headers.get(AuthenticationFilter.HEADER_USUARIO)).containsExactly("jorge");
        assertThat(headers.get(AuthenticationFilter.HEADER_ROL)).containsExactly("VET");
    }

    @Test
    void correDespuesDelLoggingFilter() {
        assertThat(filter.getOrder()).isGreaterThan(new LoggingFilter().getOrder());
    }

    private void assertRechazado(MockServerHttpRequest.BaseBuilder<?> request) {
        reenviado.set(null);
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        StepVerifier.create(filter.filter(exchange, chain)).verifyComplete();

        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(reenviado.get()).as("la request no debe llegar al microservicio").isNull();
    }

    private static MockServerHttpRequest.BaseBuilder<?> conBearer(String path, String token) {
        return MockServerHttpRequest.get(path).header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
    }

    private static String tokenValido(String username, String rol) {
        return Jwts.builder()
                .subject(username)
                .claim("rol", rol)
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(KEY)
                .compact();
    }
}
