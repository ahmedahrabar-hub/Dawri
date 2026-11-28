package ma.dawri.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import ma.dawri.exception.BusinessRuleException;
import ma.dawri.exception.InvalidTicketTransitionException;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Arrays;

/**
 * Ticket d'un citoyen dans la file d'attente d'un service.
 * Les règles de transition entre états (machine à états) sont dans cette classe.
 */
@Entity
@Table(name = "ticket",
        uniqueConstraints = @UniqueConstraint(
                columnNames = {"service_type_id", "ticket_date", "number"}),
        indexes = @Index(name = "idx_ticket_rang",
                columnList = "service_type_id, status, queue_rank"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Ticket {

    private static final ZoneId FUSEAU = ZoneId.of("Africa/Casablanca");

    /**
     * Vieillissement de la priorité : chaque point de priorité vaut 20 minutes d'avance.
     * Un prioritaire passe devant un ticket normal arrivé moins de 20 minutes avant lui,
     * mais un ticket normal qui attend depuis plus de 20 minutes de plus finit par passer :
     * personne n'attend indéfiniment derrière une suite de prioritaires.
     */
    public static final Duration AVANCE_PAR_POINT = Duration.ofMinutes(20);

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 10)
    private String number;

    @Column(nullable = false)
    private LocalDate ticketDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private TicketStatus status = TicketStatus.WAITING;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private Priority priority;

    @Column(nullable = false)
    private int priorityWeight;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private TicketSource source;

    /** Après la création, seule la purge modifie cette colonne. */
    @Column(length = 20, updatable = false)
    private String phone;

    @Column(nullable = false, unique = true, length = 64)
    private String accessToken;

    @Column(nullable = false)
    private Instant createdAt;

    /**
     * Rang dans la file : l'heure d'arrivée avancée de 20 minutes par point de priorité.
     * La file est servie par rang croissant (le plus petit d'abord).
     * Nullable en base uniquement pour les tickets créés avant cette colonne (rattrapés au démarrage).
     */
    @Column(name = "queue_rank")
    private Instant queueRank;

    private Instant calledAt;

    private Instant servedAt;

    private Integer estimatedWaitSeconds;

    private Integer rating;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "service_type_id", nullable = false)
    private ServiceType serviceType;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "counter_id")
    private Counter counter;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "served_by_agent_id")
    private Agent servedBy;

    public Ticket(String number, ServiceType serviceType, Priority priority,
                  TicketSource source, String phone, String accessToken) {
        this.number = number;
        this.serviceType = serviceType;
        this.priority = priority;
        this.priorityWeight = priority.getPoids();
        this.source = source;
        this.phone = phone;
        this.accessToken = accessToken;
    }

    /** Appelé automatiquement par Hibernate juste avant l'insertion en base. */
    @PrePersist
    void avantInsertion() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
        ticketDate = LocalDate.ofInstant(createdAt, FUSEAU);
        queueRank = rangDansLaFile(createdAt, priorityWeight);
    }

    /**
     * Le score de vieillissement « poids + minutes d'attente ÷ 20 » donne le même ordre à tout instant
     * que ce rang : la différence de score entre deux tickets ne dépend pas de l'heure actuelle.
     * On peut donc calculer le rang une seule fois, à la création, et l'indexer.
     */
    public static Instant rangDansLaFile(Instant arrivee, int poidsPriorite) {
        return arrivee.minus(AVANCE_PAR_POINT.multipliedBy(poidsPriorite));
    }

    // ---------------- Machine à états ----------------

    /** WAITING → CALLED : un guichet appelle ce ticket. */
    public void call(Counter counter) {
        verifierStatut("appeler", TicketStatus.WAITING);
        this.counter = counter;
        this.calledAt = Instant.now();
        this.status = TicketStatus.CALLED;
    }

    /** CALLED → SERVED : le passage au guichet est terminé. */
    public void serve() {
        serve(null);
    }

    public void serve(Agent agent) {
        verifierStatut("servir", TicketStatus.CALLED);
        this.servedAt = Instant.now();
        this.servedBy = agent;
        this.status = TicketStatus.SERVED;
    }

    /** CALLED → NO_SHOW : le citoyen ne s'est pas présenté. */
    public void markNoShow() {
        verifierStatut("marquer absent", TicketStatus.CALLED);
        this.status = TicketStatus.NO_SHOW;
    }

    /** CALLED → CALLED : nouvel appel ; le délai d'absence repart de zéro. */
    public void recall() {
        verifierStatut("rappeler", TicketStatus.CALLED);
        this.calledAt = Instant.now();
    }

    /**
     * CALLED ou WAITING → WAITING dans un autre service.
     * Le ticket garde son heure de création : le citoyen ne perd pas sa place.
     */
    public void transferTo(ServiceType nouveauService) {
        verifierStatut("transférer", TicketStatus.WAITING, TicketStatus.CALLED);
        this.serviceType = nouveauService;
        this.counter = null;
        this.calledAt = null;
        this.status = TicketStatus.WAITING;
    }

    /** WAITING → CANCELLED : le citoyen annule son ticket. */
    public void cancel() {
        verifierStatut("annuler", TicketStatus.WAITING);
        this.status = TicketStatus.CANCELLED;
    }

    /** WAITING → EXPIRED : ticket non appelé à la clôture de la journée. */
    public void expire() {
        verifierStatut("expirer", TicketStatus.WAITING);
        this.status = TicketStatus.EXPIRED;
    }

    /** Le citoyen note le service reçu, de 1 à 5, une seule fois. */
    public void noter(int note) {
        verifierStatut("noter", TicketStatus.SERVED);
        if (note < 1 || note > 5) {
            throw new BusinessRuleException("La note doit être comprise entre 1 et 5");
        }
        if (rating != null) {
            throw new BusinessRuleException("Ce ticket a déjà été noté");
        }
        this.rating = note;
    }

    /** Durée du passage au guichet, en secondes (null si non servi). */
    public Long dureeServiceSecondes() {
        if (calledAt == null || servedAt == null) {
            return null;
        }
        return servedAt.getEpochSecond() - calledAt.getEpochSecond();
    }

    public void setEstimatedWaitSeconds(Integer estimatedWaitSeconds) {
        this.estimatedWaitSeconds = estimatedWaitSeconds;
    }

    /** Vérifie que le statut actuel fait partie des statuts autorisés pour l'action. */
    private void verifierStatut(String action, TicketStatus... autorises) {
        if (!Arrays.asList(autorises).contains(status)) {
            throw new InvalidTicketTransitionException(action, number, status);
        }
    }
}
