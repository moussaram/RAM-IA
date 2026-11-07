(() => {
  const menu = document.querySelector('.menu-toggle');
  const nav = document.querySelector('.primary-nav');
  const toast = document.querySelector('.toast');
  let timeout;
  const notify = message => {
    toast.textContent = message;
    toast.classList.add('visible');
    clearTimeout(timeout);
    timeout = setTimeout(() => toast.classList.remove('visible'), 4000);
  };
  menu.addEventListener('click', () => {
    const open = menu.getAttribute('aria-expanded') !== 'true';
    menu.setAttribute('aria-expanded', String(open));
    menu.setAttribute('aria-label', open ? 'Fermer le menu' : 'Ouvrir le menu');
    nav.classList.toggle('open', open);
  });
  nav.querySelectorAll('a').forEach(a => a.addEventListener('click', () => {
    nav.classList.remove('open'); menu.setAttribute('aria-expanded', 'false');
  }));
  document.querySelector('.glass').addEventListener('click', event => {
    event.preventDefault();
    notify('La vidéo de présentation sera ajoutée prochainement.');
  });
  document.querySelector('#newsletter').addEventListener('submit', async event => {
    event.preventDefault();
    const form = event.currentTarget;
    if (!form.reportValidity()) return;
    const feedback = form.querySelector('.feedback');
    const button = form.querySelector('button[type="submit"]');
    feedback.textContent = 'Envoi en cours…';
    feedback.classList.remove('error');
    button.disabled = true;
    try {
      const apiBase = (window.RAMIA_SITE_CONFIG?.apiBaseUrl || '/api').replace(/\/$/, '');
      const response = await fetch(`${apiBase}/newsletter/subscribe`, {
        method: 'POST', headers: {'Content-Type': 'application/json'},
        body: JSON.stringify({email: form.elements.email.value.trim(), consent: form.elements.consent.checked, website: form.elements.website.value})
      });
      const data = await response.json().catch(() => ({}));
      if (!response.ok) throw new Error(data.detail || 'Le service newsletter est momentanément indisponible.');
      feedback.textContent = data.status === 'already_subscribed' ? 'Cette adresse est déjà inscrite.' : 'Un e-mail vous a été envoyé. Confirmez votre inscription pour la finaliser.';
      form.reset();
    } catch (error) {
      feedback.textContent = error.message || 'Impossible de joindre le serveur. Réessayez plus tard.';
      feedback.classList.add('error');
    } finally { button.disabled = false; }
  });
})();
