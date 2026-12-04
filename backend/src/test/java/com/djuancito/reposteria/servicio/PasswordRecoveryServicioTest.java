package com.djuancito.reposteria.servicio;

import com.djuancito.reposteria.entidad.Usuario;
import com.djuancito.reposteria.repositorio.UsuarioRepositorio;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Date;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PasswordRecoveryServicioTest {

    private static final String TEST_SECRET = "413F4428472B4B6250655368566D5970337336763979244226452948404D6351";

    @Mock
    private UsuarioRepositorio usuarioRepositorio;

    @Mock
    private EmailServicio emailServicio;

    private PasswordEncoder passwordEncoder;
    private AtomicReference<Instant> relojActual;
    private PasswordRecoveryServicio servicio;

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder();
        relojActual = new AtomicReference<>(Instant.parse("2026-12-04T01:00:00Z"));
        Clock clock = new Clock() {
            @Override
            public ZoneOffset getZone() {
                return ZoneOffset.UTC;
            }

            @Override
            public Clock withZone(java.time.ZoneId zone) {
                return this;
            }

            @Override
            public Instant instant() {
                return relojActual.get();
            }
        };

        servicio = new PasswordRecoveryServicio(
                usuarioRepositorio,
                passwordEncoder,
                emailServicio,
                TEST_SECRET,
                "http://localhost:4200/",
                30,
                clock
        );
    }

    private Usuario crearUsuario(String email, String rawPassword) {
        Usuario u = new Usuario();
        u.setUsuarioId(10);
        u.setNombre("Ana López");
        u.setEmail(email);
        u.setPassword(passwordEncoder.encode(rawPassword));
        return u;
    }

    @Test
    void solicitarRecuperacion_correoRegistrado_enviaEnlaceConTokenTemporal() {
        Usuario usuario = crearUsuario("ana@correo.com", "ClaveAnterior1");
        when(usuarioRepositorio.findByEmailIgnoreCase("ana@correo.com")).thenReturn(Optional.of(usuario));

        servicio.solicitarRecuperacion("  ana@correo.com  ");

        ArgumentCaptor<String> enlaceCaptor = ArgumentCaptor.forClass(String.class);
        verify(emailServicio).enviarCorreoRecuperacion(
                eq("ana@correo.com"),
                eq("Ana López"),
                enlaceCaptor.capture(),
                eq(30L)
        );

        String enlace = enlaceCaptor.getValue();
        assertTrue(enlace.startsWith("http://localhost:4200/restablecer-contrasena?token="));
        String encodedToken = enlace.substring(enlace.indexOf("token=") + 6);
        String token = URLDecoder.decode(encodedToken, StandardCharsets.UTF_8);

        assertDoesNotThrow(() -> servicio.validarToken(token));
    }

    @Test
    void solicitarRecuperacion_correoNoRegistrado_noEnviaCorreoNiFalla() {
        when(usuarioRepositorio.findByEmailIgnoreCase("noexiste@correo.com")).thenReturn(Optional.empty());

        assertDoesNotThrow(() -> servicio.solicitarRecuperacion("noexiste@correo.com"));
        verifyNoInteractions(emailServicio);
    }

    @Test
    void solicitarRecuperacion_conFrontendPublicoYErrorEnEmail_propagaExcepcion() {
        PasswordRecoveryServicio servicioPublico = new PasswordRecoveryServicio(
                usuarioRepositorio,
                passwordEncoder,
                emailServicio,
                TEST_SECRET,
                "https://djuancito.onrender.com/",
                30,
                Clock.fixed(relojActual.get(), ZoneOffset.UTC)
        );
        Usuario usuario = crearUsuario("ana@correo.com", "ClaveAnterior1");
        when(usuarioRepositorio.findByEmailIgnoreCase("ana@correo.com")).thenReturn(Optional.of(usuario));
        doThrow(new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Error al enviar correo"))
                .when(emailServicio)
                .enviarCorreoRecuperacion(eq("ana@correo.com"), eq("Ana López"), anyString(), eq(30L));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> servicioPublico.solicitarRecuperacion("ana@correo.com"));
        assertEquals(HttpStatus.BAD_GATEWAY, ex.getStatusCode());

        ArgumentCaptor<String> enlaceCaptor = ArgumentCaptor.forClass(String.class);
        verify(emailServicio).enviarCorreoRecuperacion(
                eq("ana@correo.com"),
                eq("Ana López"),
                enlaceCaptor.capture(),
                eq(30L)
        );
        assertTrue(enlaceCaptor.getValue().startsWith("https://djuancito.onrender.com/restablecer-contrasena?token="));
    }

    @Test
    void restablecerPassword_tokenValido_actualizaPasswordYBloqueaReuso() {
        Usuario usuario = crearUsuario("ana@correo.com", "ClaveAnterior1");
        when(usuarioRepositorio.findByEmailIgnoreCase("ana@correo.com")).thenReturn(Optional.of(usuario));
        when(usuarioRepositorio.save(any(Usuario.class))).thenAnswer(inv -> inv.getArgument(0));

        String token = servicio.generarTokenRecuperacion(usuario);
        String hashOriginal = usuario.getPassword();

        servicio.restablecerPassword(token, "NuevaClave2026");

        assertNotEquals(hashOriginal, usuario.getPassword());
        assertTrue(passwordEncoder.matches("NuevaClave2026", usuario.getPassword()));
        verify(usuarioRepositorio).save(usuario);

        ResponseStatusException reusoEx = assertThrows(ResponseStatusException.class,
                () -> servicio.restablecerPassword(token, "OtraClave2026"));
        assertEquals(HttpStatus.BAD_REQUEST, reusoEx.getStatusCode());
        assertTrue(reusoEx.getReason().contains("ya fue utilizado"));

        ResponseStatusException validarReusoEx = assertThrows(ResponseStatusException.class,
                () -> servicio.validarToken(token));
        assertEquals(HttpStatus.BAD_REQUEST, validarReusoEx.getStatusCode());
    }

    @Test
    void restablecerPassword_tokenExpirado_retornaErrorClaro() {
        Usuario usuario = crearUsuario("ana@correo.com", "ClaveAnterior1");
        String token = servicio.generarTokenRecuperacion(usuario);

        relojActual.set(relojActual.get().plusSeconds(31 * 60));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> servicio.restablecerPassword(token, "NuevaClave2026"));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        assertTrue(ex.getReason().contains("expirado"));
    }

    @Test
    void validarToken_tokenDeLoginNormal_esRechazadoComoInvalido() {
        String loginToken = Jwts.builder()
                .setSubject("ana@correo.com")
                .setIssuedAt(Date.from(relojActual.get()))
                .setExpiration(Date.from(relojActual.get().plusSeconds(3600)))
                .signWith(Keys.hmacShaKeyFor(Decoders.BASE64.decode(TEST_SECRET)), SignatureAlgorithm.HS256)
                .compact();

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> servicio.validarToken(loginToken));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        assertTrue(ex.getReason().contains("inválido"));
    }

    @Test
    void restablecerPassword_passwordMuyCorta_retornaBadRequest() {
        Usuario usuario = crearUsuario("ana@correo.com", "ClaveAnterior1");
        String token = servicio.generarTokenRecuperacion(usuario);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> servicio.restablecerPassword(token, "123"));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        verify(usuarioRepositorio, never()).save(any());
    }
}
