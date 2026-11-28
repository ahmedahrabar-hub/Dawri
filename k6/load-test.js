/*
 * Dawri — test de charge (étape 13).
 *
 * Scénario : une matinée chargée, compressée en 3 minutes.
 *  - environ 500 citoyens prennent un ticket (arrivées réparties, avec un pic), puis consultent leur position ;
 *  - 20 agents, un par guichet, appellent et servent en continu.
 *
 * 1. Lancer l'application avec le profil « charge » (base dawri_charge, 20 guichets ouverts) :
 *        mvnw spring-boot:run -Dspring-boot.run.profiles=charge
 * 2. Créer 20 agents affectés à des guichets distincts et un responsable via l'administration.
 *    Le script PowerShell k6/preparer-charge.ps1 configure K6_AGENT_TOKENS et K6_RESPONSABLE_TOKEN.
 * 3. Lancer le test :
 *        k6 run k6/load-test.js
 *
 * Seuils (le test échoue s'ils ne sont pas tenus) : 95 % des prises de ticket et des appels en moins de 500 ms,
 * plus de 99 % de vérifications réussies.
 */
import http from 'k6/http';
import { check, sleep } from 'k6';
import { Counter, Trend } from 'k6/metrics';
import exec from 'k6/execution';

const BASE = __ENV.BASE_URL || 'http://localhost:8080';
const JSON_HEADERS = { 'Content-Type': 'application/json' };
const NB_AGENTS = 20;
const JETONS_AGENTS = (__ENV.K6_AGENT_TOKENS || '').split(',').map(jeton => jeton.trim()).filter(Boolean);
const RESPONSABLE_HEADERS = { Authorization: `Bearer ${__ENV.K6_RESPONSABLE_TOKEN}` };

const ticketsCrees = new Counter('tickets_crees');
const ticketsAppeles = new Counter('tickets_appeles');
const ticketsServis = new Counter('tickets_servis');
const fileVide = new Counter('file_vide');
const dureePrise = new Trend('duree_prise_ticket', true);
const dureeAppel = new Trend('duree_appeler_suivant', true);

export const options = {
  scenarios: {
    citoyens: {
      executor: 'ramping-arrival-rate',
      exec: 'citoyen',
      startRate: 1,
      timeUnit: '1s',
      preAllocatedVUs: 50,
      maxVUs: 200,
      stages: [
        { duration: '30s', target: 2 },   // ouverture
        { duration: '60s', target: 8 },   // pic de la matinée
        { duration: '30s', target: 2 },   // retour au calme : environ 500 tickets au total
      ],
    },
    agents: {
      executor: 'per-vu-iterations',
      exec: 'agent',
      vus: NB_AGENTS,
      iterations: 1,
      maxDuration: '4m',
      startTime: '5s',
    },
  },
  thresholds: {
    duree_prise_ticket: ['p(95)<500'],
    duree_appeler_suivant: ['p(95)<500'],
    checks: ['rate>0.99'],
  },
};

/** Avant le test : l'agence de charge, ses services et ses guichets. */
export function setup() {
  if (JETONS_AGENTS.length !== NB_AGENTS || !__ENV.K6_RESPONSABLE_TOKEN) {
    throw new Error(`Définissez K6_AGENT_TOKENS avec ${NB_AGENTS} jetons séparés par des virgules et K6_RESPONSABLE_TOKEN`);
  }
  for (let id = 1; id <= 10; id++) {
    const r = http.get(`${BASE}/api/branches/${id}`);
    if (r.status === 200 && r.json('name') === 'Agence de charge') {
      const services = r.json('services').map(s => s.id);
      const stats = http.get(`${BASE}/api/stats/live?branchId=${id}`, { headers: RESPONSABLE_HEADERS });
      if (stats.status !== 200) {
        throw new Error(`Accès responsable refusé (${stats.status})`);
      }
      const guichets = http.batch(JETONS_AGENTS.map(jeton => ['GET', `${BASE}/api/agent/counter`, null,
        { headers: { Authorization: `Bearer ${jeton}` } }])).map((reponse, i) => {
        if (reponse.status !== 200 || reponse.json('branchId') !== id || reponse.json('counter.status') !== 'OPEN') {
          throw new Error(`Agent ${i + 1} : un guichet ouvert de l'agence de charge doit lui être affecté`);
        }
        return reponse.json('counter.id');
      });
      if (new Set(guichets).size !== NB_AGENTS) throw new Error('Chaque agent doit avoir un guichet différent');
      return { agenceId: id, services, guichets };
    }
  }
  throw new Error('Agence de charge introuvable : lancez l\'application avec le profil « charge »');
}

