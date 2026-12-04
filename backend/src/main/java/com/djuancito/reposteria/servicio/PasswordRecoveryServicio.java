package com.djuancito.reposteria.servicio;

import com.djuancito.reposteria.entidad.Usuario;
import com.djuancito.reposteria.repositorio.UsuarioRepositorio;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;
import jakarta.transaction.Transactional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.Key;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

@Service
public class PasswordRecoveryServicio {

    private static final Logger log = LoggerFactory.getLogger(PasswordRecoveryServicio.class);
    private static final String PURPOSE_CLAIM = "purpose";
    private static final String PASSWORD_HASH_CLAIM = "ph";
    private static final String PASSWORD_RESET_PURPOSE = "PASSWORD_RESET";
    private static final int MIN_PASSWORD_LENGTH = 6;
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");

    private final UsuarioRepositorio usuarioRepositorio;
    private final PasswordEncoder passwordEncoder;
    private final EmailServicio emailServicio;
    private final String jwtSecret;
    private final String frontendUrl;
    private final long expirationMinutes;
    private final Clock clock;
    private final SecureRandom secureRandom = new SecureRandom();
    private final Map<String, Instant> tokensUtilizados = new ConcurrentHashMap<>();

    @Autowired
    public PasswordRecoveryServicio(
            UsuarioRepositorio usuarioRepositorio,
            PasswordEncoder passwordEncoder,
            EmailServicio emailServicio,
            @Value("${jwt.secret}") String jwtSecret,
            @Value("${app.frontend-url:http://localhost:4200}") String frontendUrl,
            @Value("${app.password-reset.expiration-minutes:30}") long expirationMinutes) {
        this(usuarioRepositorio, passwordEncoder, emailServicio, jwtSecret, frontendUrl, expirationMinutes, Clock.systemUTC());
    }

    PasswordRecoveryServicio(
            UsuarioRepositorio usuarioRepositorio,
            PasswordEncoder passwordEncoder,
            EmailServicio emailServicio,
            String jwtSecret,
            String frontendUrl,
            long expirationMinutes,
            Clock clock) {
        this.usuarioRepositorio = usuarioRepositorio;
        this.passwordEncoder = passwordEncoder;
        this.emailServicio = emailServicio;
        this.jwtSecret = jwtSecret;
        this.frontendUrl = normalizarUrlBase(frontendUrl);
        this.expirationMinutes = expirationMinutes > 0 ? expirationMinutes : 30;
        this.clock = clock;
    }

    /**
     * Inicia el proceso de recuperación sin revelar si el correo está registrado o no.
     */
    public void solicitarRecuperacion(String rawEmail) {
        String email = rawEmail == null ? "" : rawEmail.trim();
        if (email.isEmpty() || !EMAIL_PATTERN.matcher(email).matches()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ingresa un correo electrónico válido.");
        }

        Optional<Usuario> usuarioOpt = usuarioRepositorio.findByEmailIgnoreCase(email);
        if (usuarioOpt.isEmpty()) {
            log.debug("Solicitud de recuperación procesada sin coincidencia registrada.");
            return;
        }

        Usuario usuario = usuarioOpt.get();
        String token = generarTokenRecuperacion(usuario);
        String enlace = construirEnlaceRecuperacion(token);
        emailServicio.enviarCorreoRecuperacion(usuario.getEmail(), usuario.getNombre(), enlace, expirationMinutes);
    }

    /**
     * Valida que el token de recuperación exista, tenga firma válida, no haya expirado y no haya sido usado.
     */
    public void validarToken(String token) {
        validarYObtenerContexto(token);
    }

