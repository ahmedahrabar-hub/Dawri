const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const assert = require('node:assert/strict');
const test = require('node:test');

const dossier = path.resolve(__dirname, '../../main/resources/static');
const script = fs.readFileSync(path.join(dossier, 'js/ticket-rating.js'), 'utf8');
const commun = fs.readFileSync(path.join(dossier, 'js/commun.js'), 'utf8');
const servi = { status: 'SERVED', rating: null };

function ouvrir(api) {
  const elements = new Map();
  const demandes = [];
  function element(id) {
    if (!elements.has(id)) elements.set(id, {
      value: '', hidden: true, handlers: {},
      addEventListener(nom, callback) { this.handlers[nom] = callback; },
      setAttribute() {}
    });
    return elements.get(id);
  }
  const page = vm.runInNewContext(`${script}\nconst page = DawriNotation.creer('mon-jeton', ticket => page.afficher(ticket));\npage`, {
    document: { getElementById: element },
    Dawri: {
      t: (cle, vars) => vars ? `${cle}:${vars.n}` : cle,
      async api(url, options) { demandes.push({ url, options }); return api(url, options); }
    }
  });
  return { element, page, demandes, soumettre: () => element('form-note').handlers.submit({ preventDefault() {} }) };
}

test('Seul le ticket servi sans note propose la notation', async () => {
  const { element, page, demandes, soumettre } = ouvrir(() => null);
  for (const status of ['WAITING', 'CALLED', 'CANCELLED', 'NO_SHOW', 'EXPIRED']) {
    page.afficher({ status, rating: null });
    assert.equal(element('notation').hidden, true);
    element('note').value = '5';
    await soumettre();
  }
  assert.equal(demandes.length, 0);
  page.afficher(servi);
  assert.equal(element('notation').hidden, false);
  assert.equal(element('form-note').hidden, false);
  page.afficher({ ...servi, rating: 4 });
  assert.equal(element('form-note').hidden, true);
  assert.equal(element('etat-note').textContent, 'note.enregistree:4');
});

test('Le formulaire envoie une seule note entière et affiche la confirmation', async () => {
  let terminer;
  const attente = new Promise(resolve => { terminer = resolve; });
  const { element, page, demandes, soumettre } = ouvrir(() => attente);
  page.afficher(servi);
  element('note').value = '4.5';
  await soumettre();
  assert.equal(demandes.length, 0);

  element('note').value = '4';
  const envoi = soumettre();
  assert.equal(element('envoyer-note').disabled, true);
  await soumettre();
  assert.equal(demandes.length, 1);
  assert.equal(demandes[0].url, '/api/tickets/mon-jeton/rating');
  assert.equal(demandes[0].options.method, 'POST');
  assert.deepEqual(JSON.parse(demandes[0].options.body), { rating: 4 });
  terminer({ ...servi, rating: 4 });
  await envoi;
  assert.equal(element('form-note').hidden, true);
  assert.equal(element('etat-note').hidden, false);
  assert.equal(element('etat-note').textContent, 'note.enregistree:4');
});

test('Après un conflit, la page retrouve la première note enregistrée', async () => {
  const { element, page, demandes, soumettre } = ouvrir((_url, options) => {
    if (options?.method === 'POST') throw { status: 409 };
    return { ...servi, rating: 2 };
  });
  page.afficher(servi);
  element('note').value = '5';
  await soumettre();
  assert.deepEqual(demandes.map(d => d.url), ['/api/tickets/mon-jeton/rating', '/api/tickets/mon-jeton']);
  assert.equal(element('etat-note').textContent, 'note.enregistree:2');
});

test('Les libellés de notation sont traduits en français et en arabe', () => {
  const textes = vm.runInNewContext(`${commun}\n['fr', 'ar'].map(langue => Dawri.t('note.enregistree', { n: 5 }, langue))`, {
    localStorage: { getItem: () => null }
  });
  assert.match(textes[0], /note de 5\/5/);
  assert.match(textes[1], /تم تسجيل تقييمك 5 من 5/);
});
