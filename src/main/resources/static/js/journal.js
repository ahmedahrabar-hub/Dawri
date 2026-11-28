(() => {
  const $ = id => document.getElementById(id);
  const libelles = {
    CONNEXION: 'Connexion', ECHEC_CONNEXION: 'Échec de connexion', CREATION: 'Création',
    MODIFICATION: 'Modification', DESACTIVATION: 'Désactivation', REACTIVATION: 'Réactivation',
    AFFECTATION: 'Affectation', DEBLOCAGE: 'Déblocage', CHANGEMENT_MOT_DE_PASSE: 'Changement de mot de passe',
    APPEL: 'Appel', SERVI: 'Ticket servi', ABSENT: 'Absent', RAPPEL: 'Rappel', TRANSFERT: 'Transfert',
    OUVERTURE: 'Ouverture', PAUSE: 'Pause', FERMETURE: 'Fermeture', POINTAGE_RENDEZ_VOUS: 'Pointage du rendez-vous'
  };
  const roles = { AGENT: 'Agent', RESPONSABLE: 'Responsable', ADMINISTRATEUR: 'Administrateur' };
  const cibles = { COMPTE: 'Compte', AGENCE: 'Agence', SERVICE: 'Service', GUICHET: 'Guichet', TICKET: 'Ticket',
    RENDEZ_VOUS: 'Rendez-vous', JOUR_FERIE: 'Jour férié', FERMETURE_AGENCE: 'Fermeture exceptionnelle' };
  let agences = new Map();
  let page = 0;
  let totalPages = 0;
  let filtres = new URLSearchParams();
  let chargement = false;

  function erreur(e) {
    if (e.status === 401) {
      DawriPersonnel.deconnecter();
      location.replace('login.html');
      return;
    }
    $('erreur').textContent = e.message || 'Le serveur ne répond pas.';
    $('erreur').hidden = false;
  }

  function boutons() {
    $('filtres').querySelector('[type=submit]').disabled = chargement;
    $('filtres').querySelector('[type=reset]').disabled = chargement;
    $('precedente').disabled = chargement || page <= 0;
    $('suivante').disabled = chargement || page + 1 >= totalPages;
  }

  async function charger(numero) {
    if (chargement) return;
    chargement = true;
    $('erreur').hidden = true;
    boutons();
    try {
      const parametres = new URLSearchParams(filtres);
      parametres.set('page', numero);
      const resultat = await DawriPersonnel.api(`/api/action-logs?${parametres}`);
      page = resultat.page;
      totalPages = resultat.totalPages;
      $('resultat').textContent = resultat.totalElements ? `${resultat.totalElements} action(s)` : 'Aucune action pour ces filtres.';
      $('page').textContent = totalPages ? `Page ${page + 1} sur ${totalPages}` : '';
      $('lignes').replaceChildren(...resultat.content.map(entree => {
        const ligne = document.createElement('tr');
        const valeurs = [new Date(entree.occurredAt).toLocaleString('fr-FR'), entree.actorEmail,
          roles[entree.actorRole], libelles[entree.action] || entree.action,
          `${cibles[entree.targetType] || entree.targetType} ${entree.targetId}`,
          entree.branchId == null ? 'Organisation' : agences.get(entree.branchId) || `Agence ${entree.branchId}`,
          entree.details || ''];
        for (const valeur of valeurs) {
          const cellule = document.createElement('td');
          cellule.textContent = valeur;
          ligne.append(cellule);
        }
        return ligne;
      }));
    } catch (e) {
      erreur(e);
    } finally {
      chargement = false;
      boutons();
    }
  }

  $('filtres').addEventListener('submit', e => {
    e.preventDefault();
    if (chargement) return;
    filtres = new URLSearchParams();
    for (const nom of ['branchId', 'actorId', 'action', 'from', 'until']) {
      const valeur = $('filtres').elements.namedItem(nom).value;
      if (valeur) filtres.set(nom, nom === 'from' || nom === 'until' ? new Date(valeur).toISOString() : valeur);
    }
    charger(0);
  });
  $('filtres').addEventListener('reset', () => {
    filtres = new URLSearchParams();
    charger(0);
  });
  $('precedente').addEventListener('click', () => charger(page - 1));
  $('suivante').addEventListener('click', () => charger(page + 1));

  (async () => {
    try {
      const user = await DawriPersonnel.api('/api/auth/me');
      if (user.role !== 'RESPONSABLE' && user.role !== 'ADMINISTRATEUR') {
        throw { message: "Accès réservé au responsable et à l'administrateur." };
      }
      $('administration').hidden = user.role !== 'ADMINISTRATEUR';
      $('tableau-de-bord').hidden = user.role !== 'RESPONSABLE';
      $('calendrier-fermetures').hidden = false;
      const options = await DawriPersonnel.api('/api/action-logs/options');
      agences = new Map(options.branches.map(agence => [agence.id, agence.name]));
      $('agence').append(...options.branches.map(agence => new Option(agence.name, agence.id)));
      $('personnel').append(...options.users.map(user => new Option(user.email, user.id)));
      $('action').append(...options.actions.map(action => new Option(libelles[action] || action, action)));
      $('journal').hidden = false;
      await charger(0);
    } catch (e) { erreur(e); }
  })();
})();
