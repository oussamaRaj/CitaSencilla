package com.citafacil.security;

import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;
import com.citafacil.entity.user.User;
import com.citafacil.repository.UserRepository;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.util.List;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    // Solo se ejecuta y se carga lo que viene de esta misma web. Si algún día se cuela código, no funciona
    // La huella permite un único estilo dentro de las páginas: el que activa la transición entre ellas
    private static final String CONTENT_POLICY = "default-src 'self'; script-src 'self'; "
            + "style-src 'self' 'sha256-Ngvvth3plOsBTn7B8lkGqas66JJgMv74SWTaougjSJk='; "
            + "img-src 'self' data:; connect-src 'self'; object-src 'none'; base-uri 'self'; "
            + "form-action 'self'; frame-ancestors 'none'";

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            Converter<Jwt, AbstractAuthenticationToken> jwtAuthenticationConverter)
            throws Exception {

        http
                .csrf(csrf -> csrf.disable())
                .headers(headers -> headers
                        .contentSecurityPolicy(csp -> csp.policyDirectives(CONTENT_POLICY))
                        .referrerPolicy(referrer -> referrer.policy(ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN))
                        .permissionsPolicyHeader(permissions ->
                                permissions.policy("camera=(), microphone=(), geolocation=(), payment=()")))
                .cors(Customizer.withDefaults())   // orígenes en CorsConfig
                .sessionManagement(session ->
                        session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))

                .authorizeHttpRequests(auth -> auth

                        // Públicas
                        .requestMatchers(
                                "/api/auth/**",
                                "/swagger-ui/**",
                                "/swagger-ui.html",
                                "/v3/api-docs/**"
                        ).permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/users", "/api/support").permitAll()

                        // La web (FrontendConfig). Los datos siguen protegidos en /api
                        .requestMatchers(HttpMethod.GET,
                                "/", "/*.html", "/robots.txt", "/sitemap.xml", "/css/**", "/js/**", "/pages/**", "/assets/**"
                        ).permitAll()

                        // Usuarios: listado completo solo ADMIN
                        // (el resto lo controla @PreAuthorize en UserController)
                        .requestMatchers(HttpMethod.GET, "/api/users").hasRole("ADMIN")

                        // Administración de la plataforma
                        .requestMatchers("/api/admin/**").hasRole("ADMIN")

                        // Cualquier usuario registrado puede solicitar el alta de su negocio
                        .requestMatchers(HttpMethod.POST, "/api/businesses").authenticated()

                        // Negocios, servicios y horarios:
                        // cualquier usuario autenticado puede consultar
                        .requestMatchers(HttpMethod.GET,
                                "/api/businesses/**",
                                "/api/offered-services/**",
                                "/api/working_hours/**",
                                "/api/professionals/**",
                                "/api/closed-periods/**").authenticated()

                        // ...pero solo dueños y admin pueden crear, modificar o borrar
                        .requestMatchers(
                                "/api/businesses/**",
                                "/api/offered-services/**",
                                "/api/working_hours/**",
                                "/api/professionals/**",
                                "/api/closed-periods/**"
                        ).hasAnyRole("BUSINESS_OWNER", "ADMIN")

                        // Citas: listado global solo ADMIN
                        .requestMatchers(HttpMethod.GET, "/api/appointments").hasRole("ADMIN")

                        // Resto de citas: con sesión. AppointmentService comprueba que la cita o el negocio sean suyos
                        .requestMatchers("/api/appointments/**").authenticated()

                        .anyRequest().authenticated()
                )

                .oauth2ResourceServer(oauth2 ->
                        oauth2.jwt(jwt ->
                                jwt.jwtAuthenticationConverter(jwtAuthenticationConverter)
                        )
                );

        return http.build();
    }

    // El rol se lee de la base de datos y no del JWT: un bloqueo, una cuenta eliminada
    // o un negocio recién aprobado se notan al momento, sin esperar a que caduque la sesión
    @Bean
    public Converter<Jwt, AbstractAuthenticationToken> jwtAuthenticationConverter(UserRepository users) {
        return jwt -> {
            User user = users.findById(Long.valueOf(jwt.getSubject()))
                    .filter(found -> !found.isBlocked() && isCurrent(jwt, found))
                    .orElseThrow(() -> new InvalidBearerTokenException("La cuenta ya no puede entrar"));
            return new JwtAuthenticationToken(jwt,
                    List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name())));
        };
    }

    // Al cambiar la contraseña se cierran las sesiones que ya estaban abiertas
    private static boolean isCurrent(Jwt jwt, User user) {
        return user.getSessionsValidFrom() == null
                || (jwt.getIssuedAt() != null && !jwt.getIssuedAt().isBefore(user.getSessionsValidFrom()));
    }
}
