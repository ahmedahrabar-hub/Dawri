const DawriNotation = (() => {
  function creer(jeton, surNote) {
    const $ = id => document.getElementById(id);
    const adresse = `/api/tickets/${encodeURIComponent(jeton)}`;
    let courant;
    let enCours = false;
    let message;

    function afficher(ticket) {
      courant = ticket;
      const servi = ticket?.status === 'SERVED';
      const note = ticket?.rating;
      $('notation').hidden = !servi;
      $('notation').setAttribute('aria-label', Dawri.t('note.titre'));
      $('form-note').hidden = !servi || note != null;
      $('note').disabled = enCours;
      $('envoyer-note').disabled = enCours;
      const retour = $('etat-note');
      retour.hidden = !servi || (note == null && !message);
      retour.textContent = note != null ? Dawri.t('note.enregistree', { n: note }) : message ? Dawri.t(message) : '';
    }

    $('form-note').addEventListener('submit', async e => {
      e.preventDefault();
      const note = Number($('note').value);
      if (enCours || courant?.status !== 'SERVED' || courant.rating != null
          || !Number.isInteger(note) || note < 1 || note > 5) return;
      enCours = true;
      message = null;
      afficher(courant);
      try {
        surNote(await Dawri.api(`${adresse}/rating`, { method: 'POST', body: JSON.stringify({ rating: note }) }));
      } catch (e) {
        message = e.status === 409 ? 'note.indisponible' : 'note.erreur';
        if (e.status === 409) {
          try { surNote(await Dawri.api(adresse)); } catch { /* Le message reste visible. */ }
        }
      } finally {
        enCours = false;
        afficher(courant);
      }
    });

    return { afficher };
  }

  return { creer };
})();
