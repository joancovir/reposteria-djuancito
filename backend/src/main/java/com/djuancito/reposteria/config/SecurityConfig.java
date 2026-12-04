package com.djuancito.reposteria.config;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import com.djuancito.reposteria.config.filter.JwtAuthenticationFilter;
import com.djuancito.reposteria.servicio.UserDetailsServiceImpl;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration; // ← ESTE ES EL BUENO
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;

import java.util.List; 
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthFilter;
    private final UserDetailsServiceImpl userDetailsServiceImpl;

    public SecurityConfig(JwtAuthenticationFilter jwtAuthFilter, UserDetailsServiceImpl userDetailsServiceImpl) {
        this.jwtAuthFilter = jwtAuthFilter;
        this.userDetailsServiceImpl = userDetailsServiceImpl;
    }
@Bean
    public AuthenticationProvider authenticationProvider() {
        DaoAuthenticationProvider authProvider = new DaoAuthenticationProvider();
        authProvider.setUserDetailsService(userDetailsServiceImpl);
        authProvider.setPasswordEncoder(passwordEncoder());
        return authProvider;
    }
  @Bean
public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
    http
        .cors(cors -> cors.configurationSource(corsConfigurationSource()))
        .csrf(csrf -> csrf.disable())
        .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .authorizeHttpRequests(auth -> auth

            // === RECURSOS ESTÁTICOS (Angular) ===
            .requestMatchers(
                "/", "/index.html", "/static/**", "/assets/**", "/favicon.ico",
                "/**/*.js", "/**/*.css", "/**/*.png", "/**/*.jpg", "/**/*.jpeg",
                "/**/*.svg", "/**/*.ico", "/**/*.json", "/**/*.woff", "/**/*.woff2", "/**/*.ttf"
            ).permitAll()

            // === CORS ===
            .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()

            // === LOGIN, REGISTRO Y RECUPERACIÓN DE CONTRASEÑA ===
            .requestMatchers(
                "/api/usuarios/login",
                "/api/usuarios/registro",
                "/api/usuarios/recuperar-password",
                "/api/usuarios/recuperar-password/validar",
                "/api/usuarios/restablecer-password"
            ).permitAll()

            // === PÚBLICOS (GET) ===
            .requestMatchers(HttpMethod.GET,
                "/api/productos/**",
                "/api/categorias/**",
                "/api/resenas",
                "/api/promociones/**", "/api/promociones/activas",
                "/api/adicionales", "/api/adicionales/**",
                "/api/temporada/**",
                "/api/config-tienda",
                "/api/config/garantias", "/api/config/garantia/**",
                "/api/config/qr/activos", "/api/qr/activos",
                "/api/productos-realizados"
            ).permitAll()

            // === CONTACTO PÚBLICO ===
            .requestMatchers(HttpMethod.POST, "/api/contacto").permitAll()

            // === CLIENTE AUTENTICADO ===
            .requestMatchers(
                "/api/usuarios/mi-perfil",
                "/api/usuarios/cambiar-password",
                "/api/pedidos", "/api/pedidos/**",
                "/api/contacto/mi-historial"
            ).authenticated()

            // === SOLO ADMINISTRADOR ===
            .requestMatchers("/api/usuarios/**").hasAuthority("ROLE_Administrador")
            .requestMatchers("/api/pedidos/todos", "/api/pedidos/**/estado").hasAuthority("ROLE_Administrador")
            .requestMatchers("/api/contacto/todos", "/api/contacto/usuario/**").hasAuthority("ROLE_Administrador")
            .requestMatchers("/api/pagos", "/api/pagos/**").hasAuthority("ROLE_Administrador")
            .requestMatchers("/api/dashboard/**").hasAuthority("ROLE_Administrador")
            .requestMatchers("/api/resenas/todas").hasAuthority("ROLE_Administrador")
            .requestMatchers(HttpMethod.PUT, "/api/resenas/**").hasAuthority("ROLE_Administrador")
            .requestMatchers("/api/config/qr", "/api/config/qr/**").hasAuthority("ROLE_Administrador")
            .requestMatchers("/api/config/garantias", "/api/config/garantias/**").hasAuthority("ROLE_Administrador")
            .requestMatchers(HttpMethod.POST, "/api/productos/**").hasAuthority("ROLE_Administrador")
            .requestMatchers(HttpMethod.PUT, "/api/productos/**").hasAuthority("ROLE_Administrador")
            .requestMatchers(HttpMethod.DELETE, "/api/productos/**").hasAuthority("ROLE_Administrador")
            .requestMatchers(HttpMethod.POST, "/api/promociones/**").hasAuthority("ROLE_Administrador")
            .requestMatchers(HttpMethod.PUT, "/api/promociones/**").hasAuthority("ROLE_Administrador")
            .requestMatchers(HttpMethod.DELETE, "/api/promociones/**").hasAuthority("ROLE_Administrador")
            .requestMatchers(HttpMethod.POST, "/api/adicionales/**").hasAuthority("ROLE_Administrador")
            .requestMatchers(HttpMethod.PUT, "/api/adicionales/**").hasAuthority("ROLE_Administrador")
            .requestMatchers(HttpMethod.DELETE, "/api/adicionales/**").hasAuthority("ROLE_Administrador")
            .requestMatchers("/api/cloudinary/**").hasAuthority("ROLE_Administrador")
            .requestMatchers("/api/archivos/**").hasAuthority("ROLE_Administrador")

            // === CUALQUIER OTRA RUTA API REQUIERE AUTENTICACIÓN ===
            .requestMatchers("/api/**").authenticated()

            // === RUTAS DEL FRONTEND (SPA) ===
            .anyRequest().permitAll()
        )
        .authenticationProvider(authenticationProvider())
        .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class);

    return http.build();
}

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOriginPatterns(List.of("*"));
        config.setAllowedMethods(List.of("*"));
        config.setAllowedHeaders(List.of("*"));
        config.setAllowCredentials(true);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }

    // ESTE ES EL BEAN QUE FALTABA Y HACÍA QUE TODO FALLE
    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration authenticationConfiguration) throws Exception {
        return authenticationConfiguration.getAuthenticationManager();
    }
}
