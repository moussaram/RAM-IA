(() => {
  const apiBase = (window.RAMIA_SITE_CONFIG?.apiBaseUrl || '/api').replace(/\/$/, '');
  const plan = new URLSearchParams(location.search).get('plan');
  let deviceId = localStorage.getItem('ramia_web_device_id');
  if (!deviceId) {
    deviceId = `web-${crypto.randomUUID ? crypto.randomUUID() : `${Date.now()}-${Math.random().toString(36).slice(2)}`}`;
    localStorage.setItem('ramia_web_device_id', deviceId);
  }
  const notice = document.querySelector('#plan-notice');
  if (notice && plan) {
    notice.hidden = false;
    notice.textContent = plan === 'free'
      ? 'Le compte Free sera créé après vérification de votre adresse.'
      : `Le plan ${plan} ne sera pas facturé depuis ce site. Le paiement est suspendu : les offres affichées ne correspondent pas toutes aux plans et tarifs gérés par le serveur.`;
  }
  async function post(path, data) {
    let response;
    try { response = await fetch(`${apiBase}${path}`, {method:'POST', headers:{'Content-Type':'application/json'}, body:JSON.stringify(data)}); }
    catch { throw new Error('Impossible de joindre l’API RAM IA. Vérifiez sa configuration et sa disponibilité.'); }
    const result = await response.json().catch(() => ({}));
    if (!response.ok) throw new Error(typeof result.detail === 'string' ? result.detail : 'La demande a échoué. Vérifiez les informations et réessayez.');
    return result;
  }
  document.querySelectorAll('[data-oauth-provider]').forEach(link => {
    const provider = link.dataset.oauthProvider;
    link.href = `${apiBase}/auth/oauth/${encodeURIComponent(provider)}`;
  });
  const oauthCode = new URLSearchParams(location.search).get('oauth_code');
  if (oauthCode) {
    const status = document.querySelector('.auth-status');
    if (status) { status.className='auth-status'; status.textContent='Finalisation de la connexion sécurisée…'; }
    const cleanUrl = new URL(location.href);
    cleanUrl.searchParams.delete('oauth_code');
    history.replaceState({}, '', cleanUrl.pathname + cleanUrl.search + cleanUrl.hash);
    post('/auth/oauth/exchange', {code:oauthCode,device_id:deviceId}).then(tokens => {
      sessionStorage.setItem('ramia_access_token', tokens.access_token);
      sessionStorage.setItem('ramia_refresh_token', tokens.refresh_token);
      if (status) { status.classList.add('ok'); status.textContent='Connexion réussie. Ouverture de RAM IA…'; }
      location.assign('/assistant/');
    }).catch(error => {
      if (status) status.textContent=error.message;
    });
  }
  const login = document.querySelector('#login-form');
  if (login) login.addEventListener('submit', async event => {
    event.preventDefault(); if (!login.reportValidity()) return;
    const status = login.querySelector('.auth-status'); status.className='auth-status'; status.textContent='Connexion en cours…';
    try {
      const tokens = await post('/auth/login', {email:login.elements.email.value.trim(),password:login.elements.password.value,device_id:deviceId});
      sessionStorage.setItem('ramia_access_token', tokens.access_token);
      sessionStorage.setItem('ramia_refresh_token', tokens.refresh_token);
      const logout = document.querySelector('#logout-session'); if (logout) logout.hidden=false;
      status.classList.add('ok');
      if (plan && plan !== 'free') {
        status.textContent = 'Connexion confirmée. Aucun paiement n’a été lancé : les offres payantes doivent être activées côté serveur.';
        return;
      }
      status.textContent = 'Connexion confirmée. Ouverture de RAM IA Web…';
      location.assign('/assistant/');
    } catch(error) { status.textContent=error.message; }
  });
  const logout = document.querySelector('#logout-session');
  if (login && logout && sessionStorage.getItem('ramia_access_token')) {
    logout.hidden=false; login.querySelector('.auth-status').textContent='Une session RAM IA est active dans cet onglet.';
  }
  logout?.addEventListener('click', async () => {
    const access = sessionStorage.getItem('ramia_access_token');
    const status=login.querySelector('.auth-status');
    try {
      const response=await fetch(`${apiBase}/auth/logout`, {method:'POST',headers:{Authorization:`Bearer ${access}`}});
      if (!response.ok) status.textContent='La session locale est fermée ; la révocation serveur n’a pas été confirmée.';
      else status.textContent='Vous êtes déconnecté.';
    } catch {
      status.textContent='Session effacée de cet onglet ; le serveur n’a pas pu confirmer sa révocation.';
    } finally {
      sessionStorage.removeItem('ramia_access_token'); sessionStorage.removeItem('ramia_refresh_token');
      logout.hidden=true; status.classList.remove('ok');
    }
  });
  const registration = document.querySelector('#register-form');
  const verification = document.querySelector('#verify-form');
  if (registration && verification) {
    registration.addEventListener('submit', async event => {
      event.preventDefault(); if (!registration.reportValidity()) return;
      const status = registration.querySelector('.auth-status'); status.className='auth-status'; status.textContent='Création du compte…';
      const values = Object.fromEntries(new FormData(registration));
      try {
        await post('/auth/register', {name:values.name.trim(),username:values.username.trim(),email:values.email.trim(),password:values.password});
        verification.elements.email.value=values.email.trim();
        registration.hidden=true; verification.hidden=false;
        verification.querySelector('.auth-status').textContent='Un code de vérification vous a été envoyé.';
      } catch(error) { status.textContent=error.message; }
    });
    verification.addEventListener('submit', async event => {
      event.preventDefault(); if (!verification.reportValidity()) return;
      const status=verification.querySelector('.auth-status'); status.className='auth-status'; status.textContent='Vérification…';
      try {
        await post('/auth/verify-email', {email:verification.elements.email.value.trim(),code:verification.elements.code.value.trim()});
        status.classList.add('ok'); status.textContent='Adresse confirmée. Vous pouvez vous connecter.';
        setTimeout(() => location.assign(`/connexion/${plan ? `?plan=${encodeURIComponent(plan)}` : ''}`), 1400);
      } catch(error) { status.textContent=error.message; }
    });
    document.querySelector('#resend-code')?.addEventListener('click', async () => {
      const status=verification.querySelector('.auth-status'); status.className='auth-status'; status.textContent='Nouvel envoi en cours…';
      try { await post('/auth/resend-verification', {email:verification.elements.email.value.trim()}); status.textContent='Si un compte attend cette confirmation, un nouveau code a été envoyé.'; }
      catch(error) { status.textContent=error.message; }
    });
  }
})();
