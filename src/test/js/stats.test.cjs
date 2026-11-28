const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const assert = require('node:assert/strict');
const test = require('node:test');

const base = path.resolve(__dirname, '../../main/resources/static/js');
const lire = fichier => fs.readFileSync(path.join(base, fichier), 'utf8');
const terminer = () => new Promise(resolve => setImmediate(resolve));
const agence = id => ({ id, name: `Agence ${id}` });
const live = id => ({ branchId: Number(id), waiting: Number(id), called: 0, servedToday: 1, noShowToday: 0,
  cancelledToday: 0, openCounters: 1, avgWaitSeconds: 20, avgServiceSeconds: 50,
  services: [{ serviceTypeId: Number(id) * 10, name: 'Accueil', waiting: Number(id), servedToday: 1 }] });

function dom() {
  const elements = new Map();
  const noeud = () => ({ value: '', hidden: true, children: [], handlers: {},
    style: { setProperty(cle, valeur) { this[cle] = valeur; } }, classList: { toggle() {} },
    addEventListener(nom, callback) { this.handlers[nom] = callback; },
    append(...enfants) { this.children.push(...enfants); },
    replaceChildren(...enfants) { this.children = enfants; this.value = enfants[0]?.value ?? ''; },
    insertRow() { const row = noeud(); this.append(row); return row; },
    insertCell() { const cell = noeud(); this.append(cell); return cell; },
    createTHead() { const enTete = noeud(); this.append(enTete); return enTete; },
    createTBody() { const corps = noeud(); this.append(corps); return corps; }
  });
  function element(id) {
    if (!elements.has(id)) elements.set(id, noeud());
    return elements.get(id);
  }
  return { element, document: { getElementById: element, createElement: noeud, querySelector: element } };
}

test('Le tableau de bord charge l’agence et utilise le jeton du responsable pour le direct', async () => {
  const { document, element } = dom();
  const demandes = [];
  const abonnements = [];
  let client;
  class Client {
    constructor(config) { this.config = config; client = this; }
    activate() { this.connected = true; this.config.onConnect(); }
    subscribe(url, recevoir) {
      const abonnement = { url, recevoir, unsubscribe() { this.ferme = true; } };
      abonnements.push(abonnement);
      return abonnement;
    }
  }
  vm.runInNewContext(lire('dashboard.js'), {
    document, URLSearchParams, setInterval() {},
    window: { StompJs: true }, StompJs: { Client }, location: { protocol: 'http:', host: 'localhost' },
    Option: function(texte, valeur) { this.value = String(valeur); this.textContent = texte; },
    Dawri: { t: cle => cle }, DawriHeatmap: { afficher() {} },
    DawriPersonnel: { jeton: () => 'personnel', async api(url) {
      demandes.push(url);
      if (url === '/api/responsable/branches') return [agence(1), agence(2)];
      if (url.startsWith('/api/stats/live')) return live(url.split('=').at(-1));
      return { traffic: { completedHours: 10, ticketsToday: 8, todayAtCutoff: 7, usualAtCutoff: 6, observedDays: 2 },
        waitComparison: { samples: 1, estimatedSeconds: 20, actualSeconds: 50, differenceSeconds: 30 }, agents: [] };
    } }
  });
  await terminer();
  assert.equal(client.config.connectHeaders.Authorization, 'Bearer personnel');
  assert.equal(abonnements[0].url, '/topic/branch/1/stats');
  assert.equal(element('waiting').textContent, '1');
  assert.equal(element('attente-ecart').textContent, '30 s');

  element('agence-stats').value = '2';
  element('agence-stats').handlers.change();
  await terminer();
  assert.equal(abonnements[0].ferme, true);
  assert.equal(abonnements[1].url, '/topic/branch/2/stats');
  abonnements[0].recevoir({ body: JSON.stringify({ ...live(1), waiting: 99 }) });
  assert.equal(element('waiting').textContent, '2');
  abonnements[1].recevoir({ body: JSON.stringify({ ...live(2), waiting: 12 }) });
  assert.equal(element('waiting').textContent, '12');
  element('service-stats').value = '20';
  element('service-stats').handlers.change();
  await terminer();
  assert.ok(demandes.includes('/api/stats/history?branchId=2&serviceTypeId=20'));
});

test('La carte affiche les heures, les valeurs et les textes publics en arabe', () => {
  const { document, element } = dom();
  const clefs = [];
  const tableau = element('tableau');
  const periode = element('periode');
  const carte = { firstDate: '2026-11-02', lastDate: '2026-11-08', weekdays: [{ weekday: 1, observedDays: 1,
    averageByHour: Array.from({ length: 24 }, (_, i) => i === 8 ? 1.5 : 0) }] };
  vm.runInNewContext(`${lire('stats-heatmap.js')}\nDawriHeatmap.afficher(tableau, periode, carte)`, {
    document, tableau, periode, carte,
    Dawri: { langue: 'ar', t(cle, _vars, langue) { clefs.push([cle, langue]); return cle; } }
  });
  assert.equal(tableau.hidden, false);
  assert.equal(tableau.children[0].children[0].children.length, 25);
  const ligne = tableau.children[1].children[0];
  assert.match(ligne.children[0].textContent, /[\u0600-\u06ff]/);
  assert.ok(ligne.children[9].style['--intensite']);
  assert.equal(ligne.children.length, 25);
  assert.deepEqual(clefs, [['stats.periode', 'ar'], ['stats.jour', 'ar']]);
});

test('La page citoyenne charge uniquement la carte publique de l’agence et du service choisis', async () => {
  const { document, element } = dom();
  const demandes = [];
  const cartes = [];
  const branche = { ...agence(3), services: [{ id: 30, name: 'Service' }] };
  vm.runInNewContext(lire('heatmap.js'), {
    document, URLSearchParams, location: { search: '?agence=3' },
    Option: function(texte, valeur) { this.value = String(valeur); this.textContent = texte; },
    DawriHeatmap: { afficher(_table, _periode, carte) { cartes.push(carte); } },
    Dawri: { nom: n => n, t: cle => cle, appliquerLangue() {}, changerLangue(callback) { callback(); },
      async api(url) { demandes.push(url); return url.startsWith('/api/branches/') ? branche : { url }; }
    }
  });
  await terminer();
  assert.equal(element('ticket-carte').href, 'index.html?agence=3');
  assert.equal(element('contenu-carte').hidden, false);
  element('service-carte').value = '30';
  await element('service-carte').handlers.change();
  assert.deepEqual(demandes, ['/api/branches/3', '/api/stats/heatmap?branchId=3', '/api/stats/heatmap?branchId=3&serviceTypeId=30']);
  assert.equal(cartes.at(-1).url, demandes.at(-1));
});
