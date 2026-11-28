/*
 * Dawri — code commun aux pages du citoyen : langue (FR / AR), teintes des services,
 * libellés d'attente, appels à l'API, mémoire du ticket sur le téléphone.
 */
const Dawri = (() => {

  // ---------------- Traductions ----------------
  const TEXTES = {
    fr: {
      'langue.autre': 'عربي',
      'langue.nom': 'Afficher en arabe',
      'stats.affluence': 'Affluence habituelle',
      'stats.tous-services': 'Tous les services',
      'stats.jour': 'Jour',
      'stats.periode': 'Moyenne de tickets par heure, du {debut} au {fin} (heure du Maroc).',
      'stats.vide': 'L’historique de fréquentation est encore vide.',
      'stats.chargement': 'Chargement de l’affluence…',
      'stats.erreur': 'Impossible de charger l’affluence. Réessayez dans un instant.',
      'rdv.titre': 'Prendre rendez-vous',
      'rdv.mon': 'Mon rendez-vous',
      'rdv.service': 'Service',
      'rdv.date': 'Date',
      'rdv.creneau': 'Créneau disponible',
      'rdv.choisir': 'Choisissez un créneau',
      'rdv.vide': 'Aucun créneau disponible pour cette date.',
      'rdv.reserver': 'Réserver',
      'rdv.regles': 'Heure du Maroc. Annulation jusqu’à une heure avant. Présentez ce lien à l’agent entre 15 minutes avant et 15 minutes après le rendez-vous.',
      'rdv.conserver': 'Conservez ce lien pour consulter, annuler et présenter votre rendez-vous.',
      'rdv.lien': 'Lien du rendez-vous',
      'rdv.annuler': 'Annuler le rendez-vous',
      'rdv.confirmer': 'Annuler ce rendez-vous ?',
      'rdv.nouveau': 'Prendre un autre rendez-vous',
      'rdv.ticket': 'Voir mon ticket',
      'rdv.BOOKED': 'Rendez-vous confirmé',
      'rdv.CANCELLED': 'Rendez-vous annulé',
      'rdv.CHECKED_IN': 'Arrivée enregistrée, votre ticket est prêt',
      'rdv.NO_SHOW': 'Absent : délai de 15 minutes dépassé',
      'rdv.telephone.invalide': 'Téléphone invalide : saisissez 10 chiffres commençant par 05, 06 ou 07.',
      'rdv.erreur': 'Cette opération est impossible. Actualisez les créneaux ou vérifiez votre rendez-vous.',
      'rdv.erreur.400': 'Vérifiez les informations saisies.',
      'rdv.erreur.404': 'Agence, service ou rendez-vous introuvable.',
      'rdv.erreur.409': 'Créneau indisponible ou délai dépassé. Actualisez les créneaux ou vérifiez votre rendez-vous.',
      'accueil.titre.page': 'Dawri — prendre un ticket',
      'ticket.titre.page': 'Dawri — votre ticket',
      'agence.ouverte': 'Ouverte jusqu\'à {h}',
      'agence.fermee': 'Fermée · ouvre à {h}',
      'agence.fermee.jour': 'Fermée aujourd’hui',
      'agence.fermee.date': 'L’agence est fermée à cette date.',
      'agence.surplace': 'Sur place (QR code)',
      'services.titre': 'Choisissez votre service',
      'services.attente': 'en attente',
      'services.personne': 'personne en attente',
      'services.personnes': 'personnes en attente',
      'services.guichets': '{n} guichets ouverts',
      'services.guichet': '1 guichet ouvert',
      'services.aucun': 'Aucun guichet ouvert',
      'journee.titre': 'Aujourd\'hui à l\'agence',
      'journee.resume': 'Les tickets sont appelés de {a} à {b}, heure du Maroc.',
      'journee.legende.ouvert': 'Heures d\'ouverture',
      'journee.maintenant': 'Maintenant, {h}',
      'form.titre': 'Votre ticket',
      'form.choisir': 'Choisissez un service dans la liste',
      'form.choisir.tel': 'Choisissez un service ci-dessus',
      'form.prioritaire': 'Je suis prioritaire',
      'form.prioritaire.aide': 'Personne âgée, femme enceinte, personne en situation de handicap',
      'form.tel': 'Téléphone (facultatif)',
      'form.tel.aide': '10 chiffres, par exemple 0612345678',
      'form.bouton': 'Prendre mon ticket',
      'form.envoi': 'Un instant…',
      'mon.ticket': 'Votre ticket',
      'mon.voir': 'Voir',
      'pied.direct': 'Mis à jour en direct',
      'pied.coupe': 'Reconnexion…',
      'attente.moins5': 'moins de 5 min',
      'attente.fourchette': 'environ {a} à {b} min',
      'attente.ferme': 'Service momentanément fermé',
      'ticket.position': 'Position',
      'ticket.devant': 'personnes devant vous',
      'ticket.devant1': 'personne devant vous',
      'ticket.devant0': 'vous êtes le prochain',
      'ticket.attente': 'Attente estimée',
      'ticket.file': 'Votre place dans la file',
      'ticket.vous': 'Vous',
      'ticket.prioritaire': 'Prioritaire',
      'ticket.appel.titre': 'C\'est votre tour',
      'ticket.appel.guichet': 'Présentez-vous au guichet',
      'ticket.servi.titre': 'Passage terminé',
      'ticket.servi.texte': 'Merci de votre visite.',
      'note.titre': 'Notez le service de 1 à 5',
      'note.choisir': 'Choisissez une note',
      'note.envoyer': 'Envoyer ma note',
      'note.enregistree': 'Merci. Votre note de {n}/5 est enregistrée.',
      'note.indisponible': 'Ce ticket ne peut plus être noté.',
      'note.erreur': 'La note n’a pas pu être envoyée. Réessayez.',
      'ticket.absent.titre': 'Vous n\'étiez pas là à l\'appel',
      'ticket.absent.texte': 'Votre ticket a été clôturé. Vous pouvez en reprendre un.',
      'ticket.annule.titre': 'Ticket annulé',
      'ticket.annule.texte': 'Votre place a été libérée.',
      'ticket.expire.titre': 'Ticket expiré',
      'ticket.expire.texte': 'L\'agence a fermé avant votre passage. Vous pouvez reprendre un ticket.',
      'ticket.nouveau': 'Prendre un nouveau ticket',
      'ticket.details': 'Détails',
      'ticket.agence': 'Agence',
      'ticket.service': 'Service',
      'ticket.pris': 'Pris à',
      'ticket.priorite': 'Priorité',
      'ticket.normal': 'Normale',
      'ticket.annuler': 'Annuler mon ticket',
      'push.activer': 'Activer les notifications',
      'push.actif': 'Notifications activées pour ce ticket.',
      'push.refuse': 'Autorisez les notifications dans les paramètres du navigateur.',
      'push.erreur': 'Impossible d’activer les notifications. Réessayez dans un instant.',
      'ticket.annuler.confirm': 'Annuler le ticket {n} ? Vous perdrez votre place.',
      'ticket.introuvable': 'Ce ticket est introuvable. Vérifiez le lien ou prenez un nouveau ticket.',
      'appel.titre.onglet': 'À vous : guichet {g}',
      'erreur.reseau': 'Le serveur ne répond pas. Réessayez dans un instant.'
    },
    ar: {
      'stats.affluence': 'الازدحام المعتاد',
      'stats.tous-services': 'جميع الخدمات',
      'stats.jour': 'اليوم',
      'stats.periode': 'متوسط عدد التذاكر في الساعة، من {debut} إلى {fin} (بتوقيت المغرب).',
      'stats.vide': 'لا تتوفر بيانات سابقة عن الازدحام بعد.',
      'stats.chargement': 'جارٍ تحميل بيانات الازدحام…',
      'stats.erreur': 'تعذر تحميل بيانات الازدحام. حاول مرة أخرى بعد قليل.',
      'langue.autre': 'FR',
      'langue.nom': 'Afficher en français',
      'rdv.titre': 'حجز موعد',
      'rdv.mon': 'موعدي',
      'rdv.service': 'الخدمة',
      'rdv.date': 'التاريخ',
      'rdv.creneau': 'الوقت المتاح',
      'rdv.choisir': 'اختر وقتاً',
      'rdv.vide': 'لا توجد أوقات متاحة في هذا التاريخ.',
      'rdv.reserver': 'حجز',
      'rdv.regles': 'بتوقيت المغرب. يمكن الإلغاء حتى ساعة قبل الموعد. قدم هذا الرابط للموظف من 15 دقيقة قبل الموعد إلى 15 دقيقة بعده.',
      'rdv.conserver': 'احتفظ بهذا الرابط للاطلاع على موعدك أو إلغائه أو تقديمه للموظف.',
      'rdv.lien': 'رابط الموعد',
      'rdv.annuler': 'إلغاء الموعد',
      'rdv.confirmer': 'هل تريد إلغاء هذا الموعد؟',
      'rdv.nouveau': 'حجز موعد آخر',
      'rdv.ticket': 'عرض تذكرتي',
      'rdv.BOOKED': 'تم تأكيد الموعد',
      'rdv.CANCELLED': 'تم إلغاء الموعد',
      'rdv.CHECKED_IN': 'تم تسجيل الوصول، تذكرتك جاهزة',
      'rdv.NO_SHOW': 'غائب: تجاوزت مهلة 15 دقيقة',
      'rdv.telephone.invalide': 'رقم الهاتف غير صالح. أدخل 10 أرقام تبدأ بـ 05 أو 06 أو 07.',
      'rdv.erreur': 'تعذر تنفيذ العملية. حدّث الأوقات المتاحة أو تحقق من موعدك.',
      'rdv.erreur.400': 'تحقق من المعلومات المدخلة.',
      'rdv.erreur.404': 'الوكالة أو الخدمة أو الموعد غير موجود.',
      'rdv.erreur.409': 'الوقت غير متاح أو انتهت المهلة. حدّث الأوقات المتاحة أو تحقق من موعدك.',
      'accueil.titre.page': 'دوري — أخذ تذكرة',
      'ticket.titre.page': 'دوري — تذكرتك',
      'agence.ouverte': 'مفتوحة حتى {h}',
      'agence.fermee': 'مغلقة · تفتح على {h}',
      'agence.fermee.jour': 'مغلقة اليوم',
      'agence.fermee.date': 'الوكالة مغلقة في هذا التاريخ.',
      'agence.surplace': 'في عين المكان (رمز QR)',
      'services.titre': 'اختر خدمتك',
      'services.attente': 'في الانتظار',
      'services.personne': 'شخص في الانتظار',
      'services.personnes': 'أشخاص في الانتظار',
      'services.guichets': '{n} شبابيك مفتوحة',
      'services.guichet': 'شباك واحد مفتوح',
      'services.aucun': 'لا يوجد شباك مفتوح',
      'journee.titre': 'اليوم في الوكالة',
      'journee.resume': 'تتم المناداة على التذاكر من {a} إلى {b} بتوقيت المغرب.',
      'journee.legende.ouvert': 'ساعات العمل',
      'journee.maintenant': 'الآن، {h}',
      'form.titre': 'تذكرتك',
      'form.choisir': 'اختر خدمة',
      'form.choisir.tel': 'اختر خدمة أعلاه',
      'form.prioritaire': 'لدي أولوية',
      'form.prioritaire.aide': 'شخص مسن، امرأة حامل، شخص في وضعية إعاقة',
      'form.tel': 'الهاتف (اختياري)',
      'form.tel.aide': '10 أرقام، مثلا 0612345678',
      'form.bouton': 'خذ تذكرتي',
      'form.envoi': 'لحظة…',
      'mon.ticket': 'تذكرتك',
      'mon.voir': 'عرض',
      'pied.direct': 'تحديث مباشر',
      'pied.coupe': 'إعادة الاتصال…',
      'attente.moins5': 'أقل من 5 دقائق',
      'attente.fourchette': 'حوالي {a} إلى {b} دقيقة',
      'attente.ferme': 'الخدمة مغلقة مؤقتًا',
      'ticket.position': 'الترتيب',
      'ticket.devant': 'أشخاص قبلك',
      'ticket.devant1': 'شخص واحد قبلك',
      'ticket.devant0': 'أنت التالي',
      'ticket.attente': 'مدة الانتظار المتوقعة',
      'ticket.file': 'مكانك في الطابور',
      'ticket.vous': 'أنت',
      'ticket.prioritaire': 'أولوية',
      'ticket.appel.titre': 'حان دورك',
      'ticket.appel.guichet': 'توجه إلى الشباك',
      'ticket.servi.titre': 'انتهت معاملتك',
      'ticket.servi.texte': 'شكرا على زيارتك.',
      'note.titre': 'قيّم الخدمة من 1 إلى 5',
      'note.choisir': 'اختر التقييم',
      'note.envoyer': 'إرسال التقييم',
      'note.enregistree': 'شكرًا، تم تسجيل تقييمك {n} من 5.',
      'note.indisponible': 'لم يعد من الممكن تقييم هذه التذكرة.',
      'note.erreur': 'تعذر إرسال التقييم. حاول مرة أخرى.',
      'ticket.absent.titre': 'لم تكن حاضرا عند المناداة',
      'ticket.absent.texte': 'تم إغلاق تذكرتك. يمكنك أخذ تذكرة جديدة.',
      'ticket.annule.titre': 'تم إلغاء التذكرة',
      'ticket.annule.texte': 'تم تحرير مكانك.',
      'ticket.expire.titre': 'انتهت صلاحية التذكرة',
      'ticket.expire.texte': 'أغلقت الوكالة قبل دورك. يمكنك أخذ تذكرة جديدة.',
      'ticket.nouveau': 'خذ تذكرة جديدة',
      'ticket.details': 'التفاصيل',
      'ticket.agence': 'الوكالة',
      'ticket.service': 'الخدمة',
      'ticket.pris': 'وقت الأخذ',
      'ticket.priorite': 'الأولوية',
      'ticket.normal': 'عادية',
      'ticket.annuler': 'إلغاء تذكرتي',
      'ticket.annuler.confirm': 'إلغاء التذكرة {n}؟ ستفقد مكانك.',
      'ticket.introuvable': 'هذه التذكرة غير موجودة. تحقق من الرابط أو خذ تذكرة جديدة.',
      'push.activer': 'تفعيل الإشعارات',
      'push.actif': 'تم تفعيل الإشعارات لهذه التذكرة.',
      'push.refuse': 'اسمح بالإشعارات في إعدادات المتصفح.',
      'push.erreur': 'تعذر تفعيل الإشعارات. حاول مرة أخرى بعد قليل.',
      'appel.titre.onglet': 'دورك: الشباك {g}',
      'erreur.reseau': 'الخادم لا يستجيب. حاول بعد لحظة.'
    }
  };

  /** Noms des services de démonstration en arabe ; les autres restent dans leur langue d'origine. */
  const NOMS_AR = {
    'Carte nationale': 'البطاقة الوطنية',
    'Passeport': 'جواز السفر',
    'Annexe Maârif': 'ملحقة المعاريف',
    'Préfecture de Casablanca': 'عمالة الدار البيضاء'
  };

  let langue = lire('dawri.langue') || 'fr';

  function lire(cle) { try { return localStorage.getItem(cle); } catch { return null; } }
  function ecrire(cle, valeur) { try { localStorage.setItem(cle, valeur); } catch { /* navigation privée */ } }
  function effacer(cle) { try { localStorage.removeItem(cle); } catch { /* rien */ } }

  function t(cle, vars = {}, langueTexte = langue) {
    const texte = TEXTES[langueTexte]?.[cle] || TEXTES.fr[cle] || cle;
    return texte.replace(/\{(\w+)\}/g, (_, v) => vars[v] ?? '');
  }

  function nom(texte) { return langue === 'ar' && NOMS_AR[texte] ? NOMS_AR[texte] : texte; }

  function appliquerLangue() {
    document.documentElement.lang = langue;
    document.documentElement.dir = langue === 'ar' ? 'rtl' : 'ltr';
    document.querySelectorAll('[data-i18n]').forEach(el => { el.textContent = t(el.dataset.i18n); });
    const bouton = document.querySelector('.langue');
    if (bouton) {
      bouton.textContent = t('langue.autre');
      bouton.setAttribute('aria-label', t('langue.nom'));
      bouton.lang = langue === 'ar' ? 'fr' : 'ar';
    }
  }

  function changerLangue(callback) {
    langue = langue === 'fr' ? 'ar' : 'fr';
    ecrire('dawri.langue', langue);
    appliquerLangue();
    if (callback) callback();
  }

  // ---------------- Teintes des services ----------------
  // Chaque service garde sa couleur partout : une teinte pâle et l'encre foncée de la même couleur.
  const TEINTES = [
    { bg: '#dcf1ff', ink: '#0a3a80', mark: '#1d5fd6' },  // cobalt
    { bg: '#d6f1ee', ink: '#0b4a46', mark: '#1f7f78' },  // sarcelle
    { bg: '#fdebd2', ink: '#6b3404', mark: '#b45309' },  // ambre
    { bg: '#e0f2e4', ink: '#14532d', mark: '#2f7a45' }   // vert
  ];
  function teinte(prefixe) {
    const i = Math.max(0, (prefixe || 'A').toUpperCase().charCodeAt(0) - 65) % TEINTES.length;
    return TEINTES[i];
  }
  function appliquerTeinte(el, prefixe) {
    const c = teinte(prefixe);
    el.style.setProperty('--tint-bg', c.bg);
    el.style.setProperty('--tint-ink', c.ink);
    el.style.setProperty('--tint-mark', c.mark);
  }

  // ---------------- Attente ----------------
  /** Même règle que le serveur (WaitTimeServiceImpl.libelle), mais dans la langue choisie. */
  function libelleAttente(secondes) {
    if (secondes === null || secondes === undefined) return t('attente.ferme');
    const minutes = Math.floor(secondes / 60);
    if (minutes < 5) return t('attente.moins5');
    const bas = Math.floor(minutes / 5) * 5;
    return t('attente.fourchette', { a: bas, b: bas + 5 });
  }

  function heure(iso) {
    if (!iso) return '—';
    return new Date(iso).toLocaleTimeString(langue === 'ar' ? 'ar-MA' : 'fr-FR',
      { hour: '2-digit', minute: '2-digit', numberingSystem: 'latn' });
  }
  function hhmm(texte) { return texte ? texte.slice(0, 5) : '—'; }

  // ---------------- API ----------------
  async function api(url, options = {}) {
    let reponse;
    try {
      reponse = await fetch(url, {
        ...options,
        headers: { 'Content-Type': 'application/json', ...(options.headers || {}) }
      });
    } catch {
      throw { status: 0, message: t('erreur.reseau') };
    }
    const corps = await reponse.json().catch(() => ({}));
    if (!reponse.ok) throw { status: reponse.status, message: corps.message, champs: corps.fieldErrors, code: corps.code };
    return corps;
  }

  // ---------------- Temps réel ----------------
  function connecter(surConnexion, surEtat, connectHeaders = {}) {
    const client = new StompJs.Client({
      brokerURL: `${location.protocol === 'https:' ? 'wss' : 'ws'}://${location.host}/ws`,
      connectHeaders,
      reconnectDelay: 3000,
      onConnect: () => { surEtat(true); surConnexion(client); },
      onWebSocketClose: () => surEtat(false)
    });
    client.activate();
    return client;
  }

  // ---------------- Ticket mémorisé sur le téléphone ----------------
  const memoire = {
    lire() { try { return JSON.parse(lire('dawri.ticket')); } catch { return null; } },
    ecrire(ticket) { ecrire('dawri.ticket', JSON.stringify({ token: ticket.accessToken, number: ticket.number })); },
    effacer() { effacer('dawri.ticket'); }
  };

  return {
    t, nom, get langue() { return langue; }, appliquerLangue, changerLangue,
    teinte, appliquerTeinte, libelleAttente, heure, hhmm, api, connecter, memoire
  };
})();
