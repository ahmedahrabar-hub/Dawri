const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const assert = require('node:assert/strict');
const test = require('node:test');

const html = fs.readFileSync(path.resolve(__dirname, '../../main/resources/static/agent.html'), 'utf8');
const script = html.split('<script>').at(-1).split('</script>')[0];
const terminer = () => new Promise(resolve => setImmediate(resolve));

async function ouvrir(affecte) {
  const demandes = [];
  const abonnements = [];
  const elements = new Map();
  const guichet = { id: 42, number: 2, status: 'OPEN', services: ['Accueil'] };
  const agence = { name: 'Agence affectée', organizationName: 'Dawri', services: [
    { id: 5, prefix: 'A', name: 'Accueil' }, { id: 6, prefix: 'B', name: 'Autre service' }
  ] };
  let entetes;
  function noeud() {
    return { hidden: true, value: '', handlers: {}, style: {},
      classList: { toggle() {} }, setAttribute() {},
      addEventListener(type, action) { this.handlers[type] = action; },
      replaceChildren(...elements) { this.options = elements; this.value = elements[0]?.value || ''; } };
  }
  function element(id) {
    if (!elements.has(id)) elements.set(id, noeud());
    return elements.get(id);
  }
  vm.runInNewContext(script, {
    document: { getElementById: element, querySelectorAll: () => [], createElement: noeud },
    location: { search: '?agence=99' }, window: { StompJs: true }, setInterval() {},
    Option: function(texte, valeur) { this.value = String(valeur); this.textContent = texte; },
    Dawri: {
      async api(url) { demandes.push({ url }); return agence; },
      connecter(surConnexion, _surEtat, headers) {
        entetes = headers;
        const client = { connected: true, subscribe(url) { abonnements.push(url); return { unsubscribe() {} }; } };
        surConnexion(client);
        return client;
      }
    },
    DawriPersonnel: {
      jeton: () => 'agent',
      async api(url, options) {
        demandes.push({ url, options });
        if (url === '/api/agent/counter') {
          if (!affecte) throw { status: 409, message: 'Aucun guichet actif ne vous est affecté.' };
          return { branchId: 7, counter: guichet, serviceIds: [5] };
        }
        if (url === '/api/counters/42/current') return {};
        if (url === '/api/services/5/queue') return { serviceTypeId: 5, waiting: [] };
        if (url === '/api/agent/tickets') return { number: 'A001' };
        throw new Error(`Requête inattendue ${url}`);
      }
    }
  });
  await terminer();
  return { demandes, abonnements, element, entetes };
}

test('La page charge le guichet affecté et crée le ticket sans sélecteur de guichet', async () => {
  const { demandes, abonnements, element, entetes } = await ouvrir(true);
  assert.equal(demandes[0].url, '/api/agent/counter');
  assert.ok(demandes.some(d => d.url === '/api/branches/7'));
  assert.ok(demandes.every(d => !d.url.includes('/99')));
  assert.match(element('titre').textContent, /Guichet 2/);
  assert.equal(element('lien-salle').href, 'display.html?agence=7');
  assert.equal(entetes.Authorization, 'Bearer agent');
  assert.deepEqual(abonnements, ['/topic/agent/service/5/queue']);
  assert.deepEqual(element('service-guichet').options.map(o => o.value), ['5']);
  element('priorite-guichet').checked = true;
  await element('ticket-guichet').handlers.submit({ preventDefault() {} });
  const creation = demandes.at(-1);
  assert.equal(creation.url, '/api/agent/tickets');
  assert.equal(creation.options.method, 'POST');
  assert.deepEqual(JSON.parse(creation.options.body), { serviceTypeId: 5, priority: 'PRIORITAIRE' });
  assert.match(element('resultat-guichet').textContent, /A001/);
});

test('La page ne charge aucune file quand le compte n’a pas de guichet', async () => {
  const { demandes, abonnements, element } = await ouvrir(false);
  assert.deepEqual(demandes.map(d => d.url), ['/api/agent/counter']);
  assert.equal(abonnements.length, 0);
  assert.equal(element('ticket-guichet').hidden, true);
  assert.equal(element('espace-guichet').hidden, true);
  assert.match(element('erreur').textContent, /Aucun guichet actif/);
});
