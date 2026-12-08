package io.github.anthonygpm.grimorium.realtime;

import java.security.Principal;
import java.util.Map;

import org.springframework.context.annotation.Configuration;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.security.core.Authentication;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;
import org.springframework.web.socket.server.support.DefaultHandshakeHandler;

import io.github.anthonygpm.grimorium.auth.UsuarioPrincipal;

/**
 * Configura o broker STOMP sobre WebSocket em {@code /ws}, reutilizando
 * a sessão HTTP autenticada e autorizando assinaturas por mesa.
 */
@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    private final AutorizadorDeTopicoInterceptor autorizador;

    public WebSocketConfig(AutorizadorDeTopicoInterceptor autorizador) {
        this.autorizador = autorizador;
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry config) {
        config.enableSimpleBroker("/topic", "/queue");
        config.setApplicationDestinationPrefixes("/app");
        config.setUserDestinationPrefix("/user");
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint("/ws")
                .setHandshakeHandler(new DefaultHandshakeHandler() {
                    @Override
                    protected Principal determineUser(ServerHttpRequest request, WebSocketHandler wsHandler,
                                                      Map<String, Object> attributes) {
                        Principal original = super.determineUser(request, wsHandler, attributes);
                        if (original instanceof Authentication auth
                                && auth.getPrincipal() instanceof UsuarioPrincipal usuario) {
                            return new SessaoUsuarioPrincipal(usuario);
                        }
                        return original;
                    }
                });
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(autorizador);
    }
}
