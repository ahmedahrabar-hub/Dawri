const DawriPush = (() => {
  function creer(jeton, bouton, retour) {
    let config;
    let attend = false;
    let etat;

    function afficher(enAttente) {
      attend = enAttente;
      const disponible = attend && !!config;
      bouton.hidden = !disponible || etat === 'push.actif';
      retour.hidden = !disponible || !etat;
      if (!retour.hidden) retour.textContent = Dawri.t(etat);
    }

    if (jeton && window.isSecureContext && 'serviceWorker' in navigator
        && 'PushManager' in window && 'Notification' in window) {
      Dawri.api('/api/push/config').then(c => {
        if (c.enabled && c.publicKey) config = c;
        afficher(attend);
      }).catch(() => { /* Le chargement du ticket reste indépendant. */ });
    }

    bouton.addEventListener('click', async () => {
      if (!attend || !config) return;
      bouton.disabled = true;
      etat = null;
      afficher(attend);
      try {
        const permission = await Notification.requestPermission();
        if (permission !== 'granted') {
          etat = 'push.refuse';
          return;
        }
        await navigator.serviceWorker.register('/sw.js');
        const inscription = await navigator.serviceWorker.ready;
        const valeur = config.publicKey.replace(/-/g, '+').replace(/_/g, '/');
        const applicationServerKey = Uint8Array.from(atob(valeur), c => c.charCodeAt(0));
        const abonnement = await inscription.pushManager.getSubscription()
          || await inscription.pushManager.subscribe({ userVisibleOnly: true, applicationServerKey });
        const { endpoint, keys } = abonnement.toJSON();
        await Dawri.api(`/api/tickets/${encodeURIComponent(jeton)}/push-subscription`, {
          method: 'PUT',
          body: JSON.stringify({ endpoint, p256dh: keys.p256dh, auth: keys.auth, language: Dawri.langue })
        });
        etat = 'push.actif';
      } catch {
        etat = 'push.erreur';
      } finally {
        bouton.disabled = false;
        afficher(attend);
      }
    });

    return { afficher };
  }

  return { creer };
})();
