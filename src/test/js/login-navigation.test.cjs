const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const assert = require('node:assert/strict');
const test = require('node:test');

const html = fs.readFileSync(path.resolve(__dirname, '../../main/resources/static/login.html'), 'utf8');
const script = [...html.matchAll(/<script\b[^>]*>([\s\S]*?)<\/script>/g)]
  .map(match => match[1]).find(source => source.trim());

async function connexion(role, search, sessionExistante) {
  const elements = new Map();
  function element(id) {
    if (!elements.has(id)) {
      elements.set(id, {
        value: '', hidden: false, href: id === 'espace-agent' ? 'agent.html' : '',
        handlers: {},
        addEventListener(type, handler) { this.handlers[type] = handler; },
        reset() {},
        querySelector() { return this; },
        getAttribute(name) { return this[name]; }
      });
    }
    return elements.get(id);
  }

  let destination;
  let jeton;
  const compte = { role, email: 'personnel@dawri.test' };
  vm.runInNewContext(script, {
    document: { getElementById: element }, URLSearchParams,
    location: { search, replace(url) { destination = url; } },
    Dawri: { api: async () => ({ token: 'session-test', user: compte }) },
    DawriPersonnel: {
      memoriser(valeur) { jeton = valeur; }, jeton: () => sessionExistante,
      api: async () => compte, deconnecter() {}
    }
  });

  if (sessionExistante) {
    await new Promise(resolve => setImmediate(resolve));
  } else {
    await element('connexion').handlers.submit({ preventDefault() {}, currentTarget: element('connexion') });
    assert.equal(jeton, 'session-test');
  }
  return destination;
}

test("Un administrateur rejoint l'administration après connexion", async () => {
  assert.equal(await connexion('ADMINISTRATEUR', '', false), 'admin.html');
});

test("Un agent rejoint l'espace agent après connexion", async () => {
  assert.equal(await connexion('AGENT', '', false), 'agent.html');
});

test("L'agence choisie est conservée pour l'agent", async () => {
  assert.equal(await connexion('AGENT', '?agence=3', false), 'agent.html?agence=3');
});

test('Le responsable rejoint le journal des actions', async () => {
  assert.equal(await connexion('RESPONSABLE', '', false), 'journal.html');
});

test('Mon compte reste accessible après connexion', async () => {
  assert.equal(await connexion('ADMINISTRATEUR', '', true), undefined);
});
