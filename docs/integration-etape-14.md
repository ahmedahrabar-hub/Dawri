# Points à reprendre pour l'étape 14

- L'affectation est enregistrée dans `Agent.counter`, avec au plus un agent par guichet.
- L'API administrateur est `PUT /api/admin/users/{id}/counter`. Un `counterId` nul retire l'affectation.
- `agent.html` sélectionne encore son guichet manuellement. Relier cette page à l'affectation du compte connecté à l'étape 14.
- Vérifier alors que les actions sur les tickets et guichets correspondent à l'agent connecté, y compris les appels directs à l'API.
- Le journal des tickets et guichets reprend `ComptePersonnel` du contexte de sécurité. Vérifier cette identité avec l'affectation lors de l'intégration.
- Ajouter le point d'accès agent de création d'un ticket de source `GUICHET`.
- Rejouer la suite MySQL et les scénarios k6 avec les comptes du personnel. Les jetons k6 se transmettent via `K6_AGENT_TOKEN` et `K6_RESPONSABLE_TOKEN`.

## Rendez-vous

- Les fermetures et jours fériés de l'étape D doivent être vérifiés dans la réservation de rendez-vous et la création de tickets.
- La purge efface `Appointment.phone` et `Ticket.phone` après 30 jours à partir de la collecte. Le téléphone copié lors d’un pointage conserve la date de collecte du rendez-vous.
- Le pointage utilise `TicketService.create` avec la priorité `PRIORITAIRE` et conserve ses règles de téléphone et d'horaires. La source reste celle de cette méthode. Le point d'accès de source `GUICHET` appartient à l'étape 14.

## Statistiques

- Les indicateurs individuels comptent les actions `TICKET` du journal pour l’agent et l’agence enregistrés. Vérifier ces deux valeurs après avoir relié le guichet au compte connecté.
- Les anciennes actions sans `ComptePersonnel` (par exemple les absences automatiques) ne sont attribuées à aucun agent. La durée d’attente historique utilise le dernier appel conservé par le ticket.
