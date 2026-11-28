package ma.dawri.service.impl;

import ma.dawri.dto.AppointmentResponse;
import ma.dawri.dto.AppointmentSlotResponse;
import ma.dawri.dto.AppointmentSlotsResponse;
import ma.dawri.dto.ComptePersonnel;
import ma.dawri.dto.CreateAppointmentRequest;
import ma.dawri.dto.CreateTicketRequest;
import ma.dawri.entity.ActionType;
import ma.dawri.entity.Appointment;
import ma.dawri.entity.AppointmentStatus;
import ma.dawri.entity.Priority;
import ma.dawri.entity.Role;
import ma.dawri.entity.ServiceType;
import ma.dawri.exception.BusinessRuleException;
import ma.dawri.exception.ResourceNotFoundException;
import ma.dawri.repository.AppointmentRepository;
import ma.dawri.repository.ServiceTypeRepository;
import ma.dawri.repository.TicketRepository;
import ma.dawri.service.ActionLogService;
import ma.dawri.service.AppointmentService;
import ma.dawri.service.ClosureService;
import ma.dawri.service.PhoneRetentionService;
import ma.dawri.service.TicketService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Objects;

@Service
public class AppointmentServiceImpl implements AppointmentService {
    private static final ZoneId FUSEAU = ZoneId.of("Africa/Casablanca");
    private static final SecureRandom RANDOM = new SecureRandom();
    private final AppointmentRepository appointments;
    private final ServiceTypeRepository services;
    private final TicketService ticketService;
    private final TicketRepository tickets;
    private final ActionLogService journal;
    private final ClosureService closures;
    private final Clock clock;
    private final Duration dureeCreneau;
    private final int joursReservation;

    public AppointmentServiceImpl(AppointmentRepository appointments, ServiceTypeRepository services,
            TicketService ticketService, TicketRepository tickets, ActionLogService journal, ClosureService closures, Clock clock,
            @Value("${dawri.appointments.slot-minutes:15}") int minutes,
            @Value("${dawri.appointments.booking-days:30}") int jours) {
        if (minutes < 1 || minutes > 1440 || jours < 1 || jours > 365) {
            throw new IllegalArgumentException("Configuration des créneaux de rendez-vous invalide");
        }
        this.appointments = appointments;
        this.services = services;
        this.ticketService = ticketService;
        this.tickets = tickets;
        this.journal = journal;
        this.closures = closures;
        this.clock = clock;
        this.dureeCreneau = Duration.ofMinutes(minutes);
        this.joursReservation = jours;
    }

    @Override
    @Transactional(readOnly = true)
    public AppointmentSlotsResponse slots(Long serviceId, LocalDate date) {
        ServiceType service = services.findById(serviceId)
                .orElseThrow(() -> new ResourceNotFoundException("Service introuvable"));
        verifierService(service);
        Instant maintenant = clock.instant();
        verifierDate(date, maintenant);
        LocalDate aujourdHui = maintenant.atZone(FUSEAU).toLocalDate();
        LocalDate limite = aujourdHui.plusDays(joursReservation);
        if (closures.estFermee(service.getBranch().getId(), date)) {
            return new AppointmentSlotsResponse(aujourdHui, limite, List.of(), true);
        }
        var reserves = appointments.findReserves(serviceId,
                date.atStartOfDay(FUSEAU).toInstant(), date.plusDays(1).atStartOfDay(FUSEAU).toInstant());
        var disponibles = horaires(service, date).stream()
                .filter(slot -> slot.startsAt().isAfter(maintenant))
                .filter(slot -> reserves.stream().noneMatch(a -> a.getStartsAt().isBefore(slot.endsAt())
                        && a.getEndsAt().isAfter(slot.startsAt()))).toList();
        return new AppointmentSlotsResponse(aujourdHui, limite, disponibles, false);
    }

    @Override
    @Transactional
    public AppointmentResponse book(CreateAppointmentRequest request) {
        // Le même verrou que pour les tickets sérialise les réservations d'un service.
        ServiceType service = services.findByIdForUpdate(request.serviceTypeId())
                .orElseThrow(() -> new ResourceNotFoundException("Service introuvable"));
        verifierService(service);
        Instant maintenant = clock.instant();
        LocalDate date = request.startsAt().atZone(FUSEAU).toLocalDate();
        verifierDate(date, maintenant);
        closures.verifierJourOuvert(service.getBranch().getId(), date);
        var slot = horaires(service, date).stream().filter(s -> s.startsAt().equals(request.startsAt()))
                .findFirst().orElseThrow(() -> new BusinessRuleException("Créneau hors des horaires de l'agence"));
        if (!slot.startsAt().isAfter(maintenant)) throw new BusinessRuleException("Ce créneau est passé");
        if (!appointments.findReserves(service.getId(), slot.startsAt(), slot.endsAt()).isEmpty()) {
            throw new BusinessRuleException("Ce créneau vient d'être réservé, choisissez-en un autre");
        }
        var appointment = new Appointment(service, slot.startsAt(), slot.endsAt(), request.phone(), genererJeton(), maintenant);
        appointments.saveAndFlush(appointment);
        return AppointmentResponse.of(appointment, maintenant);
    }

