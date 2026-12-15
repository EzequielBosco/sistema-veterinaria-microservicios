package com.veterinaria.auth.application;

import com.veterinaria.auth.domain.exception.CredencialesInvalidasException;
import com.veterinaria.auth.domain.exception.DuplicateUsernameException;
import com.veterinaria.auth.domain.model.Rol;
import com.veterinaria.auth.domain.model.Usuario;
import com.veterinaria.auth.domain.port.in.AuthService;
import com.veterinaria.auth.domain.port.out.UsuarioRepositoryPort;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Registro y login. Depende solo del puerto de salida, del PasswordEncoder (BCrypt, de SecurityConfig)
 * y de JwtService: no conoce los DTOs del adaptador web.
 */
@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {

    private final UsuarioRepositoryPort usuarioRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    @Override
    @Transactional
    public String register(String username, String password, Rol rol) {
        if (usuarioRepository.existePorUsername(username)) {
            throw new DuplicateUsernameException(username);
        }
        Usuario usuario = new Usuario(null, username, passwordEncoder.encode(password), rol);
        usuarioRepository.guardar(usuario);
        return jwtService.generateToken(usuario.getUsername(), usuario.getRol().name());
    }

    @Override
    @Transactional(readOnly = true)
    public String login(String username, String password) {
        Usuario usuario = usuarioRepository.buscarPorUsername(username)
                .orElseThrow(CredencialesInvalidasException::new);
        // BCrypt: vuelve a hashear la contrasena recibida con la sal guardada en el hash y compara
        if (!passwordEncoder.matches(password, usuario.getPassword())) {
            throw new CredencialesInvalidasException();
        }
        return jwtService.generateToken(usuario.getUsername(), usuario.getRol().name());
    }
}