    /**
     * Valida el token y actualiza la contraseña del usuario garantizando un único uso.
     */
    @Transactional
    public void restablecerPassword(String token, String nuevaPassword) {
        if (nuevaPassword == null || nuevaPassword.trim().length() < MIN_PASSWORD_LENGTH) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "La nueva contraseña debe tener al menos " + MIN_PASSWORD_LENGTH + " caracteres."
            );
        }

        TokenContext context = validarYObtenerContexto(token);
        limpiarTokensExpirados();

        Instant previo = tokensUtilizados.putIfAbsent(context.jti(), context.expiracion());
        if (previo != null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Este enlace de recuperación ya fue utilizado. Solicita uno nuevo."
            );
        }

        try {
            Usuario usuario = context.usuario();
            usuario.setPassword(passwordEncoder.encode(nuevaPassword));
            usuarioRepositorio.save(usuario);
            log.info("Contraseña restablecida correctamente para usuarioId={}", usuario.getUsuarioId());
        } catch (RuntimeException ex) {
            tokensUtilizados.remove(context.jti());
            throw ex;
        }
    }

    String generarTokenRecuperacion(Usuario usuario) {
        Instant ahora = clock.instant();
        Instant expiracion = ahora.plusSeconds(expirationMinutes * 60);
        String jti = generarJtiSeguro();
        String passwordFingerprint = calcularFingerprintPassword(usuario.getPassword());

        return Jwts.builder()
                .setId(jti)
                .setSubject(usuario.getEmail())
                .claim(PURPOSE_CLAIM, PASSWORD_RESET_PURPOSE)
                .claim(PASSWORD_HASH_CLAIM, passwordFingerprint)
                .setIssuedAt(Date.from(ahora))
                .setExpiration(Date.from(expiracion))
                .signWith(obtenerClaveFirma(), SignatureAlgorithm.HS256)
                .compact();
    }

    private TokenContext validarYObtenerContexto(String token) {
        if (token == null || token.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El enlace de recuperación es inválido.");
        }

        Claims claims;
        try {
            claims = Jwts.parserBuilder()
                    .setSigningKey(obtenerClaveFirma())
                    .setClock(() -> Date.from(clock.instant()))
                    .build()
                    .parseClaimsJws(token.trim())
                    .getBody();
        } catch (ExpiredJwtException ex) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "El enlace de recuperación ha expirado. Solicita uno nuevo."
            );
        } catch (JwtException | IllegalArgumentException ex) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "El enlace de recuperación es inválido."
            );
        }

        String purpose = claims.get(PURPOSE_CLAIM, String.class);
        String jti = claims.getId();
        String email = claims.getSubject();
        String tokenPasswordFingerprint = claims.get(PASSWORD_HASH_CLAIM, String.class);
        Date expirationDate = claims.getExpiration();

        if (!PASSWORD_RESET_PURPOSE.equals(purpose)
                || jti == null || jti.isBlank()
                || email == null || email.isBlank()
                || tokenPasswordFingerprint == null || tokenPasswordFingerprint.isBlank()
                || expirationDate == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El enlace de recuperación es inválido.");
        }

        if (tokensUtilizados.containsKey(jti)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Este enlace de recuperación ya fue utilizado. Solicita uno nuevo."
            );
        }

        Usuario usuario = usuarioRepositorio.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "El enlace de recuperación es inválido."
                ));

        String actualFingerprint = calcularFingerprintPassword(usuario.getPassword());
        if (!MessageDigest.isEqual(
                tokenPasswordFingerprint.getBytes(StandardCharsets.UTF_8),
                actualFingerprint.getBytes(StandardCharsets.UTF_8))) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Este enlace de recuperación ya fue utilizado o ha quedado inválido. Solicita uno nuevo."
            );
        }

        return new TokenContext(usuario, jti, expirationDate.toInstant());
    }

    private String construirEnlaceRecuperacion(String token) {
        String encodedToken = URLEncoder.encode(token, StandardCharsets.UTF_8);
        return frontendUrl + "/restablecer-contrasena?token=" + encodedToken;
    }

    private String normalizarUrlBase(String url) {
        if (url == null || url.isBlank()) {
            return "http://localhost:4200";
        }
        String trimmed = url.trim();
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed;
    }

    private String generarJtiSeguro() {
        byte[] bytes = new byte[24];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private Key obtenerClaveFirma() {
        byte[] keyBytes = sha256((jwtSecret == null ? "" : jwtSecret) + ":password-reset-key-v1");
        return Keys.hmacShaKeyFor(keyBytes);
    }

    private String calcularFingerprintPassword(String passwordHash) {
        String base = (passwordHash == null ? "" : passwordHash) + ":" + (jwtSecret == null ? "" : jwtSecret);
        byte[] digest = sha256(base);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
    }

    private byte[] sha256(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return md.digest(input.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 no disponible", e);
        }
    }

    private void limpiarTokensExpirados() {
        Instant ahora = clock.instant();
        tokensUtilizados.entrySet().removeIf(entry -> entry.getValue().isBefore(ahora));
    }

    private record TokenContext(Usuario usuario, String jti, Instant expiracion) {
    }
}
