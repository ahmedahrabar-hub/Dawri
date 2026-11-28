const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const assert = require('node:assert/strict');
const test = require('node:test');

const script = fs.readFileSync(path.resolve(__dirname, '../../main/resources/static/js/closures.js'), 'utf8');
const date = '2026-12-01';

async function ouvrir(role) {
  const elements = new Map();
  const demandes = [];
  const jours = new Map();
  function noeud() {
    return {
      children: [], handlers: {}, hidden: true, value: '',
      addEventListener(nom, handler) { this.handlers[nom] = handler; },
      setAttribute() {}, querySelectorAll() { return []; },
      append(...enfants) { this.children.push(...enfants); },
      replaceChildren(...enfants) {
        this.children = enfants;
        this.value = enfants[0]?.value ?? '';
      }
    };
  }
  function element(id) {
    if (!elements.has(id)) elements.set(id, noeud());
    return elements.get(id);
  }
  vm.runInNewContext(script, {
    document: { getElementById: element, createElement: noeud },
    Option: function(texte, valeur) { this.value = String(valeur); this.textContent = texte; },
    DawriPersonnel: {
      async api(url, options) {
        demandes.push({ url, options });
        if (url === '/api/auth/me') return { role };
        if (url === '/api/responsable/branches') return [{ id: 7, name: 'Agence' }, { id: 9, name: 'Autre agence' }];
        if (options?.method === 'PUT') {
          const racine = url.slice(0, url.lastIndexOf('/'));
          jours.set(racine, [{ date, active: JSON.parse(options.body).active }]);
          return;
        }
        return jours.get(url) || [];
      }
    }
  });
  await new Promise(resolve => setImmediate(resolve));
  return { element, demandes, enregistrer: async () => {
    element('date').value = date;
    element('formulaire').handlers.submit({ preventDefault() {} });
    await new Promise(resolve => setImmediate(resolve));
  } };
}

test('L’administrateur enregistre et désactive une date du calendrier des jours fériés', async () => {
  const page = await ouvrir('ADMINISTRATEUR');
  assert.equal(page.element('choix-agence').hidden, true);
  await page.enregistrer();
  assert.equal(page.demandes.at(-2).url, `/api/admin/holidays/${date}`);
  assert.deepEqual(JSON.parse(page.demandes.at(-2).options.body), { active: true });
  const bouton = page.element('dates').children[0].children[2].children[0];
  await bouton.handlers.click();
  assert.equal(page.demandes.at(-2).options.method, 'PUT');
  assert.deepEqual(JSON.parse(page.demandes.at(-2).options.body), { active: false });
  assert.equal(page.element('dates').children[0].children[1].textContent, 'Désactivée');
});

test('Le responsable enregistre la fermeture sur la seule agence sélectionnée', async () => {
  const page = await ouvrir('RESPONSABLE');
  assert.equal(page.element('choix-agence').hidden, false);
  page.element('agence').value = '9';
  await page.element('agence').handlers.change();
  await page.enregistrer();
  assert.equal(page.demandes.at(-2).url, `/api/responsable/branches/9/closures/${date}`);
  assert.equal(page.demandes.some(demande => demande.url.startsWith('/api/admin/')), false);
});
