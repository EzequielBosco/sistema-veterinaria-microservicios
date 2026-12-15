package com.veterinaria.auth;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;

/**
 * Sin UserDetailsServiceAutoConfiguration: por defecto Spring Security crea un usuario "user" en memoria
 * con una contrasena aleatoria ("Using generated security password" en el log). Aca no sirve: los
 * usuarios estan en la tabla usuarios y el login lo resuelve AuthServiceImpl con BCrypt.
 */
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
public class MsAuthApplication {

    public static void main(String[] args) {
        SpringApplication.run(MsAuthApplication.class, args);
    }
}
