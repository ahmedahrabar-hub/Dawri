(() => {
  const $ = id => document.getElementById(id);
  const agenceForm = $('form-agence');
  const serviceForm = $('form-service');
  const guichetForm = $('form-guichet');
  const utilisateurForm = $('form-utilisateur');
  const affectationForm = $('form-affectation');
  const roles = { AGENT: 'Agent', RESPONSABLE: 'Responsable', ADMINISTRATEUR: 'Administrateur' };
  let agences = [];
  let services = [];
  let guichetsOrganisation = [];

  function message(id, texte = '') {
    $(id).textContent = texte;
    $(id).hidden = !texte;
  }

  async function action(operation) {
    message('erreur');
    message('confirmation');
    try {
      await operation();
    } catch (erreur) {
      if (erreur.status === 401) {
        DawriPersonnel.deconnecter();
        location.replace('login.html');
        return;
      }
      message('erreur', Object.values(erreur.champs || {})[0] || erreur.message || 'Le serveur ne répond pas.');
    }
  }

  function remplir(form, valeurs) {
    form.reset();
    for (const [nom, valeur] of Object.entries(valeurs)) {
      const champ = form.elements.namedItem(nom);
      if (!champ || nom === 'serviceIds') continue;
      if (champ.type === 'checkbox') champ.checked = valeur;
      else champ.value = valeur ?? '';
    }
  }

  function bouton(libelle, operation) {
    const element = document.createElement('button');
    element.type = 'button';
    element.className = 'bouton-secondaire';
    element.textContent = libelle;
    element.addEventListener('click', () => action(operation));
    return element;
  }

  function ligne(valeurs, actions) {
    const tr = document.createElement('tr');
    for (const valeur of valeurs) {
      const td = document.createElement('td');
      td.textContent = valeur;
      tr.append(td);
    }
    const td = document.createElement('td');
    td.className = 'admin-actions';
    td.append(...actions);
    tr.append(td);
    return tr;
  }

  const etat = actif => actif ? 'Actif' : 'Désactivé';
  const cheminAgence = () => `/api/admin/branches/${$('agence').value}`;

  async function chargerAgence() {
    const branch = agences.find(a => String(a.id) === $('agence').value);
    $('section-services').hidden = !branch;
    $('section-guichets').hidden = !branch;
    $('qr').hidden = !branch;
    serviceForm.reset();
    guichetForm.reset();
    if (!branch) return;
    remplir(agenceForm, branch);
    $('qr').href = `qr.html?agence=${branch.id}`;
    const donnees = await Promise.all([
      DawriPersonnel.api(`${cheminAgence()}/services`),
      DawriPersonnel.api(`${cheminAgence()}/counters`)
    ]);
    services = donnees[0];
    $('services').replaceChildren(...services.map(service => ligne(
      [service.name, service.prefix, `${Math.round(service.avgServiceSeconds)} s`, etat(service.active)],
      [bouton('Modifier', () => remplir(serviceForm, service))]
    )));
    $('choix-services').replaceChildren(...services.map(service => {
      const label = document.createElement('label');
      const input = document.createElement('input');
      input.type = 'checkbox';
      input.name = 'serviceIds';
      input.value = service.id;
      label.append(input, document.createTextNode(` ${service.name} (${etat(service.active)})`));
      return label;
    }));
    $('guichets').replaceChildren(...donnees[1].map(counter => ligne(
      [counter.number, counter.serviceIds.map(id => services.find(s => s.id === id)?.name || id).join(', '),
        counter.active ? counter.status : 'Désactivé'],
      [bouton('Modifier', () => {
        remplir(guichetForm, { id: counter.id, number: counter.number, active: counter.active });
        guichetForm.querySelectorAll('[name=serviceIds]').forEach(input => {
          input.checked = counter.serviceIds.includes(Number(input.value));
        });
      })]
    )));
  }

  async function chargerPersonnel() {
    const groupes = await Promise.all(agences.map(async agence => {
      const guichets = await DawriPersonnel.api(`/api/admin/branches/${agence.id}/counters`);
      return guichets.map(g => ({ ...g, agence }));
    }));
    guichetsOrganisation = groupes.flat();
    const utilisateurs = await DawriPersonnel.api('/api/admin/users');
    $('utilisateurs').replaceChildren(...utilisateurs.map(user => {
      const affecte = guichetsOrganisation.find(g => g.id === user.counterId);
      const actions = [bouton('Modifier', () => {
        remplir(utilisateurForm, user);
        utilisateurForm.elements.role.disabled = true;
        utilisateurForm.elements.password.required = false;
        $('champ-password').hidden = true;
      }), bouton('Débloquer', async () => {
        await DawriPersonnel.api(`/api/admin/users/${user.id}/unlock`, { method: 'POST' });
        await chargerPersonnel();
        message('confirmation', 'Compte débloqué.');
      })];
      if (user.role === 'AGENT') actions.push(bouton('Affecter', () => {
        affectationForm.hidden = false;
        affectationForm.elements.id.value = user.id;
        $('agent-affecte').textContent = user.email;
        $('affectation').replaceChildren(new Option('Sans affectation', ''), ...guichetsOrganisation
          .filter(g => (g.active && g.agence.active) || g.id === user.counterId)
          .map(g => new Option(`${g.agence.name} · Guichet ${g.number}`, g.id)));
        $('affectation').value = user.counterId ?? '';
      }));
      const bloque = user.lockedUntil && new Date(user.lockedUntil) > new Date();
      return ligne([user.email, roles[user.role], bloque ? 'Bloqué temporairement' : etat(user.active),
        affecte ? `${affecte.agence.name} · ${affecte.number}` : 'Sans affectation'], actions);
    }));
  }

  async function charger() {
    const selection = $('agence').value;
    agences = await DawriPersonnel.api('/api/admin/branches');
    $('agence').replaceChildren(...agences.map(a => new Option(`${a.name} (${etat(a.active)})`, a.id)));
    if (agences.some(a => String(a.id) === selection)) $('agence').value = selection;
    await chargerAgence();
    await chargerPersonnel();
  }

  function soumettre(form, operation) {
    form.addEventListener('submit', e => {
      e.preventDefault();
      const submit = form.querySelector('[type=submit]');
      submit.disabled = true;
      action(async () => {
        await operation();
        await charger();
        message('confirmation', 'Enregistrement effectué.');
      }).finally(() => { submit.disabled = false; });
    });
  }

  soumettre(agenceForm, async () => {
    const f = agenceForm.elements;
    const id = f.id.value;
    const result = await DawriPersonnel.api(`/api/admin/branches${id ? '/' + id : ''}`, {
      method: id ? 'PUT' : 'POST',
      body: JSON.stringify({ name: f.name.value, address: f.address.value,
        openingTime: f.openingTime.value, closingTime: f.closingTime.value, active: f.active.checked })
    });
    if (!id) $('agence').append(new Option(result.name, result.id, true, true));
  });

  soumettre(serviceForm, async () => {
    const f = serviceForm.elements;
    const id = f.id.value;
    await DawriPersonnel.api(`${cheminAgence()}/services${id ? '/' + id : ''}`, {
      method: id ? 'PUT' : 'POST',
      body: JSON.stringify({ name: f.name.value, prefix: f.prefix.value,
        avgServiceSeconds: Number(f.avgServiceSeconds.value), active: f.active.checked })
    });
  });

  soumettre(guichetForm, async () => {
    const f = guichetForm.elements;
    const id = f.id.value;
    await DawriPersonnel.api(`${cheminAgence()}/counters${id ? '/' + id : ''}`, {
      method: id ? 'PUT' : 'POST',
      body: JSON.stringify({ number: Number(f.number.value), active: f.active.checked,
        serviceIds: [...guichetForm.querySelectorAll('[name=serviceIds]:checked')].map(input => Number(input.value)) })
    });
  });

  soumettre(utilisateurForm, async () => {
    const f = utilisateurForm.elements;
    const id = f.id.value;
    const body = id ? { email: f.email.value, active: f.active.checked }
      : { email: f.email.value, password: f.password.value, role: f.role.value, active: f.active.checked };
    await DawriPersonnel.api(`/api/admin/users${id ? '/' + id : ''}`, {
      method: id ? 'PUT' : 'POST', body: JSON.stringify(body)
    });
    utilisateurForm.reset();
  });

  soumettre(affectationForm, async () => {
    const f = affectationForm.elements;
    await DawriPersonnel.api(`/api/admin/users/${f.id.value}/counter`, {
      method: 'PUT', body: JSON.stringify({ counterId: f.counterId.value ? Number(f.counterId.value) : null })
    });
    affectationForm.hidden = true;
  });

  utilisateurForm.addEventListener('reset', () => {
    utilisateurForm.elements.role.disabled = false;
    utilisateurForm.elements.password.required = true;
    $('champ-password').hidden = false;
  });
  [agenceForm, serviceForm, guichetForm, utilisateurForm].forEach(form => {
    form.addEventListener('reset', () => { form.elements.id.value = ''; });
  });
  $('nouvelle-agence').addEventListener('click', () => {
    agenceForm.reset();
    agenceForm.elements.id.value = '';
  });
  $('agence').addEventListener('change', () => action(chargerAgence));
  action(async () => {
    const user = await DawriPersonnel.api('/api/auth/me');
    if (user.role !== 'ADMINISTRATEUR') throw { message: "Accès réservé à l'administrateur." };
    await charger();
    $('contenu').hidden = false;
  });
})();
