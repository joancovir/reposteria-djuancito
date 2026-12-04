package com.djuancito.reposteria.controlador;

import com.djuancito.reposteria.repositorio.UsuarioRepositorio;
import com.djuancito.reposteria.servicio.JwtServicio;
import com.djuancito.reposteria.servicio.PasswordRecoveryServicio;
import com.djuancito.reposteria.servicio.UsuarioServicio;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class UsuarioControladorTest {

    @Mock
    private UsuarioServicio usuarioServicio;

    @Mock
    private AuthenticationManager authenticationManager;

    @Mock
    private JwtServicio jwtServicio;

    @Mock
    private UsuarioRepositorio usuarioRepositorio;

    @Mock
    private PasswordRecoveryServicio passwordRecoveryServicio;

    @InjectMocks
    private UsuarioControlador usuarioControlador;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(usuarioControlador).build();
    }

    @Test
    void solicitarRecuperacionPassword_retornaMensajeNeutro200() throws Exception {
        doNothing().when(passwordRecoveryServicio).solicitarRecuperacion("cliente@correo.com");

        mockMvc.perform(post("/api/usuarios/recuperar-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"cliente@correo.com\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value(
                        "Si el correo electrónico está registrado, recibirás un enlace para restablecer tu contraseña."
                ));
    }

    @Test
    void solicitarRecuperacionPassword_errorProveedorCorreo_noRespondeComoEnviado() throws Exception {
        doThrow(new ResponseStatusException(
                HttpStatus.BAD_GATEWAY,
                "No se pudo enviar el correo de recuperación en este momento. Intenta nuevamente más tarde."
        )).when(passwordRecoveryServicio).solicitarRecuperacion("cliente@correo.com");

        mockMvc.perform(post("/api/usuarios/recuperar-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"cliente@correo.com\"}"))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.message").value(
                        "No se pudo enviar el correo de recuperación en este momento. Intenta nuevamente más tarde."
                ));
    }

    @Test
    void solicitarRecuperacionPassword_errorInesperado_retorna500ConMensajeSeguro() throws Exception {
        doThrow(new RuntimeException("Falla interna"))
                .when(passwordRecoveryServicio).solicitarRecuperacion("cliente@correo.com");

        mockMvc.perform(post("/api/usuarios/recuperar-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"cliente@correo.com\"}"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.message").value(
                        "No se pudo procesar la solicitud en este momento. Intenta nuevamente más tarde."
                ));
    }

    @Test
    void validarTokenRecuperacion_tokenExpirado_retorna400ConMensajeClaro() throws Exception {
        doThrow(new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "El enlace de recuperación ha expirado. Solicita uno nuevo."))
                .when(passwordRecoveryServicio).validarToken("token-expirado");

        mockMvc.perform(get("/api/usuarios/recuperar-password/validar")
                        .param("token", "token-expirado"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.valid").value(false))
                .andExpect(jsonPath("$.message").value(
                        "El enlace de recuperación ha expirado. Solicita uno nuevo."
                ));
    }

    @Test
    void restablecerPassword_tokenValido_retorna200() throws Exception {
        doNothing().when(passwordRecoveryServicio).restablecerPassword("token-ok", "NuevaClave123");

        mockMvc.perform(post("/api/usuarios/restablecer-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"token-ok\",\"nuevaPassword\":\"NuevaClave123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value(
                        "Tu contraseña ha sido restablecida exitosamente. Ya puedes iniciar sesión."
                ));
    }
}