/** Un citoyen : prend un ticket, puis regarde sa position deux fois. */
export function citoyen(data) {
  const service = data.services[Math.floor(Math.random() * data.services.length)];
  const prioritaire = Math.random() < 0.1;
  const r = http.post(`${BASE}/api/tickets`,
    JSON.stringify({ serviceTypeId: service, priority: prioritaire ? 'PRIORITAIRE' : 'NORMAL' }),
    { headers: JSON_HEADERS, tags: { name: 'prendre un ticket' } });
  dureePrise.add(r.timings.duration);
  if (!check(r, { 'ticket créé (201)': x => x.status === 201 })) return;
  ticketsCrees.add(1);

  const jeton = r.json('accessToken');
  for (let i = 0; i < 2; i++) {
    sleep(2 + Math.random() * 3);
    const suivi = http.get(`${BASE}/api/tickets/${jeton}`, { tags: { name: 'consulter son ticket' } });
    check(suivi, { 'ticket consulté (200)': x => x.status === 200 });
  }
}

/** Un agent, à son guichet : appeler, servir, recommencer, pendant toute la matinée. */
export function agent(data) {
  // Un guichet différent par agent : l'indice de l'itération dans le scénario (0 à 19), pas __VU,
  // qui est partagé avec les citoyens et donnait parfois le même guichet à deux agents.
  const index = exec.scenario.iterationInTest % data.guichets.length;
  const guichet = data.guichets[index];
  const entetes = { Authorization: `Bearer ${JETONS_AGENTS[index]}` };
  const fin = Date.now() + 200 * 1000;
  while (Date.now() < fin) {
    const appel = http.post(`${BASE}/api/counters/${guichet}/call-next`, null,
      { headers: entetes, tags: { name: 'appeler le suivant' } });
    dureeAppel.add(appel.timings.duration);
    check(appel, { 'appel traité (200, ou 404 si file vide)': x => x.status === 200 || x.status === 404 });
    if (appel.status === 404) {
      fileVide.add(1);
      sleep(1);
      continue;
    }
    if (appel.status !== 200) {
      sleep(1);   // réponse inattendue : on ne boucle pas à vide
      continue;
    }
    ticketsAppeles.add(1);
    sleep(0.3 + Math.random() * 0.7);   // le passage au guichet, très accéléré
    const servi = http.post(`${BASE}/api/tickets/${appel.json('id')}/serve`, null,
      { headers: entetes, tags: { name: 'servir' } });
    if (check(servi, { 'ticket servi (200)': x => x.status === 200 })) ticketsServis.add(1);
  }
}

/** Après le test : les chiffres du serveur, à comparer avec les compteurs de k6. */
export function teardown(data) {
  const reponse = http.get(`${BASE}/api/stats/live?branchId=${data.agenceId}`, { headers: RESPONSABLE_HEADERS });
  if (reponse.status !== 200) throw new Error(`Statistiques indisponibles (${reponse.status})`);
  const stats = reponse.json();
  console.log(`Serveur : ${stats.servedToday} servis, ${stats.waiting} en attente, ${stats.called} appelés, `
    + `attente réelle moyenne ${stats.avgWaitSeconds} s`);
}

export function handleSummary(data) {
  const m = data.metrics;
  const v = (nom, cle) => (m[nom] && m[nom].values[cle] !== undefined ? m[nom].values[cle] : 0);
  const texte = [
    'Dawri — résultats du test de charge',
    `Tickets créés          : ${v('tickets_crees', 'count')}`,
    `Tickets appelés        : ${v('tickets_appeles', 'count')}`,
    `Tickets servis         : ${v('tickets_servis', 'count')}`,
    `Prise de ticket        : médiane ${v('duree_prise_ticket', 'med').toFixed(0)} ms, p95 ${v('duree_prise_ticket', 'p(95)').toFixed(0)} ms`,
    `Appeler le suivant     : médiane ${v('duree_appeler_suivant', 'med').toFixed(0)} ms, p95 ${v('duree_appeler_suivant', 'p(95)').toFixed(0)} ms`,
    `Requêtes HTTP          : ${v('http_reqs', 'count')} (${v('http_reqs', 'rate').toFixed(1)} par seconde)`,
    `Vérifications réussies : ${(v('checks', 'rate') * 100).toFixed(2)} %`,
    '',
  ].join('\n');
  return {
    stdout: texte,
    'k6/resultats/resume.txt': texte,
    'k6/resultats/resume.json': JSON.stringify(data, null, 2),
  };
}
