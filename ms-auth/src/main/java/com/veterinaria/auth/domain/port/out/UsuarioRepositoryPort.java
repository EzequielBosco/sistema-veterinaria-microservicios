package com.veterinaria.auth.domain.port.out;

import com.veterinaria.auth.domain.model.Usuario;

import java.util.Optional;

/** Puerto de salida: lo que el dominio necesita de la persistencia de usuarios (sin saber de JPA). */
public interface UsuarioRepositoryPort {
    Optional<Usuario> buscarPorUsername(String username);
    boolean existePorUsername(String username);
    Usuario guardar(Usuario usuario);
}
