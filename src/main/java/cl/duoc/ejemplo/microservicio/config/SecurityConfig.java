
package cl.duoc.ejemplo.microservicio.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
public class SecurityConfig {

    // Validar permiso administrativo

    private boolean esAdministrador(Authentication usuario) {

        return usuario instanceof JwtAuthenticationToken jwt

                && "d52ac8b2-ce58-48df-be35-2d44a273291e"
                    .equals(jwt.getToken().getClaimAsString("azp"))

                && jwt.getAuthorities().stream()
                    .anyMatch(permiso -> permiso.getAuthority()
                        .equals("SCOPE_Tickets.Admin"));
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http)
            throws Exception {

        http
            .csrf(csrf -> csrf.disable())

            .sessionManagement(session ->
                session.sessionCreationPolicy(
                    SessionCreationPolicy.STATELESS
                )
            )

            .authorizeHttpRequests(auth -> auth

                // Permitir descarga de tickets

                .requestMatchers(
                    HttpMethod.GET,
                    "/tickets/usuario/**",
                    "/tickets/evento/**"
                )
                .access((authentication, context) -> {

                    var usuario = authentication.get();

                    boolean descarga =
                        usuario instanceof JwtAuthenticationToken

                        && usuario.getAuthorities().stream()
                            .anyMatch(permiso ->
                                permiso.getAuthority()
                                    .equals("SCOPE_Tickets.Download"));

                    return new AuthorizationDecision(
                        descarga || esAdministrador(usuario)
                    );
                })

                // Endpoints exclusivos del administrador

                .requestMatchers(
                    "/tickets/**",
                    "/microservicio/**",
                    "/resumenes/**"
                )
                .access((authentication, context) ->
                    new AuthorizationDecision(
                        esAdministrador(authentication.get())
                    )
                )

                // Bloquear rutas no autorizadas

                .anyRequest().denyAll()
            )

            .oauth2ResourceServer(oauth2 ->
                oauth2.jwt(Customizer.withDefaults())
            );

        return http.build();
    }
}
