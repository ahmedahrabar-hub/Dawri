const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const assert = require('node:assert/strict');
const test = require('node:test');

const script = fs.readFileSync(path.resolve(__dirname, '../../main/resources/static/js/journal.js'), 'utf8');
const terminer = () => new Promise(resolve => setImmediate(resolve));

async function ouvrir(role = 'RESPONSABLE') {
  const elements = new Map();
  const demandes = [];
  function element(id) {
    if (!elements.has(id)) elements.set(id, {
      value: '', hidden: false, disabled: false, textContent: '', children: [], handlers: {},
      addEventListener(type, handler) { this.handlers[type] = handler; },
      append(...children) { this.children.push(...children); },
      replaceChildren(...children) { this.children = children; },
      querySelector(selector) { return element(`${id}/${selector}`); },
      elements: { namedItem: nom => element(nom) }
    });
    return elements.get(id);
  }
  vm.runInNewContext(script, {
    URLSearchParams, Date,
    Option: function(text, value) { this.text = text; this.value = value; },
    document: { getElementById: element, createElement: tag => element(`${tag}-${elements.size}`) },
    location: { replace() {} },
    DawriPersonnel: {
      deconnecter() {},
      async api(url) {
        demandes.push(url);
        if (url === '/api/auth/me') return { role };
        if (url.endsWith('/options')) return { branches: [{ id: 1, name: 'Agence' }], users: [{ id: 2, email: 'agent@dawri.test' }], actions: ['APPEL'] };
        return { page: Number(new URLSearchParams(url.split('?')[1]).get('page')), totalPages: 2, totalElements: 26, content: [] };
      }
    }
  });
  await terminer();
  return { element, demandes };
}

test('Le responsable ouvre le journal et ses filtres', async () => {
  const { element, demandes } = await ouvrir();
  assert.equal(element('journal').hidden, false);
  assert.equal(element('administration').hidden, true);
  assert.equal(element('agence').children[0].text, 'Agence');
  assert.equal(demandes.at(-1), '/api/action-logs?page=0');
});

test('Le filtre transmet les identifiants et les dates ISO en repartant à la première page', async () => {
  const { element, demandes } = await ouvrir();
  element('branchId').value = '1';
  element('actorId').value = '2';
  element('action').value = 'APPEL';
  element('from').value = '2026-11-28T09:00';
  element('until').value = '2026-11-28T17:00';
  element('filtres').handlers.submit({ preventDefault() {} });
  await terminer();
  const params = new URLSearchParams(demandes.at(-1).split('?')[1]);
  assert.equal(params.get('branchId'), '1');
  assert.equal(params.get('actorId'), '2');
  assert.equal(params.get('action'), 'APPEL');
  assert.equal(params.get('from'), new Date('2026-11-28T09:00').toISOString());
  assert.equal(params.get('until'), new Date('2026-11-28T17:00').toISOString());
  assert.equal(params.get('page'), '0');
});

test('La pagination demande la page suivante et permet de revenir', async () => {
  const { element, demandes } = await ouvrir();
  assert.equal(element('precedente').disabled, true);
  element('suivante').handlers.click();
  await terminer();
  assert.equal(demandes.at(-1), '/api/action-logs?page=1');
  assert.equal(element('suivante').disabled, true);
  assert.equal(element('precedente').disabled, false);
});

test("L'agent ne charge pas le journal", async () => {
  const { element, demandes } = await ouvrir('AGENT');
  assert.equal(element('erreur').hidden, false);
  assert.deepEqual(demandes, ['/api/auth/me']);
});
