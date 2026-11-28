package ma.dawri.service;

import lombok.RequiredArgsConstructor;
import ma.dawri.repository.AppointmentRepository;
import ma.dawri.repository.TicketRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

@Service
@RequiredArgsConstructor
public class PhoneRetentionService {
    private static final Duration DUREE_CONSERVATION = Duration.ofDays(30);

    private final AppointmentRepository rendezVous;
    private final TicketRepository tickets;
    private final Clock clock;

    public static Instant limite(Instant maintenant) {
        return maintenant.minus(DUREE_CONSERVATION);
    }

    @Transactional
    public int purger() {
        Instant limite = limite(clock.instant());
        // Le pointage verrouille le rendez-vous avant de créer son ticket.
        int purges = rendezVous.purgerTelephones(limite);
        return purges + tickets.purgerTelephones(limite);
    }
}
