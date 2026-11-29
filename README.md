# Dawri · دوري

**Gestion des files d'attente en temps réel pour les administrations marocaines.**

Le citoyen prend son ticket sur son téléphone, suit sa position et son attente en direct, et il est prévenu quand son tour arrive. L'agent appelle le suivant en un clic, et l'écran de la salle annonce l'appel.

![Accueil du citoyen](docs/captures/accueil.png)

> Projet de groupe, 2e année du cycle d'ingénieur, ENSAM Casablanca, 2026-2027
> Ahmed Mounir Ahrabar (file d'attente, temps réel, interfaces) · Adnan Faiz (sécurité, administration, rendez-vous)

---

## Fonctionnalités

**Citoyen** (sans compte)
- Prendre un ticket en ligne, ou sur place en scannant le QR code signé de l'agence.
- Suivre sa position et son attente estimée, mises à jour en direct.
- Être prévenu à l'appel : la page passe en bleu, le téléphone vibre.
- Annuler son ticket.
- Utiliser l'interface en **français ou en arabe** (de droite à gauche).

**Agent de guichet**
- Ouvrir, mettre en pause ou fermer son guichet.
- Appeler le suivant, marquer servi ou absent, rappeler, transférer vers un autre service.
- Voir la file de ses services en direct.

**Écran de la salle**
- Le dernier appel en grand, les appels précédents à côté.
- Un carillon et une annonce vocale.

**Automatique**
- Un ticket appelé sans réponse depuis 5 minutes passe « absent ».
- Les tickets restants expirent à la clôture de la journée.

| Le moment de l'appel | La page du ticket en arabe |
|---|---|
| ![Ticket appelé](docs/captures/ticket-appele.png) | <img src="docs/captures/ticket-arabe.png" width="260" alt="Ticket en arabe"> |

![L'agent appelle, l'écran de la salle affiche](docs/captures/agent-et-ecran.png)

---

## Les points techniques

| Problème | Solution |
|---|---|
| Deux agents cliquent en même temps sur « Appeler le suivant » | `SELECT … FOR UPDATE SKIP LOCKED` : le second agent saute le ticket verrouillé et prend le suivant, **sans doublon et sans attente** |
| Deux citoyens prennent un ticket à la même milliseconde | Verrou pessimiste sur la ligne du service avant la numérotation (A001, A002…) |
| Les prioritaires ne doivent pas bloquer les autres indéfiniment | Chaque point de priorité vaut **20 minutes d'avance** : `queue_rank = arrivée − 20 min × priorité`, calculé une fois et indexé |
| Un ticket ne doit jamais faire de transition interdite | Machine à états dans l'entité `Ticket` (`call`, `serve`, `markNoShow`, `recall`…), refus en HTTP 409 |
| Les écrans ne doivent afficher que des faits | Diffusion WebSocket STOMP **après le commit** (`@TransactionalEventListener(AFTER_COMMIT)`) |
| Une attente estimée réaliste | `(devant ÷ guichets ouverts) × moyenne + moyenne ÷ 2`, avec une moyenne qui apprend (moyenne mobile exponentielle, α = 0,2, valeurs aberrantes ignorées) |
| Un faux QR code « sur place » | Signature HMAC-SHA256 de l'agence, vérifiée en temps constant |
| Une personne qui réserve plusieurs places | Au plus 2 tickets actifs par numéro de téléphone |

## Tests et résultats

- **35 tests automatiques** (JUnit), exécutés sur une vraie base MySQL.
- **Preuve de concurrence** : 50 agents × 200 tickets × 10 répétitions, soit **2 000 appels concurrents, 0 doublon, 0 oubli**.
- **Test de charge k6** (`k6/load-test.js`) : 404 tickets créés, appelés et servis par 20 agents, 100 % des vérifications réussies.
  - Appeler le suivant : p95 **41 ms**.
  - Prendre un ticket : p95 **166 ms**.

![Test de concurrence](docs/captures/test-concurrence.png)

---

## Stack

Java 21 · Spring Boot 4.1 (Spring Data JPA, Hibernate 7, WebSocket STOMP, Validation) · MySQL 8.4 (InnoDB, READ COMMITTED) · HTML / CSS / JavaScript · JUnit 5 · k6

Architecture en couches : `controller` → `service` (+ `impl`) → `repository` → `entity`, plus `dto`, `mapper`, `exception`, `event`, `scheduler`, `security` et `config`.

## Lancer le projet

**Prérequis** : JDK 21, et MySQL 8 démarré sur `localhost:3306` (WAMP convient).

```bash
# 1. Mot de passe MySQL de l'utilisateur root (il n'est pas dans le code)
#    PowerShell :  $env:DB_PASSWORD = "votre_mot_de_passe"
#    Bash       :  export DB_PASSWORD=votre_mot_de_passe

# 2. Lancer l'application : la base « dawri » et des données de démonstration sont créées automatiquement
./mvnw spring-boot:run
```

Ensuite, ouvre ces pages :

| Page | Adresse |
|---|---|
| Citoyen | http://localhost:8080/ |
| Agent | http://localhost:8080/agent.html |
| Écran de la salle | http://localhost:8080/display.html |
| Affiche QR code | http://localhost:8080/qr.html |

**Données de démonstration** : l'agence « Annexe Maârif » (Préfecture de Casablanca), avec deux services, Carte nationale (A) et Passeport (B), et trois guichets.

**Démo conseillée** : ouvre l'accueil, l'espace agent et l'écran de la salle côte à côte. Prends un ticket, ouvre le guichet 1, puis clique sur « Appeler le suivant ».

**Lancer les tests** : créer une base vide `dawri_test`, puis lancer `./mvnw test`.

**Variable facultative** : `DAWRI_QR_SECRET`, la clé de signature des QR codes. Une clé de développement est utilisée si elle est absente : à changer en production.

## État du projet

Les étapes 1 à 13 sont terminées : file d'attente, temps réel, estimation, interfaces, tâches automatiques, sécurité de la file et test de charge.

Reste l'**étape 14** : l'intégration avec la partie d'Adnan (authentification JWT et rôles, administration, rendez-vous, notifications push). En attendant, `DevSecurityConfig` autorise toutes les requêtes : **ne pas déployer en l'état**.
