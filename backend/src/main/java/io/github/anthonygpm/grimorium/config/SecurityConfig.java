package io.github.anthonygpm.grimorium.config;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;

import io.github.anthonygpm.grimorium.auth.DiscordUserService;
import io.github.anthonygpm.grimorium.auth.UsuarioDetailsService;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    SecurityFilterChain filtros(HttpSecurity http,
                                SecurityContextRepository securityContextRepository,
                                ObjectProvider<ClientRegistrationRepository> registrosOAuth,
                                DiscordUserService discordUserService) throws Exception {
        http
                .authorizeHttpRequests(regras -> regras
                        .requestMatchers(HttpMethod.GET, "/api/convites/*").permitAll()
                        .requestMatchers(
                                "/api/status", "/error",
                                "/actuator/health",
                                "/api/docs", "/api/docs/**", "/swagger-ui/**",
                                "/api/auth/cadastro", "/api/auth/login", "/api/auth/provedores",
                                "/oauth2/**", "/login/oauth2/**")
                        .permitAll()
                        // API e tempo real exigem login; o resto é o front (HTML, JS, CSS), servido pelo
                        // próprio Spring em produção, e precisa abrir antes do login.
                        .requestMatchers("/api/**", "/ws", "/ws/**", "/actuator/**").authenticated()
                        .anyRequest().permitAll())
                // A API responde 401 em vez de redirecionar para uma página de login.
                .exceptionHandling(erros -> erros.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
                .securityContext(contexto -> contexto.securityContextRepository(securityContextRepository))
                // CSRF desligado: a sessão usa cookie SameSite=Lax e a API só aceita JSON,
                // que um site de terceiros não consegue enviar sem passar pelo CORS (que não liberamos).
                .csrf(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(logout -> logout
                        .logoutUrl("/api/auth/logout")
                        .logoutSuccessHandler(new HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT)));

        // Login com Discord só é ligado quando há credenciais configuradas (perfil "discord").
        if (registrosOAuth.getIfAvailable() != null) {
            http.oauth2Login(oauth -> oauth
                    .userInfoEndpoint(usuario -> usuario.userService(discordUserService))
                    .defaultSuccessUrl("/", true)
                    .failureUrl("/?erroLogin=discord"));
        }

        return http.build();
    }

    @Bean
    SecurityContextRepository securityContextRepository() {
        return new HttpSessionSecurityContextRepository();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    @Bean
    AuthenticationManager authenticationManager(UsuarioDetailsService usuarioDetailsService, PasswordEncoder passwordEncoder) {
        var provider = new DaoAuthenticationProvider(usuarioDetailsService);
        provider.setPasswordEncoder(passwordEncoder);
        return new ProviderManager(provider);
    }
}
