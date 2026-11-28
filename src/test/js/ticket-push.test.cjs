const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const assert = require('node:assert/strict');
const test = require('node:test');

const base = path.resolve(__dirname, '../../main/resources/static');
const script = fs.readFileSync(path.join(base, 'js/ticket-push.js'), 'utf8');
const worker = fs.readFileSync(path.join(base, 'sw.js'), 'utf8');
const jeton = 'a'.repeat(43);
const endpoint = 'https://fcm.googleapis.com/push';

async function ouvrir({ actif = true, permission = 'granted' } = {}) {
  const demandes = [];
  const actions = [];
  const cible = {
    bouton: { hidden: true, addEventListener(_nom, handler) { this.click = handler; } },
    retour: { hidden: true }
  };
  const navigateur = {
    getSubscription: async () => null,
    subscribe: async options => {
      assert.equal(options.userVisibleOnly, true);
      assert.equal(options.applicationServerKey.length, 65);
      actions.push('abonnement');
      return { toJSON: () => ({ endpoint, keys: { auth: 'auth', p256dh: 'cle' } }) };
    }
  };
  const page = vm.runInNewContext(`${script}\nDawriPush.creer('${jeton}', cible.bouton, cible.retour)`, {
    cible, atob,
    window: { isSecureContext: true, PushManager: {}, Notification: {} },
    Notification: { async requestPermission() { actions.push('permission'); return permission; } },
    navigator: { serviceWorker: {
      async register(url) { actions.push(url); },
      ready: Promise.resolve({ pushManager: navigateur })
    } },
    Dawri: {
      langue: 'ar', t: cle => cle,
      async api(url, options) {
        demandes.push({ url, options });
        return { enabled: actif, publicKey: Buffer.alloc(65).toString('base64url') };
      }
    }
  });
  page.afficher(true);
  await new Promise(resolve => setImmediate(resolve));
  return { ...cible, page, demandes, actions };
}

test('Le clic demande la permission avant de transmettre l’abonnement du ticket', async () => {
  const { bouton, retour, demandes, actions, page } = await ouvrir();
  assert.equal(bouton.hidden, false);
  assert.deepEqual(actions, []);
  await bouton.click();
  assert.deepEqual(actions, ['permission', '/sw.js', 'abonnement']);
  assert.equal(demandes[1].url, `/api/tickets/${jeton}/push-subscription`);
  assert.equal(demandes[1].options.method, 'PUT');
  assert.deepEqual(JSON.parse(demandes[1].options.body), { endpoint, p256dh: 'cle', auth: 'auth', language: 'ar' });
  assert.equal(retour.textContent, 'push.actif');
  page.afficher(false);
  assert.equal(retour.hidden, true);
});

test('Une permission refusée ou une configuration désactivée empêche l’abonnement', async () => {
  const refuse = await ouvrir({ permission: 'denied' });
  await refuse.bouton.click();
  assert.deepEqual(refuse.actions, ['permission']);
  assert.equal(refuse.demandes.length, 1);
  assert.equal(refuse.retour.textContent, 'push.refuse');

  const desactive = await ouvrir({ actif: false });
  assert.equal(desactive.bouton.hidden, true);
  await desactive.bouton.click();
  assert.deepEqual(desactive.actions, []);
});

test('Le service worker affiche une notification arabe et ouvre le bon ticket', async () => {
  const handlers = {};
  const actions = [];
  const self = {
    location: { origin: 'https://dawri.test' },
    addEventListener(nom, handler) { handlers[nom] = handler; },
    registration: { async showNotification(titre, options) { actions.push({ titre, options }); } },
    clients: { async matchAll() { return []; }, async openWindow(url) { actions.push(url); } }
  };
  vm.runInNewContext(worker, { self, URL });
  let traitement;
  const event = { waitUntil(promise) { traitement = promise; } };
  handlers.push({ ...event, data: { json: () => ({ ticket: jeton, tag: 'dawri-1', lang: 'ar', title: 'دورك يقترب' }) } });
  await traitement;
  assert.equal(actions[0].options.dir, 'rtl');
  assert.equal(actions[0].options.tag, 'dawri-1');
  handlers.notificationclick({ ...event, notification: { close() {}, data: actions[0].options.data } });
  await traitement;
  assert.equal(actions[1], `https://dawri.test/ticket.html?t=${jeton}`);
});
