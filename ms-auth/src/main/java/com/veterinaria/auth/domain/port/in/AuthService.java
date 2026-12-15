package com.veterinaria.auth.domain.port.in;

import com.veterinaria.auth.domain.model.Rol;

/**
 * Puerto de entrada: casos de uso de autenticacion. Ambos devuelven el token JWT del usuario.
 * Recibe datos simples y no los DTOs web, para que el dominio no dependa del adaptador REST.
 */
public interface AuthService {

    /** Registra un usuario (guarda la contrasena con BCrypt) y devuelve su token. */
    String register(String username, String password, Rol rol);

    /** Verifica las credenciales y devuelve un token nuevo. */
    String login(String username, String password);
}
