(() => {
  const $ = id => document.getElementById(id);
  const nombre = new Intl.NumberFormat('fr-MA', { maximumFractionDigits: 1 });
  const compteurs = ['waiting', 'called', 'servedToday', 'noShowToday', 'cancelledToday', 'openCounters'];
  const durees = ['avgWaitSeconds', 'avgServiceSeconds'];
  let agence;
  let client;
  let abonnement;
  let versionLive = 0;
  let versionHistorique = 0;

  function afficherDuree(secondes) {
    if (secondes == null) return '—';
    const arrondi = Math.round(Math.abs(secondes));
    const signe = secondes < 0 && arrondi > 0 ? '−' : '';
    return arrondi < 60 ? `${signe}${arrondi} s` : `${signe}${Math.floor(arrondi / 60)} min ${arrondi % 60} s`;
  }

  function ligne(valeurs) {
    const tr = document.createElement('tr');
    for (const valeur of valeurs) {
      const td = document.createElement('td');
      td.textContent = valeur;
      tr.append(td);
    }
    return tr;
  }

  function direct(stats) {
    for (const id of compteurs) $(id).textContent = stats ? nombre.format(stats[id]) : '—';
    for (const id of durees) $(id).textContent = afficherDuree(stats?.[id]);
    const services = stats?.services || [];
    $('services-direct').replaceChildren(...services.map(s => ligne([s.name, s.waiting, s.servedToday])));
    const filtre = $('service-stats');
    const precedent = filtre.value;
    filtre.replaceChildren(new Option(Dawri.t('stats.tous-services', {}, 'fr'), ''),
      ...services.map(s => new Option(s.name, s.serviceTypeId)));
    filtre.disabled = services.length === 0;
    if (services.some(s => String(s.serviceTypeId) === precedent)) filtre.value = precedent;
    else if (stats && precedent) chargerHistorique();
  }

  function afficherHistorique(stats) {
    const t = stats.traffic;
    $('affluence-total').textContent = `${nombre.format(t.ticketsToday)} ticket(s) depuis minuit`;
    $('affluence-periode').textContent = t.completedHours === 0 ? 'Comparaison disponible après la première heure.'
      : `Jusqu’à ${String(t.completedHours).padStart(2, '0')} h au Maroc · ${t.observedDays} jour(s) comparable(s)`;
    const comparable = t.completedHours > 0;
    const maximum = Math.max(1, t.todayAtCutoff, t.usualAtCutoff ?? 0);
    $('affluence-actuelle').textContent = comparable ? nombre.format(t.todayAtCutoff) : '—';
    $('affluence-habituelle').textContent = comparable && t.usualAtCutoff != null ? nombre.format(t.usualAtCutoff) : '—';
    $('barre-actuelle').style.width = `${comparable ? t.todayAtCutoff / maximum * 100 : 0}%`;
    $('barre-habituelle').style.width = `${comparable ? (t.usualAtCutoff ?? 0) / maximum * 100 : 0}%`;

    const a = stats.waitComparison;
    $('attente-echantillon').textContent = a.samples ? `${nombre.format(a.samples)} ticket(s) comparables sur la période`
      : 'Aucun ticket avec une estimation et une heure d’appel sur la période.';
    $('attente-estimee').textContent = afficherDuree(a.estimatedSeconds);
    $('attente-reelle').textContent = afficherDuree(a.actualSeconds);
    $('attente-ecart').textContent = afficherDuree(a.differenceSeconds);
    DawriHeatmap.afficher($('carte-chaleur'), $('periode-carte'), stats.heatmap, 'fr');

    $('aucun-agent').hidden = stats.agents.length > 0;
    $('table-agents').hidden = stats.agents.length === 0;
    $('agents-stats').replaceChildren(...stats.agents.map(a => ligne([a.email, a.calls, a.served, a.noShows, a.recalls, a.transfers])));
    $('historique-stats').hidden = false;
  }

  function erreur(e) {
    if (e.status === 401) {
      DawriPersonnel.deconnecter();
      location.replace('login.html');
      return;
    }
    $('erreur-stats').textContent = e.message || 'Le serveur ne répond pas.';
    $('erreur-stats').hidden = false;
  }

  async function chargerHistorique() {
    const version = ++versionHistorique;
    const params = new URLSearchParams({ branchId: agence });
    if ($('service-stats').value) params.set('serviceTypeId', $('service-stats').value);
    try {
      const stats = await DawriPersonnel.api(`/api/stats/history?${params}`);
      if (version === versionHistorique) afficherHistorique(stats);
    } catch (e) { if (version === versionHistorique) erreur(e); }
  }

  async function chargerDirect() {
    const version = ++versionLive;
    try {
      const stats = await DawriPersonnel.api(`/api/stats/live?branchId=${encodeURIComponent(agence)}`);
      if (version === versionLive) direct(stats);
    } catch (e) { if (version === versionLive) erreur(e); }
  }

  function abonner() {
    if (!client?.connected) return;
    abonnement?.unsubscribe();
    const selection = agence;
    abonnement = client.subscribe(`/topic/branch/${selection}/stats`, message => {
      if (selection !== agence) return;
      const stats = JSON.parse(message.body);
      if (String(stats.branchId) !== agence) return;
      versionLive++;
      direct(stats);
    });
  }

  function connexion(ok) {
    $('connexion-stats').classList.toggle('coupe', !ok);
    $('connexion-stats').textContent = ok ? 'En direct' : 'Direct indisponible';
  }

  function changerAgence() {
    agence = $('agence-stats').value;
    $('erreur-stats').hidden = true;
    $('historique-stats').hidden = true;
    direct(null);
    abonner();
    chargerDirect();
    chargerHistorique();
  }

  $('agence-stats').addEventListener('change', changerAgence);
  $('service-stats').addEventListener('change', () => {
    $('erreur-stats').hidden = true;
    $('historique-stats').hidden = true;
    chargerHistorique();
  });

  (async () => {
    try {
      const agences = await DawriPersonnel.api('/api/responsable/branches');
      if (!agences.length) { $('aucune-agence').hidden = false; return; }
      $('agence-stats').replaceChildren(...agences.map(a => new Option(a.name, a.id)));
      $('dashboard').hidden = false;
      changerAgence();
      setInterval(() => {
        if (!client?.connected) chargerDirect();
        chargerHistorique();
      }, 60_000);
      if (!window.StompJs) { connexion(false); return; }
      client = new StompJs.Client({
        brokerURL: `${location.protocol === 'https:' ? 'wss' : 'ws'}://${location.host}/ws`,
        connectHeaders: { Authorization: `Bearer ${DawriPersonnel.jeton()}` },
        reconnectDelay: 3000,
        onConnect: () => { abonnement = null; abonner(); connexion(true); chargerDirect(); },
        onWebSocketClose: () => { abonnement = null; connexion(false); },
        onStompError: () => { connexion(false); chargerDirect(); }
      });
      client.activate();
    } catch (e) { erreur(e); }
  })();
})();
