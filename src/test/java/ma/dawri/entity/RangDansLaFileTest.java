package ma.dawri.entity;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Vieillissement de la priorité : un point de priorité vaut 20 minutes d'avance.
 * La file est servie par rang croissant.
 */
class RangDansLaFileTest {

    private static final Instant NEUF_HEURES = Instant.parse("2026-11-24T08:00:00Z");

    private static Instant rang(int minutesApres9h, Priority priorite) {
        return Ticket.rangDansLaFile(NEUF_HEURES.plusSeconds(minutesApres9h * 60L), priorite.getPoids());
    }

    @Test
    @DisplayName("Un prioritaire arrivé 10 min après un ticket normal passe devant lui")
    void prioritaireRecentPasseDevant() {
        Instant normal = rang(0, Priority.NORMAL);
        Instant prioritaire = rang(10, Priority.PRIORITAIRE);
        assertThat(prioritaire).isBefore(normal);
    }

    @Test
    @DisplayName("Un ticket normal arrivé 25 min avant un prioritaire reste devant : il n'attend pas indéfiniment")
    void normalAncienResteDevant() {
        Instant normal = rang(0, Priority.NORMAL);
        Instant prioritaire = rang(25, Priority.PRIORITAIRE);
        assertThat(normal).isBefore(prioritaire);
    }

    @Test
    @DisplayName("Une suite de prioritaires ne bloque un ticket normal que pendant 20 minutes au plus")
    void famineBornee() {
        Instant normal = rang(0, Priority.NORMAL);
        // Un prioritaire arrive chaque minute pendant une heure : seuls ceux arrivés dans les 20 premières minutes passent devant
        long devant = 0;
        for (int minute = 1; minute <= 60; minute++) {
            if (rang(minute, Priority.PRIORITAIRE).isBefore(normal)) {
                devant++;
            }
        }
        assertThat(devant).isEqualTo(19);   // minutes 1 à 19 ; à la minute 20, égalité : le plus ancien (le normal) passe
    }

    @Test
    @DisplayName("Entre deux tickets de même priorité, le plus ancien reste devant")
    void memePrioriteOrdreDArrivee() {
        assertThat(rang(3, Priority.NORMAL)).isBefore(rang(7, Priority.NORMAL));
        assertThat(rang(3, Priority.PRIORITAIRE)).isBefore(rang(7, Priority.PRIORITAIRE));
    }
}
