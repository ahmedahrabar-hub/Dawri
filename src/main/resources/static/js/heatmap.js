(() => {
  const $ = id => document.getElementById(id);
  const agenceId = Number(new URLSearchParams(location.search).get('agence')) || 1;
  let agence;
  let carte;
  let requete = 0;

  function afficher() {
    document.title = `Dawri — ${Dawri.t('stats.affluence')}`;
    if (!agence) return;
    $('agence-carte').textContent = Dawri.nom(agence.name);
    const choix = $('service-carte');
    const valeur = choix.value;
    choix.replaceChildren(new Option(Dawri.t('stats.tous-services'), ''),
      ...agence.services.map(service => new Option(Dawri.nom(service.name), service.id)));
    choix.value = valeur;
    if (carte) DawriHeatmap.afficher($('carte-chaleur'), $('periode-carte'), carte);
    else $('periode-carte').textContent = Dawri.t('stats.chargement');
    if (!$('erreur-carte').hidden) $('erreur-carte').textContent = Dawri.t('stats.erreur');
  }

  async function charger() {
    const version = ++requete;
    const params = new URLSearchParams({ branchId: agenceId });
    if ($('service-carte').value) params.set('serviceTypeId', $('service-carte').value);
    $('erreur-carte').hidden = true;
    $('carte-chaleur').hidden = true;
    carte = null;
    afficher();
    try {
      const resultat = await Dawri.api(`/api/stats/heatmap?${params}`);
      if (version !== requete) return;
      carte = resultat;
      afficher();
    } catch {
      if (version !== requete) return;
      $('periode-carte').textContent = '';
      erreur();
    }
  }

  function erreur() {
    $('erreur-carte').textContent = Dawri.t('stats.erreur');
    $('erreur-carte').hidden = false;
  }

  $('accueil-carte').href = $('ticket-carte').href = `index.html?agence=${agenceId}`;
  $('service-carte').addEventListener('change', charger);
  document.querySelector('.langue').addEventListener('click', () => Dawri.changerLangue(afficher));
  Dawri.appliquerLangue();
  Dawri.api(`/api/branches/${agenceId}`).then(resultat => {
    agence = resultat;
    $('contenu-carte').hidden = false;
    return charger();
  }).catch(erreur);
})();
