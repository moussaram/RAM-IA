(() => {
  'use strict';
  const returnPaymentId=new URLSearchParams(window.location.search).get('payment_id');
  if(returnPaymentId&&/^[0-9a-f-]{36}$/i.test(returnPaymentId))sessionStorage.setItem('ramia_pending_payment_id',returnPaymentId);

  const apiBase=(window.RAMIA_SITE_CONFIG?.apiBaseUrl||'/api').replace(/\/$/,'');
  const loginView=document.querySelector('#login-view'),appView=document.querySelector('#app-view'),loginForm=document.querySelector('#login-form');
  const forgotToggle=document.querySelector('#forgot-password-toggle'),forgotForm=document.querySelector('#forgot-password-form'),resetForm=document.querySelector('#reset-password-form');
  const loginStatus=document.querySelector('#login-status'),status=document.querySelector('#app-status'),content=document.querySelector('#page-content'),title=document.querySelector('#page-title'),quota=document.querySelector('#quota');
  let access=sessionStorage.getItem('ramia_access_token')||'',refresh=sessionStorage.getItem('ramia_refresh_token')||'',activePage='chat',activeConversationId=sessionStorage.getItem('ramia_active_conversation_id')||'';
  let activeRecognition=null,activeRecorder=null,activeRecorderCancel=null,notificationLoading=false,notificationBadgeLoading=false,notificationTimer=null;
  function cancelActiveRecorder(){if(activeRecorderCancel)activeRecorderCancel();}
  const escText=x=>String(x??'');
  async function request(path,opts={},retry=true){const headers=new Headers(opts.headers||{});headers.set('Accept','application/json');if(opts.body&&!(typeof FormData!=='undefined'&&opts.body instanceof FormData))headers.set('Content-Type','application/json');if(access)headers.set('Authorization',`Bearer ${access}`);let response;try{response=await fetch(apiBase+path,{...opts,headers});}catch{throw Error('Impossible de joindre le backend RAM IA. Vérifie son URL et sa disponibilité.');}
    if(response.status===401&&refresh&&retry){const r=await fetch(apiBase+'/auth/refresh',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({refresh_token:refresh})}).catch(()=>null);const renewed=r&&await r.json().catch(()=>({}));if(!r?.ok||!renewed?.access_token){clearSession();throw Error('Session expirée. Reconnecte-toi.');}access=renewed.access_token;refresh=renewed.refresh_token;sessionStorage.setItem('ramia_access_token',access);sessionStorage.setItem('ramia_refresh_token',refresh);return request(path,opts,false);}
    const raw=await response.text();let data={};if(raw)try{data=JSON.parse(raw)}catch{data={detail:raw};}if(!response.ok)throw Error(typeof data.detail==='string'?data.detail:'La demande RAM IA a échoué.');return data;
  }
  function clearSession(){if(activeRecognition){activeRecognition.stop();activeRecognition=null;}cancelActiveRecorder();if(notificationTimer){clearInterval(notificationTimer);notificationTimer=null;}if('speechSynthesis' in window)window.speechSynthesis.cancel();access='';refresh='';activeConversationId='';activePage='';sessionStorage.removeItem('ramia_access_token');sessionStorage.removeItem('ramia_refresh_token');sessionStorage.removeItem('ramia_active_conversation_id');loginView.hidden=false;appView.hidden=true;}
  function setStatus(text,error=false){status.textContent=text||'';status.className='status'+(error?' error':'');}
  function jsonBody(value){return {method:'POST',body:JSON.stringify(value)};}
  function rows(data){return Array.isArray(data)?data:(Array.isArray(data.items)?data.items:[]);}
  function bubble(who,text){const el=document.createElement('article');el.className='bubble '+(who==='TOI'?'user':'assistant');const label=document.createElement('span');label.className='speaker';label.textContent=who;el.append(label,document.createTextNode(escText(text)));return el;}
  async function encodeBrowserAudioAsWav(blob){
    const AudioContextClass=window.AudioContext||window.webkitAudioContext;
    if(!AudioContextClass)throw Error('Ce navigateur ne peut pas convertir la capture audio en WAV.');
    const context=new AudioContextClass();
    try{
      const decoded=await context.decodeAudioData(await blob.arrayBuffer());
      const source=decoded.getChannelData(0),sourceRate=decoded.sampleRate,targetRate=16000;
      const outputLength=Math.floor(source.length*targetRate/sourceRate),pcm=new Float32Array(outputLength),ratio=sourceRate/targetRate;
      for(let i=0;i<outputLength;i++){const start=Math.floor(i*ratio),end=Math.min(source.length,Math.max(start+1,Math.floor((i+1)*ratio)));let sum=0;for(let j=start;j<end;j++)sum+=source[j];pcm[i]=sum/Math.max(1,end-start);}
      const dataSize=pcm.length*2,buffer=new ArrayBuffer(44+dataSize),view=new DataView(buffer);
      const write=(offset,value)=>{for(let i=0;i<value.length;i++)view.setUint8(offset+i,value.charCodeAt(i));};
      write(0,'RIFF');view.setUint32(4,36+dataSize,true);write(8,'WAVE');write(12,'fmt ');view.setUint32(16,16,true);view.setUint16(20,1,true);view.setUint16(22,1,true);view.setUint32(24,targetRate,true);view.setUint32(28,targetRate*2,true);view.setUint16(32,2,true);view.setUint16(34,16,true);write(36,'data');view.setUint32(40,dataSize,true);
      for(let i=0;i<pcm.length;i++){const sample=Math.max(-1,Math.min(1,pcm[i]));view.setInt16(44+i*2,sample<0?sample*0x8000:sample*0x7fff,true);}
      return new Blob([buffer],{type:'audio/wav'});
    }finally{await context.close().catch(()=>{});}
  }
  function speakAnswer(text,visual){if(!voiceEnabled||!('speechSynthesis' in window)){visual.classList.remove('speaking');return;}window.speechSynthesis.cancel();const utterance=new SpeechSynthesisUtterance(String(text||''));utterance.lang='fr-FR';utterance.onend=()=>visual.classList.remove('speaking');utterance.onerror=()=>visual.classList.remove('speaking');window.speechSynthesis.speak(utterance);}
  let voiceEnabled=false;
  async function login(email,password){const tokens=await request('/auth/login',jsonBody({email,password}),false);access=tokens.access_token;refresh=tokens.refresh_token;sessionStorage.setItem('ramia_access_token',access);sessionStorage.setItem('ramia_refresh_token',refresh);await showApp();}
  loginForm.addEventListener('submit',async e=>{e.preventDefault();loginStatus.className='status';loginStatus.textContent='Connexion…';try{await login(loginForm.elements.email.value.trim(),loginForm.elements.password.value);loginStatus.textContent='';}catch(err){loginStatus.textContent=err.message;loginStatus.className='status error';}});
  forgotToggle.addEventListener('click',()=>{forgotForm.hidden=!forgotForm.hidden;resetForm.hidden=true;if(!forgotForm.hidden)forgotForm.elements.email.value=loginForm.elements.email.value.trim();});
  forgotForm.addEventListener('submit',async e=>{e.preventDefault();const email=forgotForm.elements.email.value.trim();loginStatus.className='status';loginStatus.textContent='Demande en cours…';try{await request('/auth/forgot-password',jsonBody({email}),false);resetForm.elements.email.value=email;resetForm.hidden=false;loginStatus.textContent='Si un compte vérifié correspond à cette adresse et si l’e-mail est disponible, un code sera envoyé. Il expire dans 15 minutes.';}catch(err){loginStatus.textContent=err.message;loginStatus.className='status error';}});
  resetForm.addEventListener('submit',async e=>{e.preventDefault();loginStatus.className='status';loginStatus.textContent='Réinitialisation…';try{await request('/auth/reset-password',jsonBody({email:resetForm.elements.email.value.trim(),code:resetForm.elements.code.value.trim(),new_password:resetForm.elements.new_password.value}),false);loginForm.elements.email.value=resetForm.elements.email.value.trim();loginForm.elements.password.value='';resetForm.reset();resetForm.hidden=true;forgotForm.hidden=true;loginStatus.textContent='Mot de passe modifié. Tu peux maintenant te connecter.';}catch(err){loginStatus.textContent=err.message;loginStatus.className='status error';}});

  document.querySelector('#logout').addEventListener('click',async()=>{if(activeRecognition){activeRecognition.stop();activeRecognition=null;}cancelActiveRecorder();if('speechSynthesis' in window)window.speechSynthesis.cancel();try{await request('/auth/logout',jsonBody({}));}catch{}clearSession();});
  document.querySelectorAll('[data-page]').forEach(b=>b.addEventListener('click',()=>navigate(b.dataset.page)));
  async function showApp(){loginView.hidden=true;appView.hidden=false;try{const me=await request('/me');document.querySelector('#account-label').textContent=me.name||me.email||'Compte RAM IA';}catch(e){setStatus(e.message,true);}if(!access)return;startNotificationPolling();await navigate('chat');}
  async function navigate(page){if(page!=='chat'&&activeRecognition){activeRecognition.stop();activeRecognition=null;}if(page!=='chat')cancelActiveRecorder();if(page!=='chat'&&'speechSynthesis' in window)window.speechSynthesis.cancel();activePage=page;document.querySelectorAll('[data-page]').forEach(b=>b.classList.toggle('active',b.dataset.page===page));const names={chat:'Assistant',history:'Historique',tasks:'Tâches',automations:'Automatisations',notifications:'Notifications',memories:'Mémoires',vision:'Vision',web:'Web Agent',subscription:'Abonnement',profile:'Profil'};title.textContent=names[page]||'RAM IA';setStatus('');content.replaceChildren();try{if(page==='chat')renderChat();else if(page==='history')await renderHistory();else if(page==='tasks')await renderTasks();else if(page==='automations')await renderAutomations();else if(page==='notifications')await renderNotifications();else if(page==='memories')await renderMemories();else if(page==='vision')renderVision();else if(page==='web')renderWeb();else if(page==='subscription')await renderSubscription();else if(page==='profile')await renderProfile();}catch(e){setStatus(e.message,true);}}
  async function renderChat(){
    const visual=document.createElement('section');visual.className='jarvis-visual';visual.setAttribute('aria-label','Interface vocale Jarvis RAM IA');
    visual.innerHTML='<div class="jarvis-orb"><div class="jarvis-core"><svg class="jarvis-wave" viewBox="0 0 520 150" role="img" aria-label="Onde sonore animée"><path d="M0 75 C70 75 85 75 120 72 S170 8 195 15 S225 135 255 110 S300 35 330 42 S380 92 420 78 S475 75 520 75"/><path d="M0 75 C70 75 95 77 125 75 S172 25 195 28 S225 118 255 98 S300 48 330 50 S380 85 420 77 S475 75 520 75"/><path d="M0 75 C70 75 95 73 125 76 S172 42 195 40 S225 102 255 88 S300 60 330 59 S380 80 420 76 S475 75 520 75"/></svg><p>Bonjour, comment puis-je vous aider ?</p></div></div><span class="jarvis-caption">RAM IA · ASSISTANT INTELLIGENT</span>';
    content.append(visual);
    const shell=document.createElement('section');shell.className='chat';
    const toolbar=document.createElement('div');toolbar.className='row chat-toolbar';
    const conversationLabel=document.createElement('span');conversationLabel.className='muted';conversationLabel.textContent='Conversation RAM IA';
    const newChat=document.createElement('button');newChat.className='secondary';newChat.type='button';newChat.textContent='Nouvelle conversation';
    const messages=document.createElement('div');messages.className='messages';
    const form=document.createElement('form');form.className='composer';
    const input=document.createElement('input');input.placeholder='Écris à RAM IA…';input.autocomplete='off';input.maxLength=8000;input.setAttribute('aria-label','Message à RAM IA');
    const send=document.createElement('button');send.className='primary';send.type='submit';send.textContent='Envoyer';
    const voiceButton=document.createElement('button');voiceButton.className='secondary';voiceButton.type='button';voiceButton.textContent='Parler';voiceButton.setAttribute('aria-label','Dicter un message à RAM IA');
    const voiceToggle=document.createElement('button');voiceToggle.className='secondary';voiceToggle.type='button';voiceToggle.textContent='Voix RAM : désactivée';voiceToggle.setAttribute('aria-pressed','false');
    let recognition=null,recorder=null;
    async function startBrowserRecorder(){
      if(sessionStorage.getItem('ramia_voice_consent_upload')!=='yes'){
        if(!window.confirm('Autoriser le microphone ? L’enregistrement sera envoyé au backend RAM IA puis au fournisseur de transcription. RAM IA ne conserve pas le fichier audio.'))return;
        sessionStorage.setItem('ramia_voice_consent_upload','yes');
      }
      if(!navigator.mediaDevices?.getUserMedia||!window.MediaRecorder){setStatus('Ce navigateur ne permet pas l’enregistrement vocal. Utilise le texte.',true);return;}
      const capturePage=activePage;
      let stream;
      try{stream=await navigator.mediaDevices.getUserMedia({audio:{channelCount:1,echoCancellation:true,noiseSuppression:true}});}
      catch(error){if(activePage==='chat')setStatus('Accès au microphone refusé ou indisponible.',true);return;}
      if(activePage!==capturePage||activePage!=='chat'){stream.getTracks().forEach(track=>track.stop());return;}
      const mimeCandidates=['audio/webm;codecs=opus','audio/mp4','audio/ogg;codecs=opus'];
      const mimeType=mimeCandidates.find(type=>MediaRecorder.isTypeSupported(type));
      const chunks=[];let cancelled=false;let timer=null;const controller=new AbortController();
      try{recorder=new MediaRecorder(stream,mimeType?{mimeType}:undefined);}catch(error){stream.getTracks().forEach(track=>track.stop());setStatus('Impossible de démarrer l’enregistrement audio.',true);return;}
      const current=recorder;activeRecorder=current;
      activeRecorderCancel=()=>{cancelled=true;if(timer)clearTimeout(timer);stream.getTracks().forEach(track=>track.stop());if(current.state==='recording')current.stop();controller.abort();};
      current.ondataavailable=event=>{if(event.data&&event.data.size)chunks.push(event.data);};
      current.onstart=()=>{visual.classList.add('listening');voiceButton.textContent='Arrêter';setStatus('Je t’écoute… clique sur Arrêter lorsque tu as terminé.');};
      current.onerror=()=>{if(!cancelled&&activePage==='chat')setStatus('La capture audio a échoué. Réessaie ou utilise le texte.',true);};
      current.onstop=async()=>{
        if(timer)clearTimeout(timer);visual.classList.remove('listening');
        if(cancelled){stream.getTracks().forEach(track=>track.stop());if(activeRecorder===current)activeRecorder=null;if(activeRecorderCancel)activeRecorderCancel=null;recorder=null;voiceButton.textContent='Parler';return;}
        visual.classList.add('thinking');voiceButton.textContent='Transcription…';setStatus('Conversion et transcription de ta voix…');
        try{
          const wav=await encodeBrowserAudioAsWav(new Blob(chunks,{type:current.mimeType||'audio/webm'}));
          if(wav.size>8*1024*1024)throw Error('La capture dépasse la limite de 8 Mo. Enregistre un message plus court.');
          const formData=new FormData();formData.append('audio',wav,'ramia-capture.wav');
          const result=await request('/voice/transcribe',{method:'POST',body:formData,signal:controller.signal});
          if(cancelled||activePage!=='chat')return;
          const transcript=String(result.text||'').trim();
          if(!transcript)throw Error('Aucune parole claire détectée. Réessaie.');
          input.value=transcript;input.focus();setStatus('Transcription prête. Relis-la puis appuie sur Envoyer.');
        }catch(error){if(!cancelled&&activePage==='chat')setStatus(error.message||'La transcription a échoué.',true);}
        finally{visual.classList.remove('thinking');stream.getTracks().forEach(track=>track.stop());if(activeRecorder===current)activeRecorder=null;if(activeRecorderCancel)activeRecorderCancel=null;recorder=null;voiceButton.textContent='Parler';}
      };
      try{current.start();timer=setTimeout(()=>{if(current.state==='recording'){setStatus('Durée maximale atteinte. Transcription en cours.');current.stop();}},60000);}
      catch(error){stream.getTracks().forEach(track=>track.stop());activeRecorder=null;activeRecorderCancel=null;recorder=null;voiceButton.textContent='Parler';setStatus('Impossible de démarrer le microphone.',true);}
    }
    voiceButton.addEventListener('click',async()=>{
      const Recognition=window.SpeechRecognition||window.webkitSpeechRecognition;
      if(recognition){recognition.stop();return;}
      if(recorder&&recorder.state==='recording'){recorder.stop();return;}
      if(activeRecorder&&activeRecorder!==recorder){setStatus('La capture précédente se ferme. Réessaie dans un instant.');return;}
      if(Recognition){
        if(sessionStorage.getItem('ramia_voice_consent_speech')!=='yes'){
          if(!window.confirm('Autoriser le navigateur à utiliser le microphone pour dicter tes messages ? La reconnaissance vocale peut être traitée par le service vocal du navigateur.'))return;
          sessionStorage.setItem('ramia_voice_consent_speech','yes');
        }
        const engine=new Recognition();recognition=engine;activeRecognition=engine;engine.lang='fr-FR';engine.interimResults=false;engine.maxAlternatives=1;
        engine.onstart=()=>{visual.classList.add('listening');voiceButton.textContent='Arrêter';setStatus('Je t’écoute…');};
        engine.onresult=event=>{const transcript=event.results?.[0]?.[0]?.transcript?.trim();if(transcript){input.value=transcript;setStatus('Transcription prête. Relis-la puis appuie sur Envoyer.');input.focus();}};
        engine.onerror=event=>{visual.classList.remove('listening');setStatus(event.error==='not-allowed'?'Accès au microphone refusé. Autorise-le dans le navigateur.':'La dictée vocale a échoué. Réessaie ou utilise le texte.',true);};
        engine.onend=()=>{recognition=null;if(activeRecognition===engine)activeRecognition=null;visual.classList.remove('listening');voiceButton.textContent='Parler';};
        try{engine.start();}catch(error){recognition=null;voiceButton.textContent='Parler';setStatus('Impossible de démarrer le microphone.',true);}
      }else await startBrowserRecorder();
    });
    voiceToggle.addEventListener('click',()=>{
      voiceEnabled=!voiceEnabled;
      voiceToggle.textContent=voiceEnabled?'Voix RAM : activée':'Voix RAM : désactivée';
      voiceToggle.setAttribute('aria-pressed',String(voiceEnabled));
      if(!voiceEnabled&&'speechSynthesis' in window){window.speechSynthesis.cancel();visual.classList.remove('speaking');}
      if(voiceEnabled&&!('speechSynthesis' in window)){voiceEnabled=false;voiceToggle.textContent='Voix RAM : indisponible';voiceToggle.setAttribute('aria-pressed','false');}
    });
    form.append(input,voiceButton,voiceToggle,send);
    newChat.addEventListener('click',async()=>{newChat.disabled=true;try{const created=await request('/conversations',jsonBody({title:'RAM IA'}));activeConversationId=created.id;sessionStorage.setItem('ramia_active_conversation_id',activeConversationId);conversationLabel.textContent='Nouvelle conversation';messages.replaceChildren(bubble('RAM','Bonjour. Je suis RAM IA. Que puis-je préparer pour toi ?'));setStatus('Nouvelle conversation créée.');}catch(e){setStatus(e.message,true);}finally{newChat.disabled=false;}});
    try{
      const conversations=rows(await request('/conversations'));
      let selected=conversations.find(c=>c.id===activeConversationId);
      if(!selected&&conversations.length){selected=conversations[0];activeConversationId=selected.id;sessionStorage.setItem('ramia_active_conversation_id',activeConversationId);}
      if(selected){conversationLabel.textContent=selected.title||'Conversation RAM IA';const detail=await request(`/conversations/${encodeURIComponent(selected.id)}`);for(const msg of (detail.messages||[]))messages.append(bubble(msg.role==='user'?'TOI':'RAM',msg.content));}
      if(!messages.childElementCount)messages.append(bubble('RAM','Bonjour. Je suis RAM IA. Que puis-je préparer pour toi ?'));
    }catch(e){messages.append(bubble('RAM · ERREUR',e.message));}
    form.addEventListener('submit',async e=>{e.preventDefault();const text=input.value.trim();if(!text)return;input.value='';visual.classList.remove('listening','speaking');visual.classList.add('thinking');messages.append(bubble('TOI',text));messages.append(bubble('RAM','RAM réfléchit…'));messages.scrollTop=messages.scrollHeight;send.disabled=true;try{
      if(!activeConversationId){const created=await request('/conversations',jsonBody({title:'RAM IA'}));activeConversationId=created.id;sessionStorage.setItem('ramia_active_conversation_id',activeConversationId);}
      const answer=await request('/agent/turn',jsonBody({content:text,conversation_id:activeConversationId}));activeConversationId=answer.conversation_id||activeConversationId;sessionStorage.setItem('ramia_active_conversation_id',activeConversationId);messages.lastChild.remove();messages.append(bubble('RAM',answer.content||'Réponse vide.'));visual.classList.remove('thinking');if(voiceEnabled)visual.classList.add('speaking');speakAnswer(answer.content||'',visual);if(answer.usage){quota.textContent=`${answer.usage.plan} · ${answer.usage.used}/${answer.usage.limit}`;}for(const action of (answer.actions||[]))appendWebAction(messages,action,text);messages.scrollTop=messages.scrollHeight;
    }catch(err){visual.classList.remove('thinking','speaking');messages.lastChild.remove();messages.append(bubble('RAM · ERREUR',err.message));}finally{send.disabled=false;input.focus();}});
    toolbar.append(conversationLabel,newChat);shell.append(toolbar,messages,form);content.append(shell);
    try{const usage=await request('/usage');quota.textContent=`${usage.plan||'—'} · ${usage.used??'—'}/${usage.limit??'—'}`;}catch{}
  }
  async function appendWebAction(host,proposal,userRequest){const action=proposal.action,params=proposal.params||{};const card=document.createElement('div');card.className='card';const p=document.createElement('p');p.textContent=`Action proposée : ${action}. Une confirmation est nécessaire.`;card.append(p);if(action==='web.open'){let target;try{target=new URL(params.url);if(target.protocol!=='https:'||target.username||target.password)throw Error();}catch{p.textContent='URL invalide ou non HTTPS; action refusée.';host.append(card);return;}const destination=document.createElement('code');destination.className='url-preview';destination.textContent=target.href;card.append(destination);const approve=document.createElement('button');approve.className='secondary';approve.textContent='Confirmer et ouvrir le lien';approve.addEventListener('click',async()=>{approve.disabled=true;let popup=null;let task=null;try{popup=window.open('about:blank','_blank');if(!popup)throw Error('Le navigateur a bloqué le nouvel onglet. Autorise les fenêtres contextuelles puis réessaie.');popup.opener=null;await request('/agent/url/validate',jsonBody({url:target.href}));task=await createTask(userRequest,proposal);await request(`/agent/tasks/${encodeURIComponent(task.id)}/confirm`,jsonBody({confirmed:true}));popup.location.href=target.href;await logAndComplete(task.id,action,'REDIRECTED','WEB','Adresse HTTPS transmise à un nouvel onglet. RAM ne peut pas vérifier le contenu ni l’action effectuée sur le site.');p.textContent='Le lien a été ouvert dans un nouvel onglet. RAM ne peut pas vérifier ce qui s’y passe.';}catch(e){if(popup)popup.close();if(task)try{await logAndComplete(task.id,action,'FAILED','WEB',e.message);}catch{}setStatus(e.message,true);approve.disabled=false;}});card.append(approve);}else if(action==='web.browser.mission'){const run=document.createElement('button');run.className='secondary';run.textContent='Confirmer la mission Web';run.addEventListener('click',async()=>{run.disabled=true;let task;try{task=await createTask(userRequest,proposal);await request(`/agent/tasks/${encodeURIComponent(task.id)}/confirm`,jsonBody({confirmed:true}));let result=await request('/agent/browser/mission',jsonBody({mission:params.mission}));while(result.status==='needs_confirmation'){const allow=window.confirm(`${result.preview||result.content||'RAM attend ton accord.'}\n\nConfirmer cette action ?`);result=await request(`/agent/browser/${encodeURIComponent(result.session_id)}/confirm`,jsonBody({approved:allow}));if(!allow)break;}p.textContent=`Web Agent : ${result.status||'terminé'} · ${result.content||''}`;await logAndComplete(task.id,action,result.status==='completed'?'SUCCEEDED':'REDIRECTED','WEB_AGENT',result.content||result.status);}catch(e){p.textContent=e.message; if(task)try{await logAndComplete(task.id,action,'FAILED','WEB_AGENT',e.message);}catch{} }finally{run.disabled=false;}});card.append(run);}else{p.textContent='Cette action dépend d’une application ou d’une permission système absente du Web. Elle n’a pas été exécutée.';}host.append(card);}
  async function createTask(intent,proposal){const action=proposal.action,step={action,params:proposal.params||{},requires_confirmation:true};return request('/agent/tasks',jsonBody({intent:String(intent).slice(0,500),plan:{intent,risk_level:'high',steps:[step]},risk_level:'HIGH'}));}
  async function logAndComplete(id,action,result,mechanism,detail){await request(`/agent/tasks/${encodeURIComponent(id)}/logs`,jsonBody({action_type:action,mechanism,status:result,detail:String(detail||'').slice(0,1900)}));await request(`/agent/tasks/${encodeURIComponent(id)}/complete`,jsonBody({}));}
  async function renderHistory(){const data=await request('/conversations');const list=document.createElement('div');list.className='list';for(const row of rows(data)){const b=document.createElement('button');b.className='list-item';b.textContent=`${row.title||'RAM IA'} · ${row.updated_at||''}`;b.addEventListener('click',()=>{activeConversationId=row.id;sessionStorage.setItem('ramia_active_conversation_id',row.id);navigate('chat');});list.append(b);}if(!list.childElementCount)list.append(document.createTextNode('Aucune conversation enregistrée.'));content.append(list);}
  async function renderTasks(){const data=await request('/agent/tasks');const list=document.createElement('div');list.className='list';for(const task of rows(data)){const card=document.createElement('article');card.className='card';card.textContent=`${task.intent||'Tâche'}\n${task.status||'—'} · risque ${task.risk_level||'—'}\n${task.created_at||''}`;list.append(card);}if(!list.childElementCount)list.append(document.createTextNode('Aucune tâche enregistrée.'));content.append(list);}
  async function renderAutomations(){
    const access=await request('/automations/access');const data=await request('/automations');
    const intro=document.createElement('p');intro.className='notice';intro.textContent='Les automatisations disponibles actuellement sont des rappels planifiés. Le serveur les déclenche et les place dans ta boîte Notifications. Cette fonction nécessite un abonnement Ultra ou Agent et un worker backend actif.';content.append(intro);
    if(!access.allowed){content.append(document.createTextNode('Les automatisations ne sont pas activées pour ce compte.'));return;}
    const form=document.createElement('form');form.className='form-grid';
    const name=document.createElement('input');name.className='field';name.placeholder='Nom du rappel';name.maxLength=120;name.required=true;
    const message=document.createElement('input');message.className='field';message.placeholder='Que dois-je te rappeler ?';message.maxLength=500;message.required=true;
    const frequency=document.createElement('select');frequency.className='field';
    for(const [value,label] of [['ONCE','Une seule fois'],['DELAY','Dans un délai'],['DAILY','Chaque jour'],['WEEKLY','Chaque semaine'],['MONTHLY','Chaque mois']]){const option=document.createElement('option');option.value=value;option.textContent=label;frequency.append(option);}
    const date=document.createElement('input');date.type='date';date.className='field';
    const time=document.createElement('input');time.type='time';time.className='field';time.value='09:00';
    const delay=document.createElement('input');delay.type='number';delay.min='1';delay.max='525600';delay.value='30';delay.className='field';delay.placeholder='Délai en minutes';
    const weekday=document.createElement('select');weekday.className='field';
    for(const [value,label] of [['1','Lundi'],['2','Mardi'],['3','Mercredi'],['4','Jeudi'],['5','Vendredi'],['6','Samedi'],['7','Dimanche']]){const option=document.createElement('option');option.value=value;option.textContent=label;weekday.append(option);}
    const monthday=document.createElement('input');monthday.type='number';monthday.min='1';monthday.max='31';monthday.value='1';monthday.className='field';
    const scheduleFields=document.createElement('div');scheduleFields.className='row';
    const dateWrap=document.createElement('label');dateWrap.append('Date',date);
    const timeWrap=document.createElement('label');timeWrap.append('Heure locale',time);
    const delayWrap=document.createElement('label');delayWrap.append('Délai en minutes',delay);
    const weekdayWrap=document.createElement('label');weekdayWrap.append('Jour',weekday);
    const monthWrap=document.createElement('label');monthWrap.append('Jour du mois',monthday);
    const create=document.createElement('button');create.className='primary';create.textContent='Créer le rappel';
    function updateFields(){const f=frequency.value;scheduleFields.replaceChildren();if(f==='ONCE')scheduleFields.append(dateWrap,timeWrap);else if(f==='DELAY')scheduleFields.append(delayWrap);else if(f==='WEEKLY')scheduleFields.append(weekdayWrap,timeWrap);else if(f==='MONTHLY')scheduleFields.append(monthWrap,timeWrap);else scheduleFields.append(timeWrap);}
    frequency.addEventListener('change',updateFields);updateFields();form.append(name,message,frequency,scheduleFields,create);
    form.addEventListener('submit',async event=>{event.preventDefault();if(!name.value.trim()||!message.value.trim())return;const f=frequency.value;const trigger={type:'SCHEDULE',frequency:f,time_zone:Intl.DateTimeFormat().resolvedOptions().timeZone||'UTC'};
      if(f==='ONCE'){if(!date.value||!time.value){setStatus('Choisis une date et une heure.',true);return;}const epoch=new Date(date.value+'T'+time.value+':00').getTime();if(!Number.isFinite(epoch)||epoch<=Date.now()){setStatus('La date du rappel doit être dans le futur.',true);return;}trigger.at_epoch_millis=epoch;}
      else if(f==='DELAY'){const n=Number(delay.value);if(!Number.isInteger(n)||n<1||n>525600){setStatus('Le délai doit être compris entre 1 et 525600 minutes.',true);return;}trigger.delay_minutes=n;}
      else {if(!time.value){setStatus('Choisis une heure.',true);return;}const [hour,minute]=time.value.split(':').map(Number);trigger.hour=hour;trigger.minute=minute;if(f==='WEEKLY')trigger.day_of_week=Number(weekday.value);if(f==='MONTHLY')trigger.day_of_month=Number(monthday.value);}
      create.disabled=true;try{await request('/automations',jsonBody({name:name.value.trim(),trigger,conditions:[],actions:[{tool:'notification.remind',arguments:{text:message.value.trim()},requires_confirmation:false}],requires_confirmation:false,failure_policy:'STOP'}));await navigate('automations');setStatus('Rappel créé et programmé par le serveur.');}catch(error){setStatus(error.message,true);}finally{create.disabled=false;}
    });content.append(form);
    const list=document.createElement('div');list.className='list';
    for(const item of rows(data)){const card=document.createElement('article');card.className='card';const heading=document.createElement('h3');heading.textContent=item.name||'Rappel';const detail=document.createElement('p');detail.textContent='État : '+(item.status||'—')+' · Prochaine exécution : '+(item.next_run||'non planifiée')+' · Dernier résultat : '+(item.last_result||'—');
      const actions=document.createElement('div');actions.className='row';const toggle=document.createElement('button');toggle.className='secondary';toggle.textContent=item.status==='ACTIVE'?'Mettre en pause':'Réactiver';toggle.addEventListener('click',async()=>{toggle.disabled=true;try{await request('/automations/'+encodeURIComponent(item.id)+'/status',{method:'PATCH',body:JSON.stringify({status:item.status==='ACTIVE'?'PAUSED':'ACTIVE'})});await navigate('automations');}catch(e){setStatus(e.message,true);toggle.disabled=false;}});
      const remove=document.createElement('button');remove.className='quiet';remove.textContent='Supprimer';remove.addEventListener('click',async()=>{if(!confirm('Supprimer ce rappel ?'))return;remove.disabled=true;try{await request('/automations/'+encodeURIComponent(item.id),{method:'DELETE'});await navigate('automations');}catch(e){setStatus(e.message,true);remove.disabled=false;}});actions.append(toggle,remove);card.append(heading,detail,actions);list.append(card);}
    if(!list.childElementCount)list.append(document.createTextNode('Aucun rappel programmé.'));content.append(list);
  }
  async function renderNotifications(){
    if(notificationLoading)return;notificationLoading=true;
    try{
      const data=await request('/notifications/inbox');const list=document.createElement('div');list.className='list';
      for(const item of rows(data)){
        const card=document.createElement('article');card.className='card';
        const title=document.createElement('h3');title.textContent=item.title||'Notification RAM IA';
        const body=document.createElement('p');body.textContent=item.body||'';
        const date=document.createElement('small');date.className='muted';date.textContent=item.created_at||'';
        const ack=document.createElement('button');ack.className='secondary';ack.type='button';ack.textContent='Marquer comme lue';
        ack.addEventListener('click',async()=>{ack.disabled=true;try{await request(`/notifications/${encodeURIComponent(item.id)}/ack`,jsonBody({}));await refreshNotificationBadge();await renderNotifications();}catch(e){setStatus(e.message,true);ack.disabled=false;}});
        card.append(title,body,date,ack);list.append(card);
      }
      if(!list.childElementCount)list.append(document.createTextNode('Aucun rappel ou notification en attente.'));
      if(activePage==='notifications'){content.replaceChildren(list);}
    }finally{notificationLoading=false;}
  }
  async function refreshNotificationBadge(){if(!access||notificationBadgeLoading)return;notificationBadgeLoading=true;try{const data=await request('/notifications/inbox');const count=rows(data).length;const button=document.querySelector('[data-page="notifications"]');if(button){button.textContent=count?'Notifications · '+count:'Notifications';button.setAttribute('aria-label',count+' notifications en attente');}}catch{}finally{notificationBadgeLoading=false;}}
  function startNotificationPolling(){if(notificationTimer)clearInterval(notificationTimer);refreshNotificationBadge();notificationTimer=setInterval(()=>{if(!access)return;refreshNotificationBadge();if(activePage==='notifications'&&!notificationLoading)renderNotifications().catch(e=>setStatus(e.message,true));},30000);}
  async function renderMemories(){const data=await request('/memories');const list=document.createElement('div');const form=document.createElement('form');form.className='row';const input=document.createElement('input');input.className='field';input.placeholder='Nouvelle mémoire (opt-in)';input.maxLength=4000;const add=document.createElement('button');add.className='primary';add.textContent='Ajouter';form.append(input,add);form.addEventListener('submit',async e=>{e.preventDefault();if(!input.value.trim())return;add.disabled=true;try{await request('/memories',jsonBody({content:input.value.trim(),category:'note'}));await navigate('memories');}catch(err){setStatus(err.message,true);}finally{add.disabled=false;}});content.append(form);for(const item of rows(data)){const row=document.createElement('div');row.className='memory';const edit=document.createElement('input');edit.className='field';edit.value=item.content||'';const save=document.createElement('button');save.className='secondary';save.textContent='Enregistrer';save.addEventListener('click',async()=>{try{await request(`/memories/${encodeURIComponent(item.id)}`,{method:'PUT',body:JSON.stringify({content:edit.value.trim(),category:item.category||'note'})});setStatus('Mémoire modifiée.');}catch(e){setStatus(e.message,true);}});const remove=document.createElement('button');remove.className='quiet';remove.textContent='Supprimer';remove.addEventListener('click',async()=>{if(!confirm('Supprimer définitivement cette mémoire ?'))return;try{await request(`/memories/${encodeURIComponent(item.id)}`,{method:'DELETE'});await navigate('memories');}catch(e){setStatus(e.message,true);}});row.append(edit,save,remove);content.append(row);}if(!rows(data).length)content.append(document.createTextNode('Aucune mémoire enregistrée.'));}
  function renderVision(){const p=document.createElement('p');p.className='notice';p.textContent='L’analyse nécessite un consentement ponctuel, un compte Pro et un fournisseur Vision configuré côté serveur. Les images ne sont pas conservées par RAM IA.';const form=document.createElement('form');form.className='form-grid';const file=document.createElement('input');file.type='file';file.accept='image/jpeg,image/png,image/webp';const question=document.createElement('input');question.className='field';question.value='Analyse cette image et explique ce qui est visible.';const send=document.createElement('button');send.className='primary';send.textContent='Choisir et envoyer après consentement';form.append(file,question,send);form.addEventListener('submit',async e=>{e.preventDefault();const f=file.files[0];if(!f)return;if(f.size>8*1024*1024){setStatus('Image supérieure à 8 Mo.',true);return;}if(!['image/jpeg','image/png','image/webp'].includes(f.type)){setStatus('Formats autorisés : JPEG, PNG ou WebP.',true);return;}if(!confirm('Cette image sera envoyée au backend RAM IA pour analyse et ne sera pas conservée par le client. Continuer ?'))return;send.disabled=true;try{const b64=await new Promise((resolve,reject)=>{const reader=new FileReader();reader.onerror=()=>reject(Error('Lecture de fichier impossible.'));reader.onload=()=>resolve(String(reader.result).split(',')[1]);reader.readAsDataURL(f);});const result=await request('/vision/analyze',jsonBody({consent:true,image_base64:b64,mime_type:f.type,question:question.value}));setStatus(JSON.stringify(result));}catch(err){setStatus(err.message,true);}finally{send.disabled=false;}});content.append(p,form);}
  function renderWeb(){const form=document.createElement('form');form.className='form-grid';const mission=document.createElement('textarea');mission.className='field';mission.rows=3;mission.placeholder='Décris une mission Web…';const run=document.createElement('button');run.className='primary';run.textContent='Démarrer le Web Agent';const result=document.createElement('pre');result.className='card';form.append(mission,run);form.addEventListener('submit',async e=>{e.preventDefault();if(!mission.value.trim())return;if(!confirm('Le navigateur RAM visitera des sites publics HTTPS. Les actions importantes demanderont une confirmation. Continuer ?'))return;run.disabled=true;setStatus('Mission navigateur en cours…');try{let r=await request('/agent/browser/mission',jsonBody({mission:mission.value.trim()}));while(r.status==='needs_confirmation'){const yes=confirm(`${r.preview||r.content||'Action Web en attente.'}\n\nAutoriser cette action ?`);r=await request(`/agent/browser/${encodeURIComponent(r.session_id)}/confirm`,jsonBody({approved:yes}));if(!yes)break;}result.textContent=JSON.stringify({status:r.status,content:r.content,url:r.url},null,2);setStatus(`Mission Web : ${r.status||'terminée'}.`);}catch(err){setStatus(err.message,true);}finally{run.disabled=false;}});content.append(form,result);}
  function validSasPayUrl(raw){try{const url=new URL(raw);return url.protocol==='https:'&&(url.hostname==='saspay.me'||url.hostname.endsWith('.saspay.me'));}catch{return false;}}
  async function renderSubscription(){
    const [subscription,usage]=await Promise.all([request('/subscription'),request('/usage')]);
    const summary=document.createElement('article');summary.className='card';summary.textContent='Abonnement et quota\\n'+JSON.stringify(subscription,null,2)+'\\n\\nUtilisation\\n'+JSON.stringify(usage,null,2)+'\\n\\nL’abonnement PRO est activé uniquement après vérification serveur du paiement.';
    content.append(summary);
    const section=document.createElement('section');section.className='card';const heading=document.createElement('h2');heading.textContent='Passer à PRO';const note=document.createElement('p');note.textContent='Paiement Mobile Money ou carte via SasPay. Ne saisis jamais les informations de ta carte bancaire dans RAM IA.';
    const form=document.createElement('form');form.className='form-grid';
    const method=document.createElement('select');method.className='field';method.add(new Option('Mobile Money (23 000 XOF)','momo'));method.add(new Option('Carte bancaire (40 USD)','card'));
    const country=document.createElement('select');country.className='field';const network=document.createElement('select');network.className='field';const phone=document.createElement('input');phone.className='field';phone.type='tel';phone.placeholder='Numéro de téléphone';phone.required=true;
    const methodWrap=document.createElement('label');methodWrap.append('Moyen de paiement',method);
    const countryWrap=document.createElement('label');countryWrap.append('Pays',country);
    const networkWrap=document.createElement('label');networkWrap.append('Opérateur',network);
    const phoneWrap=document.createElement('label');phoneWrap.append('Téléphone de paiement',phone);
    const submit=document.createElement('button');submit.className='primary';submit.textContent='Continuer vers le paiement';
    const paymentStatus=document.createElement('p');paymentStatus.className='status';const checkoutLink=document.createElement('a');checkoutLink.className='external';checkoutLink.target='_blank';checkoutLink.rel='noopener noreferrer';checkoutLink.hidden=true;
    const checkButton=document.createElement('button');checkButton.className='secondary';checkButton.type='button';checkButton.textContent='Vérifier le paiement';checkButton.hidden=true;
    let countries=[];
    try{const options=await request('/subscription/payment-options');countries=rows(options.countries);for(const item of countries)country.add(new Option(item.name+' ('+item.code+')',item.code));}
    catch(error){paymentStatus.textContent='Catalogue Mobile Money indisponible. Le paiement par carte reste proposé.';}
    function updateNetworks(){network.replaceChildren();const selected=countries.find(item=>item.code===country.value);for(const operator of (selected?.operators||[]))network.add(new Option(operator.name,operator.code));}
    country.addEventListener('change',updateNetworks);if(countries.length)updateNetworks();
    function updateMethod(){const mobile=method.value==='momo';countryWrap.hidden=!mobile;networkWrap.hidden=!mobile;if(mobile&&!countries.length){submit.disabled=true;paymentStatus.textContent='Aucun opérateur Mobile Money n’est disponible actuellement.';}else submit.disabled=false;}
    method.addEventListener('change',updateMethod);updateMethod();
    form.append(methodWrap,countryWrap,networkWrap,phoneWrap,submit);
    let pendingId=sessionStorage.getItem('ramia_pending_payment_id')||'';
    try{const pending=await request('/subscription/payments/pending');if(pending.id){pendingId=pending.id;sessionStorage.setItem('ramia_pending_payment_id',pendingId);if(pending.method)method.value=pending.method;updateMethod();if(pending.country_code){if(!Array.from(country.options).some(option=>option.value===pending.country_code))country.add(new Option(pending.country_code,pending.country_code));country.value=pending.country_code;updateNetworks();}if(pending.network){if(!Array.from(network.options).some(option=>option.value===pending.network))network.add(new Option(pending.network,pending.network));network.value=pending.network;}}else{pendingId='';sessionStorage.removeItem('ramia_pending_payment_id');}}catch(error){}
    function showResult(result){
      if(result.method)method.value=result.method;updateMethod();
      if(result.country_code){if(!Array.from(country.options).some(option=>option.value===result.country_code))country.add(new Option(result.country_code,result.country_code));country.value=result.country_code;updateNetworks();}
      if(result.network){if(!Array.from(network.options).some(option=>option.value===result.network))network.add(new Option(result.network,result.network));network.value=result.network;}
      paymentStatus.textContent=result.needs_support?'Cette ancienne demande de paiement ne peut pas être relancée automatiquement. Vérifie son statut ou contacte le support.':'Paiement '+result.id+' · état : '+result.status+(result.retry_required?' · relance nécessaire : saisis à nouveau les mêmes informations':'');
      const safeCheckout=!!result.checkout_url&&validSasPayUrl(result.checkout_url);checkoutLink.hidden=!safeCheckout;checkoutLink.href=safeCheckout?result.checkout_url:'#';checkoutLink.textContent=safeCheckout?'Ouvrir la page sécurisée SasPay':'';if(result.checkout_url&&!safeCheckout)paymentStatus.textContent='Lien de paiement refusé : domaine SasPay inattendu.';
      if(result.status==='SUCCESS'){sessionStorage.removeItem('ramia_pending_payment_id');pendingId='';method.disabled=false;updateMethod();submit.disabled=false;submit.textContent='Continuer vers le paiement';checkButton.hidden=true;paymentStatus.textContent='Paiement confirmé par SasPay. Ton abonnement PRO est actif.';request('/subscription').then(value=>{summary.textContent='Abonnement mis à jour\\n'+JSON.stringify(value,null,2);}).catch(()=>{});}
      else if(['FAILED','CANCELLED','EXPIRED'].includes(result.status)){sessionStorage.removeItem('ramia_pending_payment_id');pendingId='';method.disabled=false;updateMethod();submit.disabled=false;submit.textContent='Continuer vers le paiement';checkButton.hidden=true;paymentStatus.textContent='Paiement '+result.status.toLowerCase()+'. Tu peux créer une nouvelle demande.';}
      else if(result.status==='PENDING'&&!result.retry_required){method.disabled=true;country.disabled=true;network.disabled=true;submit.disabled=true;checkButton.hidden=false;submit.textContent='Paiement déjà en cours';}
      else if(result.retry_required){method.disabled=true;country.disabled=true;network.disabled=true;submit.disabled=false;submit.textContent='Relancer la création du paiement';checkButton.hidden=true;}
    }
    async function checkStatus(){if(!pendingId)return;checkButton.disabled=true;try{const result=await request('/subscription/payments/'+encodeURIComponent(pendingId));showResult(result);}catch(error){paymentStatus.textContent=error.message;}finally{checkButton.disabled=false;}}
    checkButton.addEventListener('click',checkStatus);
    if(pendingId){paymentStatus.textContent='Vérification du paiement précédent…';checkStatus();}
    form.addEventListener('submit',async event=>{
      event.preventDefault();if(method.value==='momo'&&(!country.value||!network.value)){paymentStatus.textContent='Choisis un pays et un opérateur.';return;}
      const payload={method:method.value,phone:phone.value.trim()};if(method.value==='momo'){payload.country_code=country.value;payload.network=network.value;}
      submit.disabled=true;paymentStatus.textContent='Contact sécurisé avec SasPay…';
      try{
        let result;
        if(pendingId){
          const current=await request('/subscription/payments/'+encodeURIComponent(pendingId));
          if(current.status==='PENDING'&&current.retry_required)result=await request('/subscription/payments/'+encodeURIComponent(pendingId)+'/retry',jsonBody(payload));
          else if(current.status==='PENDING'||current.status==='SUCCESS'){showResult(current);return;}
          else{sessionStorage.removeItem('ramia_pending_payment_id');pendingId='';result=await request('/payments/init',jsonBody(payload));}
        }else result=await request('/payments/init',jsonBody(payload));
        pendingId=result.id||pendingId;if(pendingId)sessionStorage.setItem('ramia_pending_payment_id',pendingId);
        showResult(result);
      }catch(error){paymentStatus.textContent=error.message;submit.disabled=false;}
    });
    section.append(heading,note,form,paymentStatus,checkoutLink,checkButton);content.append(section);
  }
  async function renderProfile(){const data=await request('/me');const card=document.createElement('article');card.className='card';card.textContent=`Profil RAM IA\n${data.name||''}\n@${data.username||''}\n${data.email||''}\nÉtat : ${data.account_status||'—'}`;content.append(card);}
  if(access)showApp().catch(()=>clearSession());
})();
