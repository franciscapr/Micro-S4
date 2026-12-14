
package cl.duoc.ejemplo.consumidor.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http) throws Exception {

        http
            .csrf(csrf -> csrf.disable())

            .sessionManagement(session ->
                session.sessionCreationPolicy(
                    SessionCreationPolicy.STATELESS
                )
            )

            .authorizeHttpRequests(auth -> auth

                .requestMatchers(
                    "/consumidor/procesar",
                    "/consumidor/estado"
                )
                .access((authentication, context) -> {

                    var usuario = authentication.get();

                    boolean autorizado =
                        usuario instanceof JwtAuthenticationToken jwt

                        && "d52ac8b2-ce58-48df-be35-2d44a273291e"
                            .equals(
                                jwt.getToken()
                                    .getClaimAsString("azp")
                            )

                        && jwt.getAuthorities()
                            .stream()
                            .anyMatch(permiso ->
                                permiso.getAuthority()
                                    .equals("SCOPE_Tickets.Admin")
                            );

                    return new AuthorizationDecision(
                        autorizado
                    );
                })

                .anyRequest().denyAll()
            )

            .oauth2ResourceServer(oauth2 ->
                oauth2.jwt(Customizer.withDefaults())
            );

        return http.build();
    }
}
