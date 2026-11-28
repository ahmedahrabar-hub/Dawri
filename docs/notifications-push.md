# Notifications Web Push

Dans PowerShell, à la racine du dépôt, arrêtez Dawri avec `Ctrl+C` s’il tourne déjà. Pour un premier essai, générez une paire VAPID avec Node.js, puis lancez Dawri dans le même terminal.

```powershell
$dawriVapid = node .\scripts\generer-vapid.cjs | ConvertFrom-Json
$env:DAWRI_VAPID_PUBLIC_KEY = $dawriVapid.publicKey
$env:DAWRI_VAPID_PRIVATE_KEY = $dawriVapid.privateKey
Remove-Variable dawriVapid
$env:DAWRI_VAPID_SUBJECT = 'mailto:' + (Read-Host 'Adresse e-mail de contact Dawri')
.\start-dawri.ps1
```

Les redémarrages doivent réutiliser la même paire. Conservez les valeurs dans la configuration de déploiement. Avec les deux clés vides, les notifications sont désactivées. Une configuration VAPID partielle empêche le démarrage. Le serveur doit joindre les services Web Push en HTTPS. Pour l’essai local, utilisez Chrome ou Edge sur `127.0.0.1`. Sur un autre appareil, ouvrez le site en HTTPS.

1. Vérifiez que [la configuration publique](http://127.0.0.1:8081/api/push/config) affiche `enabled: true`.
2. Ouvrez [l’accueil citoyen](http://127.0.0.1:8081/index.html), prenez un ticket et cliquez sur **Activer les notifications**. Acceptez la demande du navigateur.
3. Si trois personnes ou moins sont devant le ticket, l’envoi est programmé à l’activation. Pour tester le seuil, prenez un ticket derrière quatre autres du même service. Activez les notifications, puis faites appeler ou annuler un des tickets précédents.
4. Passez sur un autre onglet. Attendez la notification, puis cliquez dessus pour retrouver le ticket.

Chaque navigateur reçoit une notification par ticket. Le serveur conserve les envois à reprendre en base et réessaie les échecs temporaires tant que le ticket est en attente. Un abonnement signalé expiré par son fournisseur est désactivé. Le statut `SENT` indique que le fournisseur a accepté le message.
