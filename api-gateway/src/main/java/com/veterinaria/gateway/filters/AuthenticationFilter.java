package com.veterinaria.gateway.filters;

import com.veterinaria.gateway.security.JwtService;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * Autenticacion centralizada: toda request que el gateway enruta tiene que traer
 * "Authorization: Bearer <token>" con un JWT valido emitido por ms-auth; si no, responde 401 y la
 * request nunca llega al microservicio. Los microservicios de negocio no validan tokens: confian en
 * que el gateway ya filtro.
 *
 * Es reactivo (WebFlux): usa ServerWebExchange/ServerHttpRequest, no HttpServletRequest.
 * Como todo GlobalFilter, solo corre en las requests que matchean una ruta: el frontend estatico
 * (/, /index.html) y /actuator del propio gateway no pasan por aca.
 */
@Component
public class AuthenticationFilter implements GlobalFilter, Ordered {

    static final String PREFIJO_PUBLICO = "/auth/";
    static final String BEARER = "Bearer ";
    static final String HEADER_USUARIO = "X-Auth-User";
    static final String HEADER_ROL = "X-Auth-Rol";

    private final JwtService jwtService;

    public AuthenticationFilter(JwtService jwtService) {
        this.jwtService = jwtService;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String path = exchange.getRequest().getPath().value();

        // Login y registro son publicos: es la forma de obtener el primer token
        if (path.startsWith(PREFIJO_PUBLICO)) {
            return chain.filter(exchange);
        }

        String authHeader = exchange.getRequest().getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (authHeader == null || !authHeader.startsWith(BEARER)) {
            return rechazar(exchange);
        }

        String token = authHeader.substring(BEARER.length());
        if (!jwtService.validateToken(token)) {
            return rechazar(exchange);
        }

        // Token valido: el microservicio recibe quien hace la request. header() REEMPLAZA el valor,
        // asi un cliente no puede hacerse pasar por otro mandando su propio X-Auth-User.
        ServerHttpRequest request = exchange.getRequest().mutate()
                .header(HEADER_USUARIO, jwtService.extractUsername(token))
                .header(HEADER_ROL, jwtService.extractRol(token))
                .build();
        return chain.filter(exchange.mutate().request(request).build());
    }

    /** 401 sin body: corta la cadena, la request no se reenvia al microservicio. */
    private Mono<Void> rechazar(ServerWebExchange exchange) {
        exchange.getResponse().setStatusCode(HttpStatus.UNAUTHORIZED);
        return exchange.getResponse().setComplete();
    }

    /** 0: despues del LoggingFilter (-1), que asi tambien registra los 401. */
    @Override
    public int getOrder() {
        return 0;
    }
}
