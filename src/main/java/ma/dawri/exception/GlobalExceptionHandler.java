package ma.dawri.exception;

import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import ma.dawri.dto.ErrorResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Traduit toutes les exceptions en réponses JSON courtes et homogènes (ErrorResponse).
 * Les services lèvent des exceptions métier ; c'est ici, et seulement ici,
 * qu'on décide du code HTTP correspondant.
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ErrorResponse> conflitDonnees(DataIntegrityViolationException e, HttpServletRequest req) {
        return reponse(HttpStatus.CONFLICT, "Valeur déjà utilisée ou configuration incompatible", req, null);
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ErrorResponse> authentification(AuthenticationException e, HttpServletRequest req) {
        String message = e.getMessage();
        if (e instanceof LockedException) {
            return reponse(HttpStatus.LOCKED, message, req, null);
        }
        if (!(e instanceof BadCredentialsException)) {
            message = "Connexion du personnel requise";
        }
        return reponse(HttpStatus.UNAUTHORIZED, message, req, null);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ErrorResponse> accesRefuse(AccessDeniedException e, HttpServletRequest req) {
        return reponse(HttpStatus.FORBIDDEN, "Accès refusé", req, null);
    }

    /** 404 : ticket, guichet ou service inexistant, file vide. */
    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ErrorResponse> introuvable(ResourceNotFoundException e, HttpServletRequest req) {
        return reponse(HttpStatus.NOT_FOUND, e.getMessage(), req, null);
    }

    /** 409 : règle métier ou transition de la machine à états refusée. */
    @ExceptionHandler(BusinessRuleException.class)
    public ResponseEntity<ErrorResponse> regleMetier(BusinessRuleException e, HttpServletRequest req) {
        return reponse(HttpStatus.CONFLICT, e.getMessage(), req, null);
    }

    @ExceptionHandler(BranchClosedException.class)
    public ResponseEntity<ErrorResponse> agenceFermee(BranchClosedException e, HttpServletRequest req) {
        return reponse(HttpStatus.CONFLICT, e.getMessage(), req, null, "BRANCH_CLOSED");
    }

    /** 400 : un champ ne respecte pas les annotations @NotNull, @Pattern... (@Valid). */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> validation(MethodArgumentNotValidException e, HttpServletRequest req) {
        Map<String, String> champs = new LinkedHashMap<>();
        e.getBindingResult().getFieldErrors()
                .forEach(err -> champs.putIfAbsent(err.getField(), err.getDefaultMessage()));
        return reponse(HttpStatus.BAD_REQUEST, "Données invalides", req, champs);
    }

    /** 400 : JSON mal formé ou valeur inconnue (ex. "priority": "URGENT"). */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> jsonIllisible(HttpMessageNotReadableException e, HttpServletRequest req) {
        return reponse(HttpStatus.BAD_REQUEST, "Corps de requête illisible ou valeur inconnue", req, null);
    }

    /** 400 : paramètre d'URL du mauvais type (ex. /api/counters/abc/call-next). */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErrorResponse> mauvaisType(MethodArgumentTypeMismatchException e, HttpServletRequest req) {
        return reponse(HttpStatus.BAD_REQUEST,
                "Paramètre « " + e.getName() + " » invalide : " + e.getValue(), req, null);
    }

    /** 404 : URL qui ne correspond à aucun endpoint. */
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ErrorResponse> urlInconnue(NoResourceFoundException e, HttpServletRequest req) {
        return reponse(HttpStatus.NOT_FOUND, "Adresse inconnue", req, null);
    }

    /** 500 : erreur imprévue. Détail dans les logs du serveur, jamais dans la réponse. */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> imprevue(Exception e, HttpServletRequest req) {
        log.error("Erreur imprévue sur {} {}", req.getMethod(), req.getRequestURI(), e);
        return reponse(HttpStatus.INTERNAL_SERVER_ERROR, "Erreur interne du serveur", req, null);
    }

    private ResponseEntity<ErrorResponse> reponse(HttpStatus statut, String message,
                                                  HttpServletRequest req, Map<String, String> champs) {
        return reponse(statut, message, req, champs, null);
    }

    private ResponseEntity<ErrorResponse> reponse(HttpStatus statut, String message,
                                                  HttpServletRequest req, Map<String, String> champs, String code) {
        ErrorResponse corps = new ErrorResponse(Instant.now(), statut.value(),
                statut.getReasonPhrase(), message, req.getRequestURI(), champs, code);
        return ResponseEntity.status(statut).body(corps);
    }
}
