const DawriHeatmap = (() => {
  function afficher(tableau, periode, carte, langue = Dawri.langue) {
    const locale = langue === 'ar' ? 'ar-MA' : 'fr-MA';
    const date = new Intl.DateTimeFormat(locale, { dateStyle: 'medium', timeZone: 'UTC' });
    const jour = new Intl.DateTimeFormat(locale, { weekday: 'short', timeZone: 'UTC' });
    const nombre = new Intl.NumberFormat(locale, { maximumFractionDigits: 1 });
    tableau.replaceChildren();
    tableau.hidden = !carte?.firstDate;
    if (tableau.hidden) {
      periode.textContent = Dawri.t('stats.vide', {}, langue);
      return;
    }
    periode.textContent = Dawri.t('stats.periode', { debut: date.format(new Date(carte.firstDate)),
      fin: date.format(new Date(carte.lastDate)) }, langue);

    const maximum = Math.max(1, ...carte.weekdays.flatMap(ligne => ligne.averageByHour));
    const entete = tableau.createTHead().insertRow();
    const corps = tableau.createTBody();
    entete.append(titre(Dawri.t('stats.jour', {}, langue), 'col'));
    for (let h = 0; h < 24; h++) entete.append(titre(`${String(h).padStart(2, '0')}:00`, 'col'));
    for (const ligne of carte.weekdays) {
      const tr = corps.insertRow();
      tr.append(titre(jour.format(new Date(Date.UTC(2024, 0, ligne.weekday))), 'row'));
      for (let h = 0; h < 24; h++) {
        const cellule = tr.insertCell();
        const valeur = ligne.averageByHour[h];
        cellule.textContent = valeur == null ? '—' : nombre.format(valeur);
        if (valeur) cellule.style.setProperty('--intensite', `${10 + 32 * valeur / maximum}%`);
      }
    }
  }

  function titre(texte, scope) {
    const th = document.createElement('th');
    th.textContent = texte;
    th.scope = scope;
    return th;
  }

  return { afficher };
})();
