package ma.dawri.service.impl;

import lombok.RequiredArgsConstructor;
import ma.dawri.dto.LiveStatsResponse;
import ma.dawri.dto.LiveStatsResponse.ServiceLive;
import ma.dawri.entity.CounterStatus;
import ma.dawri.entity.ServiceType;
import ma.dawri.entity.TicketStatus;
import ma.dawri.exception.ResourceNotFoundException;
import ma.dawri.repository.BranchRepository;
import ma.dawri.repository.CounterRepository;
import ma.dawri.repository.ServiceTypeRepository;
import ma.dawri.repository.TicketRepository;
import ma.dawri.service.LiveStatsService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.List;

@Service
@RequiredArgsConstructor
public class LiveStatsServiceImpl implements LiveStatsService {

    private static final ZoneId FUSEAU = ZoneId.of("Africa/Casablanca");

    private final BranchRepository branchRepository;
    private final ServiceTypeRepository serviceTypeRepository;
    private final CounterRepository counterRepository;
    private final TicketRepository ticketRepository;

    @Override
    @Transactional(readOnly = true)
    public LiveStatsResponse calculer(Long branchId) {
        if (!branchRepository.existsById(branchId)) {
            throw new ResourceNotFoundException("Agence introuvable");
        }
        LocalDate jour = LocalDate.now(FUSEAU);

        List<ServiceLive> services = serviceTypeRepository.findByBranchIdAndActiveTrue(branchId).stream()
                .sorted(Comparator.comparing(ServiceType::getPrefix))
                .map(s -> new ServiceLive(s.getId(), s.getName(),
                        ticketRepository.countByServiceTypeIdAndStatus(s.getId(), TicketStatus.WAITING),
                        ticketRepository.countByServiceTypeIdAndStatusAndTicketDate(s.getId(), TicketStatus.SERVED, jour)))
                .toList();

        // Les totaux de l'agence sont la somme des services affichés : les deux ne peuvent pas se contredire
        long waiting = services.stream().mapToLong(ServiceLive::waiting).sum();
        long served = services.stream().mapToLong(ServiceLive::servedToday).sum();

        return new LiveStatsResponse(
                branchId,
                waiting,
                ticketRepository.countByServiceTypeBranchIdAndStatus(branchId, TicketStatus.CALLED),
                served,
                ticketRepository.countByServiceTypeBranchIdAndStatusAndTicketDate(branchId, TicketStatus.NO_SHOW, jour),
                ticketRepository.countByServiceTypeBranchIdAndStatusAndTicketDate(branchId, TicketStatus.CANCELLED, jour),
                counterRepository.countByBranchIdAndStatus(branchId, CounterStatus.OPEN),
                arrondi(ticketRepository.attenteMoyenneSecondes(branchId, jour)),
                arrondi(ticketRepository.dureeServiceMoyenneSecondes(branchId, jour)),
                services);
    }

    private static Integer arrondi(Double secondes) {
        return secondes == null ? null : (int) Math.round(secondes);
    }
}
