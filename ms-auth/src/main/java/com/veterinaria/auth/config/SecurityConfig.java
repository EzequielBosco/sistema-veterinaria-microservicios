package com.veterinaria.auth.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Reemplaza la configuracion por defecto de Spring Security (que pide login en todos los endpoints).
 * ms-auth EMITE tokens, no los valida: /auth/register y /auth/login tienen que ser publicos (si no,
 * no habria forma de obtener el primer token), igual que Actuator y Swagger. Quien protege los
 * endpoints de negocio es el AuthenticationFilter del api-gateway.
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
                // API REST sin cookies de sesion: CSRF no aplica (y bloquearia los POST de login/registro)
                .csrf(AbstractHttpConfigurer::disable)
                // Stateless: la "sesion" es el token que guarda el cliente, no una HttpSession
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/auth/**").permitAll()   // login y registro
                        .anyRequest().permitAll());                // Actuator, Swagger y /error
        return http.build();
    }

    /** BCrypt: hash lento y con sal aleatoria incluida, el mismo password da hashes distintos. */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
