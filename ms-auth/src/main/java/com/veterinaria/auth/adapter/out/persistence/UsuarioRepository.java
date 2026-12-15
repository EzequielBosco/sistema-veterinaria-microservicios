package com.veterinaria.auth.adapter.out.persistence;

import com.veterinaria.auth.domain.model.Usuario;
import com.veterinaria.auth.domain.port.out.UsuarioRepositoryPort;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * Adaptador de salida: implementa el puerto de persistencia con Spring Data JPA.
 * Los finders los genera Spring Data a partir del nombre del método.
 */
@Repository
public interface UsuarioRepository extends JpaRepository<Usuario, Long>, UsuarioRepositoryPort {

    Optional<Usuario> findByUsername(String username);

    boolean existsByUsername(String username);

    @Override
    default Optional<Usuario> buscarPorUsername(String username) {
        return findByUsername(username);
    }

    @Override
    default boolean existePorUsername(String username) {
        return existsByUsername(username);
    }

    @Override
    default Usuario guardar(Usuario usuario) {
        return save(usuario);
    }
}
