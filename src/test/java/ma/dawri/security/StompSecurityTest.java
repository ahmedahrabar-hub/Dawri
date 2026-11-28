package ma.dawri.security;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.messaging.Message;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessageType;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class StompSecurityTest {

    private static final String STATS = "/topic/branch/1/stats";
    private static final String SESSION = "client-test";
    private static final String AUTHORIZATION = "Bearer jeton-de-test";

    private final JwtService jwt = mock(JwtService.class);
    private final StompSecurity security = new StompSecurity(jwt);

    @Test
    void leCitoyenConserveLaFileEtNePeutNiConsulterLesStatsNiPublier() {
        Message<?> file = message(StompCommand.SUBSCRIBE, "/topic/service/1/queue", null);
        assertThat(security.preSend(file, null)).isSameAs(file);
        assertThatThrownBy(() -> security.preSend(message(StompCommand.SUBSCRIBE, STATS, null), null))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> security.preSend(message(StompCommand.SUBSCRIBE, "/topic/**", null), null))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> security.preSend(message(StompCommand.SEND, "/topic/branch/1/display", null), null))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void leResponsableRecoitLesStatsTantQueSonJetonResteValide() {
        var authentication = UsernamePasswordAuthenticationToken.authenticated("responsable", null,
                List.of(new SimpleGrantedAuthority("ROLE_RESPONSABLE")));
        when(jwt.authentifier(AUTHORIZATION)).thenReturn(authentication);
        security.preSend(message(StompCommand.CONNECT, null, AUTHORIZATION), null);
        Message<?> abonnement = message(StompCommand.SUBSCRIBE, STATS, null);
        assertThat(security.preSend(abonnement, null)).isSameAs(abonnement);

        var entetes = SimpMessageHeaderAccessor.create(SimpMessageType.MESSAGE);
        entetes.setSessionId(SESSION);
        entetes.setDestination(STATS);
        Message<?> statistiques = MessageBuilder.createMessage(new byte[0], entetes.getMessageHeaders());
        assertThat(security.sorties().preSend(statistiques, null)).isSameAs(statistiques);
        when(jwt.authentifier(AUTHORIZATION)).thenThrow(new BadCredentialsException("Expiré"));
        assertThat(security.sorties().preSend(statistiques, null)).isNull();
    }

    private Message<?> message(StompCommand commande, String destination, String authorization) {
        var entetes = StompHeaderAccessor.create(commande);
        entetes.setSessionId(SESSION);
        entetes.setDestination(destination);
        if (authorization != null) entetes.setNativeHeader(HttpHeaders.AUTHORIZATION, authorization);
        entetes.setLeaveMutable(true);
        return MessageBuilder.createMessage(new byte[0], entetes.getMessageHeaders());
    }
}
