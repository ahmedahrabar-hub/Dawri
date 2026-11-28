self.addEventListener('push', evenement => {
  if (!evenement.data) return;
  let message;
  try { message = evenement.data.json(); } catch { return; }
  if (!message || typeof message.ticket !== 'string' || !/^[A-Za-z0-9_-]{43}$/.test(message.ticket)) return;
  evenement.waitUntil(self.registration.showNotification(message.title, {
    body: message.body,
    lang: message.lang,
    dir: message.lang === 'ar' ? 'rtl' : 'ltr',
    tag: message.tag,
    data: { ticket: message.ticket }
  }));
});

self.addEventListener('notificationclick', evenement => {
  evenement.notification.close();
  const ticket = evenement.notification.data?.ticket;
  if (typeof ticket !== 'string' || !/^[A-Za-z0-9_-]{43}$/.test(ticket)) return;
  const url = new URL(`/ticket.html?t=${ticket}`, self.location.origin).href;
  evenement.waitUntil(self.clients.matchAll({ type: 'window', includeUncontrolled: true }).then(fenetres => {
    const existante = fenetres.find(fenetre => fenetre.url === url);
    return existante ? existante.focus() : self.clients.openWindow(url);
  }));
});