    @Override
    @Transactional(readOnly = true)
    public AppointmentResponse get(String token) {
        var appointment = appointments.findByAccessToken(token)
                .orElseThrow(() -> new ResourceNotFoundException("Rendez-vous introuvable"));
        boolean fermee = appointment.getStatus() == AppointmentStatus.BOOKED
                && closures.estFermee(appointment.getServiceType().getBranch().getId(),
                        appointment.getStartsAt().atZone(FUSEAU).toLocalDate());
        return AppointmentResponse.of(appointment, clock.instant(), fermee);
    }

    @Override
    @Transactional
    public AppointmentResponse cancel(String token) {
        var appointment = verrouiller(token);
        Instant maintenant = clock.instant();
        appointment.annuler(maintenant);
        return AppointmentResponse.of(appointment, maintenant);
    }

    @Override
    @Transactional
    public AppointmentResponse checkIn(ComptePersonnel agent, String token) {
        if (agent.role() != Role.AGENT) throw new AccessDeniedException("Pointage réservé à l'agent");
        var appointment = verrouiller(token);
        if (!Objects.equals(appointment.getServiceType().getBranch().getOrganization().getId(), agent.organizationId())) {
            throw new ResourceNotFoundException("Rendez-vous introuvable");
        }
        // Un double clic retrouve le même ticket, y compris après une réponse réseau perdue.
        if (appointment.getStatus() == AppointmentStatus.CHECKED_IN) {
            return AppointmentResponse.of(appointment, clock.instant());
        }
        Instant maintenant = clock.instant();
        appointment.verifierPointage(maintenant);
        closures.verifierJourOuvert(appointment.getServiceType().getBranch().getId(),
                appointment.getStartsAt().atZone(FUSEAU).toLocalDate());
        String telephone = appointment.getCreatedAt().isAfter(PhoneRetentionService.limite(maintenant))
                ? appointment.getPhone() : null;
        var response = ticketService.create(new CreateTicketRequest(appointment.getServiceType().getId(),
                Priority.PRIORITAIRE, telephone));
        var ticket = tickets.findByAccessToken(response.accessToken())
                .orElseThrow(() -> new IllegalStateException("Ticket du rendez-vous introuvable"));
        appointment.pointer(ticket, maintenant);
        journal.enregistrer(agent, ActionType.POINTAGE_RENDEZ_VOUS, "RENDEZ_VOUS", appointment.getId(),
                appointment.getServiceType().getBranch().getId(), "Ticket " + ticket.getId());
        return AppointmentResponse.of(appointment, maintenant);
    }

    @Override
    @Transactional
    public int marquerAbsences() {
        Instant maintenant = clock.instant();
        int absents = 0;
        for (Long id : appointments.findIdsEnRetard(AppointmentStatus.BOOKED, maintenant.minus(Appointment.RETARD_MAXIMUM))) {
            var appointment = appointments.findByIdForUpdate(id).orElse(null);
            if (appointment != null && appointment.marquerAbsent(maintenant)) absents++;
        }
        return absents;
    }

    private Appointment verrouiller(String token) {
        return appointments.findByTokenForUpdate(token)
                .orElseThrow(() -> new ResourceNotFoundException("Rendez-vous introuvable"));
    }

    private void verifierService(ServiceType service) {
        if (!service.isActive() || !service.getBranch().isActive()) {
            throw new BusinessRuleException("Ce service n'est pas disponible");
        }
    }

    private void verifierDate(LocalDate date, Instant maintenant) {
        LocalDate aujourdHui = maintenant.atZone(FUSEAU).toLocalDate();
        if (date.isBefore(aujourdHui) || date.isAfter(aujourdHui.plusDays(joursReservation))) {
            throw new BusinessRuleException("Date hors de la période de réservation");
        }
    }

    private List<AppointmentSlotResponse> horaires(ServiceType service, LocalDate date) {
        var branch = service.getBranch();
        Instant fin = date.atTime(branch.getClosingTime()).atZone(FUSEAU).toInstant();
        List<AppointmentSlotResponse> resultats = new ArrayList<>();
        for (Instant debut = date.atTime(branch.getOpeningTime()).atZone(FUSEAU).toInstant();
             !debut.plus(dureeCreneau).isAfter(fin); debut = debut.plus(dureeCreneau)) {
            resultats.add(new AppointmentSlotResponse(debut, debut.plus(dureeCreneau)));
        }
        return resultats;
    }

    private String genererJeton() {
        byte[] octets = new byte[32];
        RANDOM.nextBytes(octets);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(octets);
    }
}
