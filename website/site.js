(() => {
  const button = document.querySelector('.menu-toggle');
  const nav = document.querySelector('.primary-nav');
  if (!button || !nav) return;
  if (!nav.querySelector('[data-ramia-assistant]')) {
    const assistant = document.createElement('a');
    assistant.href = '/assistant/';
    assistant.textContent = 'Assistant Web';
    assistant.dataset.ramiaAssistant = 'true';
    nav.append(assistant);
  }
  button.addEventListener('click', () => {
    const open = button.getAttribute('aria-expanded') !== 'true';
    button.setAttribute('aria-expanded', String(open));
    button.setAttribute('aria-label', open ? 'Fermer le menu' : 'Ouvrir le menu');
    nav.classList.toggle('open', open);
  });
  nav.querySelectorAll('a').forEach(link => link.addEventListener('click', () => {
    nav.classList.remove('open'); button.setAttribute('aria-expanded', 'false');
  }));
})();
