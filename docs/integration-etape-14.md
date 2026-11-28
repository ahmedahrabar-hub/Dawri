# Points à reprendre pour l'étape 14

- L'affectation est enregistrée dans `Agent.counter`, avec au plus un agent par guichet.
- L'API administrateur est `PUT /api/admin/users/{id}/counter`. Un `counterId` nul retire l'affectation.
- `agent.html` sélectionne encore son guichet manuellement. Relier cette page à l'affectation du compte connecté à l'étape 14.
- Vérifier alors que les actions sur les tickets et guichets correspondent à l'agent connecté, y compris les appels directs à l'API.
- Le journal des tickets et guichets reprend `ComptePersonnel` du contexte de sécurité. Vérifier cette identité avec l'affectation lors de l'intégration.
- Ajouter le point d'accès agent de création d'un ticket de source `GUICHET`.
- Rejouer la suite MySQL et les scénarios k6 avec les comptes du personnel. Les jetons k6 se transmettent via `K6_AGENT_TOKEN` et `K6_RESPONSABLE_TOKEN`.
