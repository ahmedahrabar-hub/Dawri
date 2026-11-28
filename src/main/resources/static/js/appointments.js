(() => {
  const $ = id => document.getElementById(id);
  const params = new URLSearchParams(location.search);
  let agenceId = Number(params.get('agence')) || 1;
  let token = params.get('t');
  let agence;
  let creneaux = [];
  let fermee = false;
  let rendezVous;
  let requeteCreneaux = 0;
  let operation = false;
  let derniereErreur;

  function dateMaroc() {
    const parties = new Intl.DateTimeFormat('en', { timeZone: 'Africa/Casablanca', year: 'numeric', month: '2-digit', day: '2-digit' }).formatToParts(new Date());
    const valeur = type => parties.find(p => p.type === type).value;
    return `${valeur('year')}-${valeur('month')}-${valeur('day')}`;
  }

  function dateAffichee(iso, date = false) {
    const options = { timeZone: 'Africa/Casablanca', hour: '2-digit', minute: '2-digit' };
    if (date) Object.assign(options, { year: 'numeric', month: 'long', day: 'numeric' });
    return new Intl.DateTimeFormat(Dawri.langue === 'ar' ? 'ar-MA' : 'fr-FR', options).format(new Date(iso));
  }

  function erreur(e) {
    derniereErreur = e;
    let texte = e.cle ? Dawri.t(e.cle) : e.message || Dawri.t('erreur.reseau');
    if (e.status === 0) texte = Dawri.t('erreur.reseau');
    if (Dawri.langue === 'ar' && e.status) {
      const cle = `rdv.erreur.${e.status}`;
      texte = Dawri.t(cle) === cle ? Dawri.t('rdv.erreur') : Dawri.t(cle);
    }
    if (e.code === 'BRANCH_CLOSED') texte = Dawri.t('agence.fermee.date');
    $('erreur').textContent = texte;
    $('erreur').hidden = false;
  }

  function afficherCreneaux() {
    const selection = $('creneau').value;
    $('creneau').replaceChildren(new Option(Dawri.t('rdv.choisir'), ''), ...creneaux.map(slot =>
      new Option(`${dateAffichee(slot.startsAt)} – ${dateAffichee(slot.endsAt)}`, slot.startsAt)));
    if (creneaux.some(slot => slot.startsAt === selection)) $('creneau').value = selection;
    $('aucun').hidden = creneaux.length !== 0;
    $('aucun').textContent = Dawri.t(fermee ? 'agence.fermee.date' : 'rdv.vide');
    $('reserver').disabled = operation || !$('creneau').value;
  }

  function afficher() {
    document.title = Dawri.t(token ? 'rdv.mon' : 'rdv.titre');
    $('accueil').href = `index.html?agence=${agenceId}`;
    if (rendezVous) {
      $('agence').textContent = Dawri.nom(rendezVous.branchName);
      $('statut').textContent = Dawri.t(`rdv.${rendezVous.status}`);
      $('fermeture-confirmee').hidden = !rendezVous.closedForDate;
      $('service-confirme').textContent = Dawri.nom(rendezVous.serviceName);
      $('horaire').textContent = dateAffichee(rendezVous.startsAt, true);
      $('lien').value = `${location.origin}/appointment.html?t=${encodeURIComponent(token)}`;
      $('annuler').hidden = !rendezVous.canCancel;
      $('ticket').hidden = !rendezVous.ticketAccessToken;
      $('ticket').href = `ticket.html?t=${encodeURIComponent(rendezVous.ticketAccessToken || '')}`;
      $('nouveau').href = `appointment.html?agence=${agenceId}`;
      $('confirmation').hidden = false;
      $('reservation').hidden = true;
    } else if (agence) {
      $('agence').textContent = Dawri.nom(agence.name);
      const selection = $('service').value;
      $('service').replaceChildren(...agence.services.map(service => new Option(Dawri.nom(service.name), service.id)));
      if (agence.services.some(service => String(service.id) === selection)) $('service').value = selection;
      afficherCreneaux();
    }
  }

  async function chargerCreneaux() {
    const version = ++requeteCreneaux;
    $('erreur').hidden = true;
    creneaux = [];
    fermee = false;
    $('reserver').disabled = true;
    afficherCreneaux();
    if (!$('service').value || !$('date').value) return;
    try {
      const resultat = await Dawri.api(`/api/appointments/slots?serviceTypeId=${$('service').value}&date=${$('date').value}`);
      if (version !== requeteCreneaux) return;
      $('date').min = resultat.firstDate;
      $('date').max = resultat.lastDate;
      creneaux = resultat.slots;
      fermee = resultat.closedForDate;
      afficherCreneaux();
    } catch (e) { if (version === requeteCreneaux) erreur(e); }
  }

  async function chargerRendezVous() {
    rendezVous = await Dawri.api(`/api/appointments/${encodeURIComponent(token)}`);
    agenceId = rendezVous.branchId;
    afficher();
  }

  $('service').addEventListener('change', chargerCreneaux);
  $('date').addEventListener('change', chargerCreneaux);
  $('creneau').addEventListener('change', afficherCreneaux);
  $('reservation').addEventListener('submit', async e => {
    e.preventDefault();
    if (operation || !$('creneau').value) return;
    const phone = $('telephone').value.trim();
    if (phone && !/^0[5-7]\d{8}$/.test(phone)) { erreur({ cle: 'rdv.telephone.invalide' }); return; }
    operation = true;
    $('reserver').disabled = true;
    $('erreur').hidden = true;
    try {
      rendezVous = await Dawri.api('/api/appointments', { method: 'POST', body: JSON.stringify({
        serviceTypeId: Number($('service').value), startsAt: $('creneau').value, phone: phone || null
      }) });
      token = rendezVous.accessToken;
      try { localStorage.setItem('dawri.rendez-vous', token); } catch { /* navigation privée */ }
      history.replaceState(null, '', `appointment.html?t=${encodeURIComponent(token)}`);
      $('memoire').hidden = true;
      afficher();
    } catch (e) {
      if (e.status === 409) await chargerCreneaux();
      erreur(e);
    } finally {
      operation = false;
      $('reserver').disabled = !$('creneau').value;
    }
  });

  $('annuler').addEventListener('click', async () => {
    if (operation || !confirm(Dawri.t('rdv.confirmer'))) return;
    operation = true;
    $('annuler').disabled = true;
    try {
      rendezVous = await Dawri.api(`/api/appointments/${encodeURIComponent(token)}`, { method: 'DELETE' });
      $('erreur').hidden = true;
      afficher();
    } catch (e) { erreur(e); }
    finally { operation = false; $('annuler').disabled = false; }
  });

  document.querySelector('.langue').addEventListener('click', () => Dawri.changerLangue(() => {
    afficher();
    if (derniereErreur && !$('erreur').hidden) erreur(derniereErreur);
  }));
  Dawri.appliquerLangue();
  (async () => {
    try {
      if (token) { await chargerRendezVous(); return; }
      try {
        const precedent = localStorage.getItem('dawri.rendez-vous');
        if (precedent) { $('memoire').href = `appointment.html?t=${encodeURIComponent(precedent)}`; $('memoire').hidden = false; }
      } catch { /* navigation privée */ }
      agence = await Dawri.api(`/api/branches/${agenceId}`);
      $('date').value = dateMaroc();
      $('date').min = $('date').value;
      afficher();
      $('reservation').hidden = false;
      await chargerCreneaux();
    } catch (e) { erreur(e); }
  })();
  setInterval(() => {
    if (token && !operation) chargerRendezVous().catch(erreur);
  }, 30000);
})();
