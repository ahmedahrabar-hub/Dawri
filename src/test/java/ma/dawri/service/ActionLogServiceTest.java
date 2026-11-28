package ma.dawri.service;

import ma.dawri.dto.ComptePersonnel;
import ma.dawri.entity.ActionLog;
import ma.dawri.entity.ActionType;
import ma.dawri.entity.Role;
import ma.dawri.exception.BusinessRuleException;
import ma.dawri.repository.ActionLogRepository;
import ma.dawri.repository.BranchRepository;
import ma.dawri.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ActionLogServiceTest {
    private static final Instant MAINTENANT = Instant.parse("2026-11-28T12:00:00Z");
    private final ActionLogRepository repository = mock(ActionLogRepository.class);
    private final BranchRepository branches = mock(BranchRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final ActionLogService service = new ActionLogService(repository, branches, users,
            Clock.fixed(MAINTENANT, ZoneOffset.UTC));
    private final ComptePersonnel responsable = new ComptePersonnel(2L, "responsable@dawri.test", Role.RESPONSABLE, 7L);

    @AfterEach
    void nettoyer() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void uneActionCopieLIdentiteEtLOrganisationSansDonneesDeConnexion() {
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(responsable, null, List.of()));
        service.enregistrerCourant(ActionType.OUVERTURE, "GUICHET", 3L, 4L, null);
        var capture = ArgumentCaptor.forClass(ActionLog.class);
        verify(repository).save(capture.capture());
        assertThat(capture.getValue().getOccurredAt()).isEqualTo(MAINTENANT);
        assertThat(capture.getValue().getOrganizationId()).isEqualTo(7L);
        assertThat(capture.getValue().getActorEmail()).isEqualTo(responsable.email());
        assertThat(capture.getValue().getTargetId()).isEqualTo(3L);
        assertThat(capture.getValue().getDetails()).isNull();
    }

    @Test
    void unAppelSansPersonnelNeCreePasUnFauxActeur() {
        service.enregistrerCourant(ActionType.OUVERTURE, "GUICHET", 3L, 4L, null);
        verifyNoInteractions(repository);
    }

    @Test
    void lesFiltresConserventToujoursLOrganisationDuLecteur() {
        var entree = new ActionLog(MAINTENANT, responsable, ActionType.CONNEXION, "COMPTE", 2L, null, null);
        when(repository.rechercher(eq(7L), eq(4L), eq(2L), eq(ActionType.CONNEXION), eq(MAINTENANT),
                isNull(), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(entree)));
        var resultat = service.rechercher(responsable, 4L, 2L, ActionType.CONNEXION, MAINTENANT, null, 0);
        assertThat(resultat.content()).hasSize(1);
        var capture = ArgumentCaptor.forClass(Pageable.class);
        verify(repository).rechercher(eq(7L), eq(4L), eq(2L), eq(ActionType.CONNEXION), eq(MAINTENANT), isNull(), capture.capture());
        assertThat(capture.getValue().getPageSize()).isEqualTo(25);
    }

    @Test
    void lesAgentsEtIntervallesInvalidesSontRefuses() {
        var agent = new ComptePersonnel(3L, "agent@dawri.test", Role.AGENT, 7L);
        assertThatThrownBy(() -> service.rechercher(agent, null, null, null, null, null, 0))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.options(agent)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.rechercher(responsable, null, null, null, null, null, -1))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> service.rechercher(responsable, null, null, null, MAINTENANT, MAINTENANT, 0))
                .isInstanceOf(BusinessRuleException.class);
        verifyNoInteractions(repository, branches, users);
    }
}
