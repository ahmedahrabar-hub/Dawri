package ma.dawri.service;

import jakarta.validation.Validator;
import ma.dawri.dto.ChangePasswordRequest;
import ma.dawri.dto.ComptePersonnel;
import ma.dawri.dto.CreateUserRequest;
import ma.dawri.dto.LoginRequest;
import ma.dawri.entity.Administrateur;
import ma.dawri.entity.ActionType;
import ma.dawri.entity.Agent;
import ma.dawri.entity.Organization;
import ma.dawri.entity.Responsable;
import ma.dawri.entity.Role;
import ma.dawri.entity.User;
import ma.dawri.exception.BusinessRuleException;
import ma.dawri.exception.ResourceNotFoundException;
import ma.dawri.repository.OrganizationRepository;
import ma.dawri.repository.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@Service
public class UserService {

    private static final int MAX_OCTETS_BCRYPT = 72;
    private static final String IDENTIFIANTS_INVALIDES = "Adresse e-mail ou mot de passe incorrect";
    private static final String COMPTE_BLOQUE = "Compte temporairement bloqué. Réessayez plus tard";

    private final UserRepository userRepository;
    private final OrganizationRepository organizationRepository;
    private final PasswordEncoder passwordEncoder;
    private final Validator validator;
    private final Clock clock;
    private final ActionLogService journal;
    private final String hashSansCompte;

