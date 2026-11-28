package ma.dawri.service.impl;

import lombok.RequiredArgsConstructor;
import ma.dawri.dto.BranchResponse;
import ma.dawri.dto.DisplayMessage;
import ma.dawri.dto.QrResponse;
import ma.dawri.security.QrSigningService;
import ma.dawri.mapper.TicketMapper;
import ma.dawri.dto.ServiceStatusResponse;
import ma.dawri.dto.WaitEstimate;
import ma.dawri.entity.Branch;
import ma.dawri.entity.ServiceType;
import ma.dawri.entity.TicketStatus;
import ma.dawri.exception.ResourceNotFoundException;
import ma.dawri.repository.BranchRepository;
import ma.dawri.repository.ServiceTypeRepository;
import ma.dawri.repository.TicketRepository;
import ma.dawri.service.BranchService;
import ma.dawri.service.ClosureService;
import ma.dawri.service.WaitTimeService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.List;

@Service
@RequiredArgsConstructor
public class BranchServiceImpl implements BranchService {

    private static final ZoneId FUSEAU = ZoneId.of("Africa/Casablanca");

    private final BranchRepository branchRepository;
    private final ServiceTypeRepository serviceTypeRepository;
    private final TicketRepository ticketRepository;
    private final WaitTimeService waitTimeService;
    private final TicketMapper ticketMapper;
    private final QrSigningService qrSigningService;
    private final ClosureService closures;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public BranchResponse getPublicView(Long branchId) {
        Branch agence = branchRepository.findById(branchId)
                .filter(Branch::isActive)
                .orElseThrow(() -> new ResourceNotFoundException("Agence introuvable"));

        List<ServiceStatusResponse> services = serviceTypeRepository.findByBranchIdAndActiveTrue(branchId).stream()
                .sorted(Comparator.comparing(ServiceType::getPrefix))
                .map(this::etatDuService)
                .toList();

        var maintenant = clock.instant().atZone(FUSEAU);
        boolean fermee = closures.estFermee(branchId, maintenant.toLocalDate());
        return new BranchResponse(
                agence.getId(),
                agence.getName(),
                agence.getOrganization().getName(),
                agence.getAddress(),
                agence.getOpeningTime(),
                agence.getClosingTime(),
                !fermee && agence.estOuverteA(maintenant.toLocalTime()),
                fermee,
                services);
    }

    @Override
    @Transactional(readOnly = true)
    public List<DisplayMessage> recentCalls(Long branchId) {
        return ticketRepository.findTop6ByServiceTypeBranchIdAndCalledAtIsNotNullOrderByCalledAtDesc(branchId).stream()
                .map(t -> ticketMapper.toDisplay(t, false))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public QrResponse qrCode(Long branchId) {
        Branch agence = branchRepository.findById(branchId)
                .orElseThrow(() -> new ResourceNotFoundException("Agence introuvable"));
        String chemin = "/?agence=" + branchId + "&qr=" + qrSigningService.signer(branchId);
        return new QrResponse(branchId, agence.getName(), chemin);
    }

    /** Un ticket pris maintenant arriverait derrière tous ceux qui attendent : position = nombre en attente. */
    private ServiceStatusResponse etatDuService(ServiceType service) {
        int enAttente = (int) ticketRepository.countByServiceTypeIdAndStatus(service.getId(), TicketStatus.WAITING);
        WaitEstimate estimation = waitTimeService.estimer(service, enAttente);
        return new ServiceStatusResponse(
                service.getId(),
                service.getName(),
                service.getPrefix(),
                enAttente,
                waitTimeService.guichetsOuverts(service.getId()),
                estimation.seconds(),
                estimation.label());
    }
}
