const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const assert = require('node:assert/strict');
const test = require('node:test');

const base = path.resolve(__dirname, '../../main/resources/static');
const script = fs.readFileSync(path.join(base, 'js/appointments.js'), 'utf8');
const commun = fs.readFileSync(path.join(base, 'js/commun.js'), 'utf8');
const terminer = () => new Promise(resolve => setImmediate(resolve));

async function ouvrir(search = '?agence=1', { fermee = false } = {}) {
  const elements = new Map();
  const demandes = [];
  const memoire = new Map();
  const debut = new Date(Date.now() + 86400000).toISOString();
  let nouvelleAdresse;
  let rafraichir;
  let pointe = false;
  const confirmation = {
    accessToken: 'a'.repeat(43), status: 'BOOKED', branchName: 'Agence', branchId: 1,
    serviceName: 'Carte', startsAt: debut, endsAt: debut, canCancel: true
  };
  function element(id) {
    if (!elements.has(id)) elements.set(id, {
      value: '', hidden: false, disabled: false, handlers: {}, children: [],
      addEventListener(type, handler) { this.handlers[type] = handler; },
      replaceChildren(...children) { this.children = children; this.value = children[0]?.value ?? ''; }
    });
    return elements.get(id);
  }
  vm.runInNewContext(script, {
    Date, Intl, URLSearchParams,
    Option: function(text, value) { this.text = text; this.value = String(value); },
    document: { title: '', getElementById: element, querySelector: () => element('langue') },
    location: { search, origin: 'http://localhost' },
    history: { replaceState(_state, _title, url) { nouvelleAdresse = url; } },
    localStorage: { getItem: key => memoire.get(key), setItem: (key, value) => memoire.set(key, value) },
    confirm: () => true,
    setInterval(callback) { rafraichir = callback; },
    Dawri: {
      langue: 'fr', nom: value => value, t: key => key, appliquerLangue() {}, changerLangue(callback) { callback(); },
      async api(url, options = {}) {
        demandes.push({ url, options });
        if (url.startsWith('/api/branches/')) return { name: 'Agence', services: [{ id: 1, name: 'Carte' }] };
        if (url.startsWith('/api/appointments/slots?')) return {
          firstDate: '2026-01-01', lastDate: '2030-12-31', closedForDate: fermee,
          slots: fermee ? [] : [{ startsAt: debut, endsAt: debut }]
        };
        if (options.method === 'DELETE') return { ...confirmation, status: 'CANCELLED', canCancel: false };
        if (pointe) return { ...confirmation, status: 'CHECKED_IN', ticketAccessToken: 'ticket-test', ticketNumber: 'A001', canCancel: false };
        return confirmation;
      }
    }
  });
  await terminer();
  return { element, demandes, memoire, debut, adresse: () => nouvelleAdresse,
    async pointer() { pointe = true; rafraichir(); await terminer(); } };
}

test('Une agence fermée pour la date choisie affiche le motif et empêche la réservation', async () => {
  const page = await ouvrir('?agence=1', { fermee: true });
  assert.equal(page.element('aucun').textContent, 'agence.fermee.date');
  assert.equal(page.element('aucun').hidden, false);
  assert.equal(page.element('reserver').disabled, true);
  await page.element('reservation').handlers.submit({ preventDefault() {} });
  assert.equal(page.demandes.some(d => d.options.method === 'POST'), false);
});

test('La réservation envoie le service, le créneau et le téléphone puis conserve le lien', async () => {
  const page = await ouvrir();
  page.element('creneau').value = page.debut;
  page.element('telephone').value = '0612345678';
  await page.element('reservation').handlers.submit({ preventDefault() {} });
  const request = page.demandes.find(demande => demande.options.method === 'POST');
  assert.deepEqual(JSON.parse(request.options.body), { serviceTypeId: 1, startsAt: page.debut, phone: '0612345678' });
  assert.equal(page.memoire.get('dawri.rendez-vous'), 'a'.repeat(43));
  assert.equal(page.adresse(), `appointment.html?t=${'a'.repeat(43)}`);
  assert.equal(page.element('confirmation').hidden, false);
});

test('Le téléphone invalide ne déclenche pas de réservation', async () => {
  const page = await ouvrir();
  page.element('creneau').value = page.debut;
  page.element('telephone').value = '123';
  await page.element('reservation').handlers.submit({ preventDefault() {} });
  assert.equal(page.demandes.some(demande => demande.options.method === 'POST'), false);
  assert.equal(page.element('erreur').hidden, false);
});

test('Après le pointage, le citoyen retrouve le lien de son ticket', async () => {
  const page = await ouvrir(`?t=${'a'.repeat(43)}`);
  assert.equal(page.element('ticket').hidden, true);
  await page.pointer();
  assert.equal(page.element('ticket').hidden, false);
  assert.equal(page.element('ticket').href, 'ticket.html?t=ticket-test');
  assert.equal(page.element('annuler').hidden, true);
});

test('Les textes de rendez-vous existent en français et en arabe', () => {
  const stockage = new Map();
  const dawri = vm.runInNewContext(`${commun}\nDawri;`, {
    document: { documentElement: {}, querySelectorAll: () => [], querySelector: () => null },
    localStorage: { getItem: key => stockage.get(key), setItem: (key, value) => stockage.set(key, value) }
  });
  const cles = [...new Set([...commun.matchAll(/'(rdv\.[^']+)'\s*:/g)].map(match => match[1]))];
  const francais = cles.map(cle => dawri.t(cle));
  dawri.changerLangue();
  cles.forEach((cle, index) => {
    assert.notEqual(francais[index], cle);
    assert.notEqual(dawri.t(cle), cle);
    assert.notEqual(dawri.t(cle), francais[index]);
  });
});
