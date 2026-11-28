(() => {
  const $ = id => document.getElementById(id);
  let admin = false;
  let occupe = false;

  function adresse() {
    if (admin) return '/api/admin/holidays';
    const agence = $('agence').value;
    return agence ? `/api/responsable/branches/${encodeURIComponent(agence)}/closures` : null;
  }

  function erreur(e) {
    if (e.status === 401) {
      DawriPersonnel.deconnecter();
      location.replace('login.html');
      return;
    }
    $('erreur').textContent = e.message || 'Le serveur ne répond pas.';
    $('erreur').hidden = false;
  }

  function verrouiller(etat) {
    occupe = etat;
    $('agence').disabled = etat;
    $('ajouter').disabled = etat || !adresse();
    $('dates').querySelectorAll('button').forEach(bouton => { bouton.disabled = etat; });
  }

  function afficher(dates) {
    $('dates').replaceChildren(...dates.map(jour => {
      const ligne = document.createElement('tr');
      const date = document.createElement('td');
      date.textContent = jour.date;
      const etat = document.createElement('td');
      etat.textContent = jour.active ? 'Active' : 'Désactivée';
      const action = document.createElement('td');
      const bouton = document.createElement('button');
      bouton.type = 'button';
      bouton.className = 'bouton-secondaire';
      bouton.textContent = jour.active ? 'Désactiver' : 'Réactiver';
      bouton.setAttribute('aria-label', `${bouton.textContent} la fermeture du ${jour.date}`);
      bouton.addEventListener('click', () => enregistrer(jour.date, !jour.active));
      action.append(bouton);
      ligne.append(date, etat, action);
      return ligne;
    }));
    $('aucune').hidden = dates.length > 0;
  }

  async function charger() {
    const url = adresse();
    afficher(url ? await DawriPersonnel.api(url) : []);
  }

  async function enregistrer(date, active) {
    const url = adresse();
    if (!url || !date || occupe) return;
    $('erreur').hidden = true;
    $('confirmation').hidden = true;
    verrouiller(true);
    try {
      await DawriPersonnel.api(`${url}/${encodeURIComponent(date)}`, {
        method: 'PUT', body: JSON.stringify({ active })
      });
      await charger();
      $('confirmation').textContent = active ? 'Fermeture enregistrée.' : 'Fermeture désactivée.';
      $('confirmation').hidden = false;
    } catch (e) { erreur(e); }
    finally { verrouiller(false); }
  }

  $('formulaire').addEventListener('submit', e => {
    e.preventDefault();
    enregistrer($('date').value, true);
  });

  $('agence').addEventListener('change', async () => {
    $('confirmation').hidden = true;
    $('erreur').hidden = true;
    $('dates').replaceChildren();
    verrouiller(true);
    try { await charger(); } catch (e) { erreur(e); }
    finally { verrouiller(false); }
  });

  (async () => {
    try {
      const utilisateur = await DawriPersonnel.api('/api/auth/me');
      admin = utilisateur.role === 'ADMINISTRATEUR';
      if (!admin && utilisateur.role !== 'RESPONSABLE') {
        throw { message: "Accès réservé au responsable et à l’administrateur." };
      }
      $('titre').textContent = admin ? 'Jours fériés' : 'Fermetures exceptionnelles';
      $('perimetre').textContent = admin
        ? 'Les dates actives ferment toutes les agences de votre organisation.'
        : 'Les dates actives ferment uniquement l’agence sélectionnée.';
      if (!admin) {
        const agences = await DawriPersonnel.api('/api/responsable/branches');
        $('agence').replaceChildren(...agences.map(a => new Option(a.name, a.id)));
        $('choix-agence').hidden = false;
      }
      await charger();
      verrouiller(false);
      $('calendrier').hidden = false;
    } catch (e) { erreur(e); }
  })();
})();
