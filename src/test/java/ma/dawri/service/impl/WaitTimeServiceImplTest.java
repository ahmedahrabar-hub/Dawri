package ma.dawri.service.impl;

import ma.dawri.dto.WaitEstimate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Test unitaire de la formule d'attente : pas de Spring, pas de base de données,
 * seulement des calculs. S'exécute en quelques millisecondes.
 *
 * attente = (personnes devant ÷ guichets ouverts) × durée moyenne + durée moyenne ÷ 2
 */
class WaitTimeServiceImplTest {

    @Test
    @DisplayName("Exemple de la fiche : 8 devant, 2 guichets, 4 min → 18 min")
    void exempleDeLaFiche() {
        WaitEstimate e = WaitTimeServiceImpl.calculer(8, 2, 240);
        assertThat(e.seconds()).isEqualTo(18 * 60);
        assertThat(e.label()).isEqualTo("environ 15 à 20 min");
    }

    @Test
    @DisplayName("Premier de la file : seulement la moitié d'un passage (la personne au guichet)")
    void premierDeLaFile() {
        WaitEstimate e = WaitTimeServiceImpl.calculer(0, 1, 300);
        assertThat(e.seconds()).isEqualTo(150);
        assertThat(e.label()).isEqualTo("moins de 5 min");
    }

    @Test
    @DisplayName("Ouvrir un 2ᵉ guichet divise par deux l'attente due aux personnes devant")
    void deuxiemeGuichet() {
        int unGuichet = WaitTimeServiceImpl.calculer(10, 1, 300).seconds();    // 10 × 300 + 150 = 3150
        int deuxGuichets = WaitTimeServiceImpl.calculer(10, 2, 300).seconds(); //  5 × 300 + 150 = 1650
        assertThat(unGuichet).isEqualTo(3150);
        assertThat(deuxGuichets).isEqualTo(1650);
    }

    @Test
    @DisplayName("Aucun guichet ouvert : pas de chiffre inventé, « Service momentanément fermé »")
    void aucunGuichetOuvert() {
        WaitEstimate e = WaitTimeServiceImpl.calculer(3, 0, 300);
        assertThat(e.seconds()).isNull();
        assertThat(e.label()).isEqualTo("Service momentanément fermé");
    }

    @Test
    @DisplayName("Fourchettes de 5 minutes")
    void fourchettes() {
        assertThat(WaitTimeServiceImpl.libelle(4 * 60 + 59)).isEqualTo("moins de 5 min");
        assertThat(WaitTimeServiceImpl.libelle(5 * 60)).isEqualTo("environ 5 à 10 min");
        assertThat(WaitTimeServiceImpl.libelle(42 * 60)).isEqualTo("environ 40 à 45 min");
    }
}
