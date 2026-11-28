package ma.dawri.security;

import lombok.RequiredArgsConstructor;
import ma.dawri.dto.ComptePersonnel;
import ma.dawri.entity.Role;
import ma.dawri.repository.BranchRepository;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpHeaders;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessageType;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/** L'écran de la salle et les files publiques restent accessibles sans connexion. */
@Component
@RequiredArgsConstructor
public class StompSecurity implements ChannelInterceptor {

    private static final Pattern STATS = Pattern.compile("/topic/branch/([0-9]+)/stats");
    private static final Pattern PUBLIC = Pattern.compile(
            "/topic/(branch/[0-9]+/display|service/[0-9]+/queue|ticket/[A-Za-z0-9_-]+)");

    private final JwtService jwtService;
    private final BranchRepository branches;
    private final Map<String, String> sessionsResponsables = new ConcurrentHashMap<>();

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor entetes = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (entetes == null || entetes.getCommand() == null) {
            return message;
        }
        switch (entetes.getCommand()) {
            case CONNECT, STOMP -> connecter(entetes);
            case SUBSCRIBE -> verifierAbonnement(entetes);
            case SEND -> throw new AccessDeniedException("Publication réservée au serveur");
            default -> { }
        }
        return message;
    }

    private void connecter(StompHeaderAccessor entetes) {
        String authorization = entetes.getFirstNativeHeader(HttpHeaders.AUTHORIZATION);
        if (authorization == null) {
            return;
        }
        var authentication = jwtService.authentifier(authorization);
        entetes.setUser(authentication);
        if (authentication.getAuthorities().stream().anyMatch(role -> role.getAuthority().equals("ROLE_RESPONSABLE"))) {
            sessionsResponsables.put(entetes.getSessionId(), authorization);
        }
    }

    private void verifierAbonnement(StompHeaderAccessor entetes) {
        String destination = entetes.getDestination();
        if (destination != null && (PUBLIC.matcher(destination).matches()
                || (STATS.matcher(destination).matches() && responsableAutorise(entetes.getSessionId(), destination)))) {
            return;
        }
        throw new AccessDeniedException("Abonnement non autorisé");
    }

    /** Vérifie aussi les sessions déjà abonnées si leur jeton expire ou est invalidé. */
    public ChannelInterceptor sorties() {
        return new ChannelInterceptor() {
            @Override
            public Message<?> preSend(Message<?> message, MessageChannel channel) {
                var entetes = message.getHeaders();
                String destination = SimpMessageHeaderAccessor.getDestination(entetes);
                if (SimpMessageHeaderAccessor.getMessageType(entetes) == SimpMessageType.MESSAGE
                        && destination != null && STATS.matcher(destination).matches()
                        && !responsableAutorise(SimpMessageHeaderAccessor.getSessionId(entetes), destination)) {
                    return null;
                }
                return message;
            }
        };
    }

    @EventListener
    public void deconnecter(SessionDisconnectEvent event) {
        sessionsResponsables.remove(event.getSessionId());
    }

    private boolean responsableAutorise(String sessionId, String destination) {
        String authorization = sessionId == null ? null : sessionsResponsables.get(sessionId);
        if (authorization == null) {
            return false;
        }
        try {
            var agence = STATS.matcher(destination);
            var principal = jwtService.authentifier(authorization).getPrincipal();
            return agence.matches() && principal instanceof ComptePersonnel compte && compte.role() == Role.RESPONSABLE
                    && branches.existsByIdAndOrganizationId(Long.parseLong(agence.group(1)), compte.organizationId());
        } catch (AuthenticationException e) {
            sessionsResponsables.remove(sessionId, authorization);
            return false;
        } catch (NumberFormatException e) {
            return false;
        }
    }
}
