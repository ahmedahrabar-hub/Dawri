# Intégration de l’étape 14

- L'affectation est enregistrée dans `Agent.counter`, avec au plus un agent par guichet.
- L'API administrateur est `PUT /api/admin/users/{id}/counter`. Un `counterId` nul retire l'affectation.
- `agent.html` charge le poste du compte connecté via `GET /api/agent/counter`. Les actions HTTP et la file détaillée en WebSocket suivent l’affectation enregistrée.
- `POST /api/agent/tickets` crée un ticket de source `GUICHET` pour un service du guichet ouvert. La réponse fournit le numéro à remettre au citoyen.
- Le passage servi enregistre `Ticket.servedBy`. Les actions et la création au guichet sont attribuées à l’agent connecté dans le journal.

## Rendez-vous

- Les fermetures et jours fériés s’appliquent à la réservation et à la création de tickets, y compris au guichet.
- La purge efface `Appointment.phone` et `Ticket.phone` après 30 jours à partir de la collecte. Le téléphone copié lors d’un pointage conserve la date de collecte du rendez-vous.
- Le pointage est limité à l’agence du guichet affecté. Il utilise `TicketService.create` avec la priorité `PRIORITAIRE` et conserve les règles de téléphone, d’horaires et de source de cette méthode.

## Statistiques

- Les indicateurs individuels comptent les actions `TICKET` du journal pour l’agent et l’agence enregistrés.
- Les anciennes actions sans `ComptePersonnel` (par exemple les absences automatiques) ne sont attribuées à aucun agent. La durée d’attente historique utilise le dernier appel conservé par le ticket.

## Vérification locale

- Assignez un agent à un guichet depuis l’administration. Connectez-vous ensuite avec cet agent et vérifiez que l’agence, le guichet et les services affichés correspondent à l’affectation.
- Ouvrez le guichet, créez un ticket, puis appelez-le et marquez-le servi. Vérifiez les actions dans le journal et la prestation associée à l’agent dans les statistiques.
- Pour la suite Java sur MySQL, lancez `\.mvnw.cmd test` depuis la racine avec `DB_PASSWORD` défini. Le profil de test utilise la base dédiée `dawri_test`.

## Charge k6 sur la base dédiée

Arrêtez l’instance précédente avant de lancer le profil `charge`. Ce profil recrée la base `dawri_charge` au démarrage.

```powershell
$env:SPRING_PROFILES_ACTIVE = 'charge'
.\start-dawri.ps1
```

Après le démarrage, ouvrez un deuxième PowerShell dans le dépôt. Le script utilise le compte administrateur de la base de charge pour préparer 20 agents affectés et un responsable.

```powershell
.\k6\preparer-charge.ps1
k6 run k6/load-test.js
```

Le script définit `K6_AGENT_TOKENS` et `K6_RESPONSABLE_TOKEN` dans le terminal où vous lancez k6.
