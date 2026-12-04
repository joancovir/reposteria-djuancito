package com.djuancito.reposteria.controlador;

import com.djuancito.reposteria.entidad.*;
import com.djuancito.reposteria.entidad.dto.AuthResponseDTO;
import com.djuancito.reposteria.entidad.dto.PasswordChangeDTO;
import com.djuancito.reposteria.entidad.dto.PasswordRecoveryRequestDTO;
import com.djuancito.reposteria.entidad.dto.PasswordResetRequestDTO;
import com.djuancito.reposteria.repositorio.UsuarioRepositorio;
import com.djuancito.reposteria.servicio.JwtServicio;
import com.djuancito.reposteria.servicio.PasswordRecoveryServicio;
import com.djuancito.reposteria.servicio.UsuarioServicio;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/usuarios")
@CrossOrigin(origins = "*")
public class UsuarioControlador {

    private static final Logger log = LoggerFactory.getLogger(UsuarioControlador.class);

    @Autowired private UsuarioServicio usuarioServicio;
    @Autowired private AuthenticationManager authenticationManager;
    @Autowired private JwtServicio jwtServicio;
    @Autowired private UsuarioRepositorio usuarioRepositorio;
    @Autowired private PasswordRecoveryServicio passwordRecoveryServicio;

    @PostMapping("/registro")
    public ResponseEntity<?> registrarUsuario(@RequestBody Usuario usuario) {
        try {
            Usuario nuevo = usuarioServicio.registrarUsuario(usuario);
            return new ResponseEntity<>(nuevo, HttpStatus.CREATED);
        } catch (IllegalStateException e) {
            return new ResponseEntity<>(e.getMessage(), HttpStatus.BAD_REQUEST);
        }
    }

    @PostMapping("/login")
    public ResponseEntity<?> loginUsuario(@RequestBody Map<String, String> credenciales) {
        String email = credenciales.get("email");
        String password = credenciales.get("password");

        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(email, password)
        );

        UserDetails userDetails = (UserDetails) authentication.getPrincipal();
        Usuario usuario = usuarioRepositorio.findByEmail(email)
                .orElseThrow(() -> new RuntimeException("Usuario no encontrado"));

        String token = jwtServicio.generateToken(usuario, userDetails);
        return ResponseEntity.ok(new AuthResponseDTO(token));
    }

    @PostMapping("/recuperar-password")
    public ResponseEntity<Map<String, String>> solicitarRecuperacionPassword(
            @RequestBody(required = false) PasswordRecoveryRequestDTO request) {
        try {
            String email = request != null ? request.getEmail() : null;
            passwordRecoveryServicio.solicitarRecuperacion(email);
            return ResponseEntity.ok(Map.of(
                    "message",
                    "Si el correo electrónico está registrado, recibirás un enlace para restablecer tu contraseña."
            ));
        } catch (ResponseStatusException e) {
            String mensaje = e.getReason() != null ? e.getReason() : "No se pudo procesar la solicitud.";
            return ResponseEntity.status(e.getStatusCode()).body(Map.of("message", mensaje));
        } catch (Exception e) {
            log.error("Error inesperado al procesar la solicitud de recuperación de contraseña", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(Map.of(
                    "message",
                    "No se pudo procesar la solicitud en este momento. Intenta nuevamente más tarde."
            ));
        }
    }

    @GetMapping("/recuperar-password/validar")
    public ResponseEntity<Map<String, Object>> validarTokenRecuperacion(@RequestParam(required = false) String token) {
        try {
            passwordRecoveryServicio.validarToken(token);
            return ResponseEntity.ok(Map.of(
                    "valid", true,
                    "message", "Enlace de recuperación válido."
            ));
        } catch (ResponseStatusException e) {
            String mensaje = e.getReason() != null ? e.getReason() : "El enlace de recuperación es inválido.";
            return ResponseEntity.status(e.getStatusCode()).body(Map.of(
                    "valid", false,
                    "message", mensaje
            ));
        }
    }

    @PostMapping("/restablecer-password")
    public ResponseEntity<Map<String, String>> restablecerPassword(
            @RequestBody(required = false) PasswordResetRequestDTO request) {
        try {
            String token = request != null ? request.getToken() : null;
            String nuevaPassword = request != null ? request.getNuevaPassword() : null;
            passwordRecoveryServicio.restablecerPassword(token, nuevaPassword);
            return ResponseEntity.ok(Map.of(
                    "message",
                    "Tu contraseña ha sido restablecida exitosamente. Ya puedes iniciar sesión."
            ));
        } catch (ResponseStatusException e) {
            String mensaje = e.getReason() != null ? e.getReason() : "No se pudo restablecer la contraseña.";
            return ResponseEntity.status(e.getStatusCode()).body(Map.of("message", mensaje));
        }
    }

    @GetMapping("/mi-perfil")
    public ResponseEntity<Usuario> obtenerMiPerfil() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        String email = auth.getName();
        Usuario usuario = usuarioRepositorio.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuario no encontrado"));
        return ResponseEntity.ok(usuario);
    }

    @PutMapping("/mi-perfil")
    public ResponseEntity<Usuario> actualizarMiPerfil(@RequestBody Usuario datos) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        String email = auth.getName();
        Usuario actualizado = usuarioServicio.actualizarPerfil(email, datos);
        return ResponseEntity.ok(actualizado);
    }

    @PostMapping("/cambiar-password")
    public ResponseEntity<?> cambiarPassword(@RequestBody PasswordChangeDTO dto) {
        try {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            String email = auth.getName();
            usuarioServicio.cambiarPassword(email, dto);
            return ResponseEntity.ok("Contraseña cambiada exitosamente");
        } catch (ResponseStatusException e) {
            return ResponseEntity.status(e.getStatusCode()).body(e.getReason());
        }
    }

    @GetMapping("/todos")
    @PreAuthorize("hasAuthority('ROLE_Administrador')")
    public ResponseEntity<List<Usuario>> obtenerTodosLosUsuarios() {
        return ResponseEntity.ok(usuarioServicio.obtenerTodosLosUsuarios());
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('ROLE_Administrador')")
    public ResponseEntity<Usuario> actualizarUsuarioPorAdmin(
            @PathVariable Integer id,
            @RequestBody Map<String, Object> campos) {
        Usuario actualizado = usuarioServicio.actualizarUsuarioPorAdmin(id, campos);
        return ResponseEntity.ok(actualizado);
    }
}