package ma.dawri.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ma.dawri.dto.AgentTicketResponse;
import ma.dawri.dto.CounterResponse;
import ma.dawri.mapper.TicketMapper;

import java.util.List;
import java.util.Optional;
import ma.dawri.entity.Counter;
import ma.dawri.entity.ActionType;
import ma.dawri.service.ActionLogService;
import ma.dawri.entity.TicketStatus;
import ma.dawri.event.CounterEvent;
import ma.dawri.exception.BusinessRuleException;
import ma.dawri.exception.ResourceNotFoundException;
import ma.dawri.mapper.CounterMapper;
import ma.dawri.repository.CounterRepository;
import ma.dawri.repository.TicketRepository;
import ma.dawri.service.CounterService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Ouverture, pause et fermeture des guichets.
 * Le guichet est verrouillé (FOR UPDATE) pour ne pas croiser un « appeler le suivant » simultané.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CounterServiceImpl implements CounterService {

    private final CounterRepository counterRepository;
    private final TicketRepository ticketRepository;
    private final CounterMapper counterMapper;
    private final TicketMapper ticketMapper;
    private final ActionLogService journal;

    /** L'état du guichet change le nombre de guichets ouverts, donc l'attente estimée : on le diffuse. */
    private final ApplicationEventPublisher events;

    @Override
    @Transactional
    public CounterResponse open(Long counterId) {
        Counter counter = trouver(counterId);
        counter.open();
        journal.enregistrerCourant(ActionType.OUVERTURE, "GUICHET", counterId, counter.getBranch().getId(), null);
        log.info("Guichet {} ouvert", counter.getNumber());
        events.publishEvent(new CounterEvent(counter.getId()));
        return counterMapper.toResponse(counter);
    }

    @Override
    @Transactional
    public CounterResponse pause(Long counterId) {
        Counter counter = trouver(counterId);
        verifierAucunTicketEnCours(counter, "mettre en pause");
        counter.pause();   // règle « seul un guichet ouvert peut être mis en pause » dans l'entité
        journal.enregistrerCourant(ActionType.PAUSE, "GUICHET", counterId, counter.getBranch().getId(), null);
        log.info("Guichet {} en pause", counter.getNumber());
        events.publishEvent(new CounterEvent(counter.getId()));
        return counterMapper.toResponse(counter);
    }

    @Override
    @Transactional
    public CounterResponse close(Long counterId) {
        Counter counter = trouver(counterId);
        verifierAucunTicketEnCours(counter, "fermer");
        counter.close();
        journal.enregistrerCourant(ActionType.FERMETURE, "GUICHET", counterId, counter.getBranch().getId(), null);
        log.info("Guichet {} fermé", counter.getNumber());
        events.publishEvent(new CounterEvent(counter.getId()));
        return counterMapper.toResponse(counter);
    }

    @Override
    @Transactional(readOnly = true)
    public List<CounterResponse> listByBranch(Long branchId) {
        return counterRepository.findByBranchIdOrderByNumberAsc(branchId).stream()
                .filter(Counter::isActive)
                .map(counterMapper::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AgentTicketResponse> currentTicket(Long counterId) {
        if (!counterRepository.existsById(counterId)) {
            throw new ResourceNotFoundException("Guichet introuvable");
        }
        return ticketRepository.findFirstByCounterIdAndStatus(counterId, TicketStatus.CALLED)
                .map(ticketMapper::toAgentResponse);
    }

    private Counter trouver(Long counterId) {
        return counterRepository.findByIdForUpdate(counterId)
                .orElseThrow(() -> new ResourceNotFoundException("Guichet introuvable"));
    }

    /** Un agent ne quitte pas son poste en laissant un citoyen appelé sans réponse. */
    private void verifierAucunTicketEnCours(Counter counter, String action) {
        if (ticketRepository.existsByCounterIdAndStatus(counter.getId(), TicketStatus.CALLED)) {
            throw new BusinessRuleException("Impossible de " + action + " le guichet " + counter.getNumber()
                    + " : un ticket est en cours (servez-le ou marquez-le absent)");
        }
    }
}
