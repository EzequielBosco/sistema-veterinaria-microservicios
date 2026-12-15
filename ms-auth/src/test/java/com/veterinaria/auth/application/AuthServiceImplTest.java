package com.veterinaria.auth.application;

import com.veterinaria.auth.domain.exception.CredencialesInvalidasException;
import com.veterinaria.auth.domain.exception.DuplicateUsernameException;
import com.veterinaria.auth.domain.model.Rol;
import com.veterinaria.auth.domain.model.Usuario;
import com.veterinaria.auth.domain.port.out.UsuarioRepositoryPort;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceImplTest {

    @Mock
    private UsuarioRepositoryPort usuarioRepository;

    // Reales: se prueba que el hash y el token funcionen de verdad, no solo que se llamen
    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
    private final JwtService jwtService = new JwtService("clave-de-test-de-al-menos-32-caracteres-para-hs256");

    private AuthServiceImpl authService() {
        return new AuthServiceImpl(usuarioRepository, passwordEncoder, jwtService);
    }

    @Test
    void register_guardaLaContrasenaConBCryptYDevuelveUnTokenValido() {
        when(usuarioRepository.existePorUsername("jorge")).thenReturn(false);

        String token = authService().register("jorge", "1234", Rol.ADMIN);

        ArgumentCaptor<Usuario> captor = ArgumentCaptor.forClass(Usuario.class);
        verify(usuarioRepository).guardar(captor.capture());
        Usuario guardado = captor.getValue();
        assertThat(guardado.getUsername()).isEqualTo("jorge");
        assertThat(guardado.getRol()).isEqualTo(Rol.ADMIN);
        assertThat(guardado.getPassword()).isNotEqualTo("1234").startsWith("$2a$");
        assertThat(passwordEncoder.matches("1234", guardado.getPassword())).isTrue();
        assertThat(jwtService.validateToken(token)).isTrue();
        assertThat(jwtService.extractUsername(token)).isEqualTo("jorge");
    }

    @Test
    void register_conUsernameExistente_lanzaDuplicateUsernameExceptionYNoGuarda() {
        when(usuarioRepository.existePorUsername("jorge")).thenReturn(true);

        assertThrows(DuplicateUsernameException.class, () -> authService().register("jorge", "1234", Rol.ADMIN));
        verify(usuarioRepository, never()).guardar(any(Usuario.class));
    }

    @Test
    void login_conCredencialesCorrectas_devuelveTokenDelUsuario() {
        when(usuarioRepository.buscarPorUsername("jorge")).thenReturn(Optional.of(usuario("1234")));

        String token = authService().login("jorge", "1234");

        assertThat(jwtService.validateToken(token)).isTrue();
        assertThat(jwtService.extractUsername(token)).isEqualTo("jorge");
    }

    @Test
    void login_conContrasenaIncorrecta_lanzaCredencialesInvalidasException() {
        when(usuarioRepository.buscarPorUsername("jorge")).thenReturn(Optional.of(usuario("1234")));

        assertThrows(CredencialesInvalidasException.class, () -> authService().login("jorge", "otra"));
    }

    @Test
    void login_conUsuarioInexistente_lanzaLaMismaExcepcionQueContrasenaIncorrecta() {
        when(usuarioRepository.buscarPorUsername("nadie")).thenReturn(Optional.empty());

        CredencialesInvalidasException ex = assertThrows(CredencialesInvalidasException.class,
                () -> authService().login("nadie", "1234"));
        assertThat(ex.getMessage()).isEqualTo(new CredencialesInvalidasException().getMessage());
    }

    private Usuario usuario(String passwordPlano) {
        return new Usuario(1L, "jorge", passwordEncoder.encode(passwordPlano), Rol.ADMIN);
    }
}