    public UserService(UserRepository userRepository, OrganizationRepository organizationRepository,
                       PasswordEncoder passwordEncoder, Validator validator, Clock clock, ActionLogService journal) {
        this.userRepository = userRepository;
        this.organizationRepository = organizationRepository;
        this.passwordEncoder = passwordEncoder;
        this.validator = validator;
        this.clock = clock;
        this.journal = journal;
        this.hashSansCompte = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    /** Un échec de connexion doit être conservé même quand la réponse est une erreur. */
    @Transactional(noRollbackFor = {BadCredentialsException.class, LockedException.class})
    public Session connecter(LoginRequest request) {
        User user = userRepository.findByEmailForUpdate(normaliser(request.email())).orElse(null);
        if (user == null || !user.isActive()) {
            correspond(request.password(), hashSansCompte);
            if (user != null) journal.enregistrer(ComptePersonnel.of(user), ActionType.ECHEC_CONNEXION, "COMPTE", user.getId(), null, null);
            throw new BadCredentialsException(IDENTIFIANTS_INVALIDES);
        }

        Instant maintenant = clock.instant();
        if (user.estBloque(maintenant)) {
            journal.enregistrer(ComptePersonnel.of(user), ActionType.ECHEC_CONNEXION, "COMPTE", user.getId(), null, null);
        }
        verifierBlocage(user, maintenant);
        if (!correspond(request.password(), user.getPasswordHash())) {
            journal.enregistrer(ComptePersonnel.of(user), ActionType.ECHEC_CONNEXION, "COMPTE", user.getId(), null, null);
            user.enregistrerEchec(maintenant);
            verifierBlocage(user, maintenant);
            throw new BadCredentialsException(IDENTIFIANTS_INVALIDES);
        }

        user.debloquer();
        journal.enregistrer(ComptePersonnel.of(user), ActionType.CONNEXION, "COMPTE", user.getId(), null, null);
        return new Session(ComptePersonnel.of(user), user.getVersionJeton());
    }

    @Transactional(readOnly = true)
    public Optional<ComptePersonnel> verifierJeton(Long id, int versionJeton) {
        Instant maintenant = clock.instant();
        return userRepository.findById(id)
                .filter(user -> user.isActive() && !user.estBloque(maintenant) && user.getVersionJeton() == versionJeton)
                .map(ComptePersonnel::of);
    }

    @Transactional
    public ComptePersonnel inscrire(ComptePersonnel administrateur, CreateUserRequest request) {
        Long organizationId = organisationAdministrateur(administrateur);
        ComptePersonnel compte = creer(request, organizationRepository.getReferenceById(organizationId));
        journal.enregistrer(administrateur, ActionType.CREATION, "COMPTE", compte.id(), null, null);
        return compte;
    }

    @Transactional
    public void debloquer(ComptePersonnel administrateur, Long userId) {
        Long organizationId = organisationAdministrateur(administrateur);
        User user = userRepository.findByIdAndOrganizationId(userId, organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Compte introuvable"));
        user.debloquer();
        journal.enregistrer(administrateur, ActionType.DEBLOCAGE, "COMPTE", userId, null, null);
    }

    @Transactional
    public void changerMotDePasse(Long userId, ChangePasswordRequest request) {
        User user = userRepository.findByIdForUpdate(userId)
                .filter(User::isActive)
                .orElseThrow(() -> new BadCredentialsException(IDENTIFIANTS_INVALIDES));
        verifierBlocage(user, clock.instant());
        if (!correspond(request.currentPassword(), user.getPasswordHash())) {
            throw new BadCredentialsException("Mot de passe actuel incorrect");
        }
        user.changerMotDePasse(hacher(request.newPassword()));
        journal.enregistrer(ComptePersonnel.of(user), ActionType.CHANGEMENT_MOT_DE_PASSE, "COMPTE", userId, null, null);
    }

    /** Le premier compte est fourni à l'installation, avant toute connexion du personnel. */
    @Transactional
    public void initialiserAdministrateur(String email, String password, Long organizationId) {
        if (userRepository.count() != 0) {
            return;
        }
        // Les démarrages simultanés se synchronisent sur la même organisation.
        Organization premiere = organizationRepository.findFirstByOrderByIdAsc()
                .orElseThrow(() -> new IllegalStateException("Aucune organisation pour le premier administrateur"));
        if (userRepository.count() != 0) {
            return;
        }
        if (organizationId == null && organizationRepository.count() != 1) {
            throw new IllegalStateException("Précisez DAWRI_ADMIN_ORGANIZATION_ID pour le premier administrateur");
        }
        Organization organization = organizationId == null ? premiere : organizationRepository.findById(organizationId)
                .orElseThrow(() -> new IllegalStateException("Organisation du premier administrateur introuvable"));
        CreateUserRequest request = new CreateUserRequest(email, password, Role.ADMINISTRATEUR);
        if (!validator.validate(request).isEmpty()) {
            throw new IllegalStateException("Adresse e-mail ou mot de passe du premier administrateur invalide");
        }
        creer(request, organization);
    }

    /** Récupération locale explicite, accessible uniquement à l'opérateur du serveur. */
    @Transactional
    public void reinitialiserAdministrateur(String email, String password) {
        User user = userRepository.findByEmailForUpdate(normaliser(email))
                .filter(compte -> compte.getRole() == Role.ADMINISTRATEUR && compte.isActive())
                .orElseThrow(() -> new IllegalStateException("Administrateur actif introuvable"));
        user.changerMotDePasse(hacher(password));
    }

    private ComptePersonnel creer(CreateUserRequest request, Organization organization) {
        String email = normaliser(request.email());
        if (userRepository.existsByEmail(email)) {
            throw new BusinessRuleException("Cette adresse e-mail est déjà utilisée");
        }
        String hash = hacher(request.password());
        User user = switch (request.role()) {
            case AGENT -> new Agent(email, hash, organization);
            case RESPONSABLE -> new Responsable(email, hash, organization);
            case ADMINISTRATEUR -> new Administrateur(email, hash, organization);
        };
        if (Boolean.FALSE.equals(request.active())) user.modifierCompte(email, false);
        try {
            return ComptePersonnel.of(userRepository.saveAndFlush(user));
        } catch (DataIntegrityViolationException e) {
            throw new BusinessRuleException("Cette adresse e-mail est déjà utilisée");
        }
    }

    private Long organisationAdministrateur(ComptePersonnel compte) {
        if (compte.role() != Role.ADMINISTRATEUR) {
            throw new AccessDeniedException("Accès réservé à l'administrateur");
        }
        return compte.organizationId();
    }

    private void verifierBlocage(User user, Instant maintenant) {
        if (user.estBloque(maintenant)) {
            throw new LockedException(COMPTE_BLOQUE);
        }
    }

    private String hacher(String password) {
        if (password.isBlank() || password.codePointCount(0, password.length()) < 8) {
            throw new BusinessRuleException("Le mot de passe doit contenir au moins 8 caractères");
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_OCTETS_BCRYPT) {
            throw new BusinessRuleException("Le mot de passe dépasse 72 octets");
        }
        return passwordEncoder.encode(password);
    }

    private boolean correspond(String password, String hash) {
        return password.getBytes(StandardCharsets.UTF_8).length <= MAX_OCTETS_BCRYPT
                && passwordEncoder.matches(password, hash);
    }

    private String normaliser(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }

    public record Session(ComptePersonnel compte, int versionJeton) {
    }
}
