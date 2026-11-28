const DawriPersonnel = (() => {
  const CLE = 'dawri.jeton-personnel';

  function jeton() {
    try { return sessionStorage.getItem(CLE); } catch { return null; }
  }

  function memoriser(valeur) {
    sessionStorage.setItem(CLE, valeur);
  }

  function deconnecter() {
    try { sessionStorage.removeItem(CLE); } catch { /* navigation privée */ }
  }

  function api(url, options = {}) {
    const valeur = jeton();
    if (!valeur) {
      return Promise.reject({ status: 401, message: 'Connectez-vous avec votre compte du personnel.' });
    }
    return Dawri.api(url, { ...options, headers: { ...options.headers, Authorization: `Bearer ${valeur}` } });
  }

  return { jeton, memoriser, deconnecter, api };
})();
