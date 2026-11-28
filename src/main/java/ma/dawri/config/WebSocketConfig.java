package ma.dawri.config;

import lombok.RequiredArgsConstructor;
import ma.dawri.security.StompSecurity;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

/**
 * Temps réel avec WebSocket + STOMP.
 *
 * Le navigateur ouvre UNE connexion sur /ws, puis s'abonne aux « topics » qui l'intéressent :
 *   /topic/branch/{id}/display  : écran de la salle (ticket appelé → guichet)
 *   /topic/branch/{id}/stats    : tableau de bord du responsable de l'organisation
 *   /topic/service/{id}/queue       : indicateurs publics d'un service
 *   /topic/agent/service/{id}/queue : file détaillée pour les agents affectés au service
 *   /topic/ticket/{jeton}       : position et état du ticket, pour le citoyen
 *
 * Le serveur pousse les messages : plus besoin de recharger la page ni d'interroger l'API toutes les secondes.
 */
@Configuration
@EnableWebSocketMessageBroker
@RequiredArgsConstructor
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    private final StompSecurity stompSecurity;

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(stompSecurity);
    }

    @Override
    public void configureClientOutboundChannel(ChannelRegistration registration) {
        registration.interceptors(stompSecurity.sorties());
    }

    /** Adresse de connexion : ws://localhost:8080/ws */
    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint("/ws");
    }

    /** Broker en mémoire : il distribue chaque message publié sur /topic/... à tous ses abonnés. */
    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        registry.enableSimpleBroker("/topic");
        registry.setApplicationDestinationPrefixes("/app");
    }
}
