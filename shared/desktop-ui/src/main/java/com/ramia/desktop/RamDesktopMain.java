package com.ramia.desktop;

import javax.swing.*;
import java.awt.*;
import java.awt.geom.Path2D;
import java.awt.event.*;
import javax.sound.sampled.*;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.net.URI;
import java.time.*;
import java.util.*;
import java.util.List;

/** Shared RAM IA desktop experience. Windows and macOS launch this same client. */
public final class RamDesktopMain {
    private static final Color BG=new Color(7,11,18), PANEL=new Color(16,25,37), CYAN=new Color(69,221,244), GREEN=new Color(149,255,182), MUTED=new Color(133,160,174);
    private final JFrame frame=new JFrame("RAM IA");
    private final DesktopApi api;
    private final JTextArea transcript=new JTextArea();
    private final JTextField message=new JTextField();
    private final JLabel status=new JLabel("Connecte-toi pour commencer.");
    private final JLabel identity=new JLabel("RAM IA  ·  ASSISTANT MULTIPLATEFORME");
    private final JLabel usage=new JLabel(" ");
    private final JPanel content=new JPanel(new BorderLayout(12,12));
    private final JPanel appRoot=new JPanel(new BorderLayout());
    private final SystemActions systemActions=SystemActions.current();
    private JarvisVisual jarvisVisual;
    private String conversationId="";
    private volatile boolean busy;
    private volatile TargetDataLine activeMicrophone;
    private volatile java.util.concurrent.atomic.AtomicBoolean activeCaptureDiscard;
    private volatile boolean voiceTranscribing;
    private volatile long voiceSessionGeneration;
    private volatile boolean voiceOutputEnabled;
    private javax.swing.Timer notificationTimer;

    private RamDesktopMain(){String base=System.getenv().getOrDefault("RAMIA_API_BASE_URL","https://api.ramia.invalid");api=new DesktopApi(base);build();}
    public static void main(String[] args){SwingUtilities.invokeLater(()->new RamDesktopMain().showLogin());}
    private void build(){
        frame.setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);frame.addWindowListener(new WindowAdapter(){@Override public void windowClosing(WindowEvent e){cancelMicrophone();if(notificationTimer!=null)notificationTimer.stop();}});frame.setMinimumSize(new Dimension(900,620));frame.setSize(1120,760);frame.setLocationRelativeTo(null);
        JPanel root=appRoot;root.setBackground(BG);root.setBorder(BorderFactory.createEmptyBorder(18,20,18,20));
        JPanel header=new JPanel(new BorderLayout());header.setOpaque(false);identity.setForeground(CYAN);identity.setFont(new Font(Font.MONOSPACED,Font.BOLD,15));header.add(identity,BorderLayout.WEST);usage.setForeground(GREEN);header.add(usage,BorderLayout.EAST);root.add(header,BorderLayout.NORTH);
        JPanel nav=new JPanel();nav.setOpaque(false);nav.setLayout(new BoxLayout(nav,BoxLayout.Y_AXIS));nav.setBorder(BorderFactory.createEmptyBorder(24,0,0,14));
        for(String item:List.of("Assistant","Historique","Tâches","Automatisations","Notifications","Mémoires","Vision","Web Agent","Profil","Abonnement","Paramètres")){JButton b=button(item);b.setAlignmentX(Component.LEFT_ALIGNMENT);b.addActionListener(e->navigate(item));nav.add(b);nav.add(Box.createVerticalStrut(7));}
        root.add(nav,BorderLayout.WEST);content.setBackground(BG);content.setBorder(BorderFactory.createEmptyBorder(24,10,0,0));root.add(content,BorderLayout.CENTER);frame.setContentPane(root);showAssistant();
    }
    private JButton button(String text){JButton b=new JButton(text);b.setForeground(GREEN);b.setBackground(PANEL);b.setFocusPainted(false);b.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(new Color(34,57,70)),BorderFactory.createEmptyBorder(10,14,10,14)));return b;}
    private void showLogin(){cancelMicrophone();voiceSessionGeneration++;message.setText("");conversationId="";transcript.setText("");voiceOutputEnabled=false;if(notificationTimer!=null){notificationTimer.stop();notificationTimer=null;}JPanel p=new JPanel(new GridBagLayout());p.setBackground(BG);GridBagConstraints c=new GridBagConstraints();c.gridx=0;c.gridy=0;c.insets=new Insets(7,8,7,8);c.fill=GridBagConstraints.HORIZONTAL;c.weightx=1;
        JLabel title=new JLabel("RAM IA",SwingConstants.CENTER);title.setForeground(CYAN);title.setFont(new Font(Font.MONOSPACED,Font.BOLD,30));p.add(title,c);c.gridy++;
        JLabel intro=new JLabel("Connecte-toi pour retrouver ton assistant.",SwingConstants.CENTER);intro.setForeground(GREEN);p.add(intro,c);c.gridy++;
        JTextField base=new JTextField(System.getenv().getOrDefault("RAMIA_API_BASE_URL","https://api.ramia.invalid"),32);p.add(labeled("URL HTTPS de l’API",base),c);c.gridy++;
        JTextField email=new JTextField(28);p.add(labeled("Adresse email",email),c);c.gridy++;
        JPasswordField password=new JPasswordField(28);p.add(labeled("Mot de passe",password),c);c.gridy++;
        JTextField name=new JTextField(28),username=new JTextField(28),code=new JTextField(28);JLabel message=new JLabel(" ");message.setForeground(CYAN);
        JButton login=button("Se connecter"),register=button("Créer un compte"),verify=button("Vérifier l’email"),resend=button("Renvoyer le code"),forgot=button("Mot de passe oublié");
        JPanel actions=new JPanel(new FlowLayout());actions.setOpaque(false);for(JButton b:List.of(login,register,verify,resend,forgot))actions.add(b);p.add(actions,c);c.gridy++;p.add(labeled("Nom (inscription)",name),c);c.gridy++;p.add(labeled("Nom d’utilisateur",username),c);c.gridy++;p.add(labeled("Code email",code),c);c.gridy++;p.add(message,c);
        login.addActionListener(e->run(message,()->{api.setBase(base.getText());api.login(email.getText().trim(),new String(password.getPassword()));return "Connexion réussie. La session restera en mémoire jusqu’à la fermeture de l’application.";},this::enter));
        register.addActionListener(e->run(message,()->{api.setBase(base.getText());api.register(name.getText().trim(),username.getText().trim(),email.getText().trim(),new String(password.getPassword()));return "Compte créé. Saisis le code envoyé par email.";}));
        verify.addActionListener(e->run(message,()->{api.setBase(base.getText());api.verify(email.getText().trim(),code.getText().trim());return "Email vérifié. Connecte-toi pour continuer.";}));
        resend.addActionListener(e->run(message,()->{api.setBase(base.getText());api.resend(email.getText().trim());return "Si le compte attend une vérification, un nouveau code a été envoyé.";}));
        forgot.addActionListener(e->{
            String target=email.getText().trim();if(target.isEmpty()){message.setText("Saisis d’abord l’adresse email du compte.");return;}
            run(message,()->{api.setBase(base.getText());api.forgotPassword(target);return "Si un compte vérifié correspond à cette adresse et si l’e-mail est disponible, un code a été envoyé.";},()->{
                JTextField resetCode=new JTextField(12);JPasswordField newPassword=new JPasswordField(20);JPanel recovery=new JPanel(new GridLayout(0,1,6,6));recovery.add(labeled("Code reçu par email",resetCode));recovery.add(labeled("Nouveau mot de passe (12 caractères minimum)",newPassword));
                if(JOptionPane.showConfirmDialog(frame,recovery,"Réinitialiser le mot de passe",JOptionPane.OK_CANCEL_OPTION,JOptionPane.PLAIN_MESSAGE)==JOptionPane.OK_OPTION)
                    run(message,()->{api.resetPassword(target,resetCode.getText().trim(),new String(newPassword.getPassword()));password.setText("");return "Mot de passe modifié. Connecte-toi avec le nouveau mot de passe.";});
            });
        });

        frame.setContentPane(p);frame.revalidate();frame.repaint();
    }
    private JPanel labeled(String label,JComponent field){JPanel p=new JPanel(new BorderLayout(4,4));p.setOpaque(false);JLabel l=new JLabel(label);l.setForeground(MUTED);field.setBackground(PANEL);field.setForeground(GREEN);if(field instanceof javax.swing.text.JTextComponent t)t.setCaretColor(CYAN);p.add(l,BorderLayout.NORTH);p.add(field,BorderLayout.CENTER);return p;}
    private void enter(){voiceSessionGeneration++;message.setText("");conversationId="";transcript.setText("");showAssistant();refreshUsage();}
    private void showAssistant(){
        frame.setContentPane(appRoot);content.removeAll();
        JPanel hero=new JPanel();hero.setOpaque(false);hero.setLayout(new BoxLayout(hero,BoxLayout.Y_AXIS));
        JarvisVisual orb=new JarvisVisual();jarvisVisual=orb;orb.setAlignmentX(Component.CENTER_ALIGNMENT);orb.setPreferredSize(new Dimension(390,390));orb.setMaximumSize(new Dimension(460,460));
        JLabel subtitle=new JLabel("RAM IA · ASSISTANT INTELLIGENT",SwingConstants.CENTER);subtitle.setForeground(new Color(115,190,230));subtitle.setFont(new Font(Font.MONOSPACED,Font.PLAIN,10));subtitle.setAlignmentX(Component.CENTER_ALIGNMENT);
        JButton newConversation=button("Nouvelle conversation");newConversation.setAlignmentX(Component.CENTER_ALIGNMENT);newConversation.addActionListener(e->{if(busy||voiceTranscribing){status.setText("Attends la fin de la réponse avant de créer une conversation.");return;}conversationId="";transcript.setText("RAM IA\nNouvelle conversation prête.\n\n");status.setText("Nouvelle conversation.");});
        hero.add(Box.createVerticalStrut(4));hero.add(orb);hero.add(Box.createVerticalStrut(5));hero.add(subtitle);hero.add(Box.createVerticalStrut(8));hero.add(newConversation);hero.add(Box.createVerticalStrut(15));
        content.add(hero,BorderLayout.NORTH);
        transcript.setEditable(false);transcript.setLineWrap(true);transcript.setWrapStyleWord(true);transcript.setBackground(BG);transcript.setForeground(GREEN);transcript.setFont(new Font(Font.SANS_SERIF,Font.PLAIN,15));if(conversationId.isBlank()&&transcript.getText().isBlank())transcript.setText("RAM IA\nLes conversations sont envoyées au backend configuré.\n\n");
        JScrollPane scroll=new JScrollPane(transcript);scroll.setBorder(BorderFactory.createLineBorder(new Color(34,57,70)));scroll.getViewport().setBackground(BG);content.add(scroll,BorderLayout.CENTER);
        JPanel send=new JPanel(new BorderLayout(8,0));send.setOpaque(false);message.setBackground(PANEL);message.setForeground(GREEN);message.setCaretColor(CYAN);message.setFont(new Font(Font.SANS_SERIF,Font.PLAIN,15));
        JButton voiceInput=button("Parler"),voiceOutput=button(voiceOutputEnabled?"Voix RAM : activée":"Voix RAM : désactivée"),sendButton=button("Envoyer");
        voiceInput.addActionListener(e->toggleVoiceCapture(voiceInput));
        voiceOutput.addActionListener(e->{voiceOutputEnabled=!voiceOutputEnabled;voiceOutput.setText(voiceOutputEnabled?"Voix RAM : activée":"Voix RAM : désactivée");if(!voiceOutputEnabled)status.setText("Lecture vocale désactivée.");});
        JPanel controls=new JPanel(new FlowLayout(FlowLayout.RIGHT,5,0));controls.setOpaque(false);controls.add(voiceInput);controls.add(voiceOutput);controls.add(sendButton);
        send.add(message,BorderLayout.CENTER);send.add(controls,BorderLayout.EAST);JPanel south=new JPanel(new BorderLayout(4,4));south.setOpaque(false);south.add(status,BorderLayout.NORTH);south.add(send,BorderLayout.SOUTH);content.add(south,BorderLayout.SOUTH);sendButton.addActionListener(e->send());message.addActionListener(e->send());status.setForeground(MUTED);content.revalidate();content.repaint();
    }
    /** Reproduction Swing du double anneau bleu/cyan et de l'onde Jarvis de référence. */
    private static final class JarvisVisual extends JPanel {
        private double phase=0;
        private volatile double energy=0.24;
        private final javax.swing.Timer animationTimer;
        JarvisVisual(){setOpaque(false);animationTimer=new javax.swing.Timer(35,e->{phase+=0.075;repaint();});}
        @Override public void addNotify(){super.addNotify();animationTimer.start();}
        @Override public void removeNotify(){animationTimer.stop();super.removeNotify();}
        void setEnergy(double value){energy=Math.max(0.12,Math.min(1.0,value));repaint();}
        @Override protected void paintComponent(Graphics raw){
            super.paintComponent(raw);Graphics2D g=(Graphics2D)raw.create();g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            int s=Math.min(getWidth(),getHeight()),cx=getWidth()/2,cy=getHeight()/2;double scale=s/390.0;double breathe=1.0+Math.sin(phase*.34)*.025;int outer=(int)(165*scale*breathe),inner=(int)(122*scale);
            g.setPaint(new RadialGradientPaint(new Point(cx,cy),outer*1.35f,new float[]{0f,.58f,1f},new Color[]{new Color(0,100,255,100),new Color(0,45,160,55),new Color(0,0,0,0)}));g.fillOval(cx-(int)(outer*1.35),cy-(int)(outer*1.35),(int)(outer*2.7),(int)(outer*2.7));
            g.setStroke(new BasicStroke(Math.max(7,(float)(outer*.19)),BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));g.setPaint(new GradientPaint(cx-outer,cy-outer,new Color(0,65,190),cx+outer,cy+outer,new Color(0,135,255)));g.drawOval(cx-outer,cy-outer,outer*2,outer*2);
            g.setPaint(new RadialGradientPaint(new Point(cx,cy),inner,new float[]{0f,.42f,1f},new Color[]{new Color(0,100,255),new Color(0,28,83),Color.BLACK}));g.fillOval(cx-inner,cy-inner,inner*2,inner*2);
            g.setStroke(new BasicStroke(Math.max(2,(float)(scale*2.2))));g.setColor(new Color(20,225,255,180));g.drawOval(cx-inner,cy-inner,inner*2,inner*2);
            g.setPaint(new RadialGradientPaint(new Point(cx,cy),inner*.82f,new float[]{0f,1f},new Color[]{new Color(0,125,255,95),new Color(0,80,255,0)}));g.fillOval(cx-(int)(inner*.82),cy-(int)(inner*.82),(int)(inner*1.64),(int)(inner*1.64));
            int width=(int)(inner*1.72),left=cx-width/2,base=cy;g.setStroke(new BasicStroke(Math.max(1,(float)scale)));
            for(int layer=0;layer<7;layer++){Path2D path=new Path2D.Double();for(int i=0;i<=260;i++){double x=i/260.0;double a=Math.exp(-Math.pow((x-.39)/.045,2)),b=Math.exp(-Math.pow((x-.62)/.10,2));double envelope=.05+.95*a+.45*b;double wave=Math.sin(x*34+phase+layer*.18)*.20+Math.sin(x*68-phase*1.3+layer*.18)*.08;double y=base-(inner*.34)*envelope*(.7+wave)*(0.55+energy*1.25);if(i==0)path.moveTo(left+x*width,y);else path.lineTo(left+x*width,y);}g.setColor(new Color(35,220,255,Math.max(35,145-layer*13)));g.setStroke(new BasicStroke(Math.max(1,(float)(scale*(.65+layer*.12)))));g.draw(path);}
            g.setColor(new Color(30,210,255,100));g.setStroke(new BasicStroke(1));g.drawLine(left,base,left+width,base);
            String welcome="Bonjour, comment puis-je vous aider ?";g.setFont(new Font(Font.SANS_SERIF,Font.PLAIN,Math.max(10,(int)(11*scale))));g.setColor(new Color(235,248,255,235));FontMetrics fm=g.getFontMetrics();g.drawString(welcome,cx-fm.stringWidth(welcome)/2,cy+(int)(inner*.62));g.dispose();
        }
    }
    private void send(){
        String text=message.getText().trim();if(text.isEmpty()||busy)return;String turnConversationId=conversationId;message.setText("");append("TOI",text);status.setText("RAM comprend la demande…");busy=true;if(jarvisVisual!=null)jarvisVisual.setEnergy(.38);
        new SwingWorker<Map<String,Object>,Void>(){
            protected Map<String,Object> doInBackground()throws Exception{return api.agentTurn(text,turnConversationId);}
            protected void done(){busy=false;try{
                Map<String,Object> r=get();String answer=Objects.toString(r.getOrDefault("content","Réponse vide du serveur."));append("RAM",answer);conversationId=Objects.toString(r.get("conversation_id"),conversationId);
                Object u=r.get("usage");if(u instanceof Map<?,?> m)usage.setText("PLAN "+Objects.toString(m.get("plan"),"—")+"  ·  "+Objects.toString(m.get("used"),"—")+" / "+Objects.toString(m.get("limit"),"—"));
                Object actions=r.get("actions");if(actions instanceof List<?> a&&!a.isEmpty())offerActions(a,text);status.setText("Je suis là si tu as besoin.");
                if(voiceOutputEnabled&&!answer.isBlank()){if(jarvisVisual!=null)jarvisVisual.setEnergy(.9);new SwingWorker<String,Void>(){protected String doInBackground()throws Exception{return systemActions.speak(answer);}protected void done(){if(jarvisVisual!=null)jarvisVisual.setEnergy(.22);try{status.setText(get());}catch(Exception e){status.setText("Voix locale indisponible : "+error(e));}}}.execute();}else if(jarvisVisual!=null)jarvisVisual.setEnergy(.22);
            }catch(Exception ex){showError(ex);}}
        }.execute();
    }
    private void stopMicrophone(){
        TargetDataLine line=activeMicrophone;
        if(line!=null){activeMicrophone=null;try{line.stop();}catch(Exception ignored){}try{line.close();}catch(Exception ignored){}}
    }
    private void cancelMicrophone(){
        java.util.concurrent.atomic.AtomicBoolean discard=activeCaptureDiscard;
        if(discard!=null)discard.set(true);
        stopMicrophone();if(jarvisVisual!=null)jarvisVisual.setEnergy(.22);
    }
    private void toggleVoiceCapture(JButton control){
        if(voiceTranscribing)return;
        if(activeMicrophone!=null){voiceTranscribing=true;control.setEnabled(false);stopMicrophone();if(jarvisVisual!=null)jarvisVisual.setEnergy(.35);control.setText("Transcription…");status.setText("Transcription de ta voix…");return;}
        if(!api.connected()){status.setText("Connecte-toi avant d’utiliser la voix.");return;}
        if(JOptionPane.showConfirmDialog(frame,"RAM IA va utiliser ton microphone. L’audio sera envoyé au backend RAM IA puis au fournisseur de transcription configuré. RAM IA ne conserve pas le fichier audio. Continuer ?","Autoriser le microphone",JOptionPane.YES_NO_OPTION,JOptionPane.QUESTION_MESSAGE)!=JOptionPane.YES_OPTION)return;
        try{
            MicCapture mic=openMicrophone();AudioFormat format=mic.format();TargetDataLine line=mic.line();
            line.start();activeMicrophone=line;java.util.concurrent.atomic.AtomicBoolean discard=new java.util.concurrent.atomic.AtomicBoolean(false);activeCaptureDiscard=discard;long generation=voiceSessionGeneration;control.setText("Arrêter");if(jarvisVisual!=null)jarvisVisual.setEnergy(.95);status.setText("Je t’écoute… clique sur Arrêter lorsque tu as terminé.");
            Thread capture=new Thread(()->{
                ByteArrayOutputStream pcm=new ByteArrayOutputStream();byte[] buffer=new byte[4096];
                try{
                    while(activeMicrophone==line&&line.isOpen()){
                        int count=line.read(buffer,0,buffer.length);
                        if(count>0){
                            double sum=0;int samples=count/2;
                            for(int i=0;i+1<count;i+=2){int sample=(short)((buffer[i]&0xff)|(buffer[i+1]<<8));sum+=(double)sample*sample;}
                            double rms=samples==0?0:Math.sqrt(sum/samples)/32768.0;
                            if(jarvisVisual!=null)jarvisVisual.setEnergy(0.18+Math.min(1.0,rms*6.0)*0.82);
                            pcm.write(buffer,0,count);if(pcm.size()>=8*1024*1024-44)break;
                        }
                    }
                }catch(Exception ignored){}finally{try{line.stop();}catch(Exception ignored){}try{line.close();}catch(Exception ignored){}if(activeMicrophone==line)activeMicrophone=null;if(activeCaptureDiscard==discard)activeCaptureDiscard=null;}
                if(discard.get()){SwingUtilities.invokeLater(()->{voiceTranscribing=false;control.setEnabled(true);control.setText("Parler");if(jarvisVisual!=null)jarvisVisual.setEnergy(.22);});return;}
                byte[] raw=pcm.toByteArray();
                if(raw.length<16000){SwingUtilities.invokeLater(()->{voiceTranscribing=false;control.setEnabled(true);control.setText("Parler");status.setText("Capture trop courte. Réessaie.");if(jarvisVisual!=null)jarvisVisual.setEnergy(.22);});return;}
                voiceTranscribing=true;byte[] wav=toWav(raw,(int)format.getSampleRate(),1,16);
                new SwingWorker<String,Void>(){protected String doInBackground()throws Exception{return api.transcribeSpeech(wav);}protected void done(){voiceTranscribing=false;control.setEnabled(true);control.setText("Parler");if(jarvisVisual!=null)jarvisVisual.setEnergy(.22);if(generation!=voiceSessionGeneration)return;try{String transcriptText=get();message.setText(transcriptText);status.setText("Transcription prête. Relis-la puis appuie sur Envoyer.");message.requestFocusInWindow();}catch(Exception e){status.setText("Transcription impossible : "+error(e));}}}.execute();
            },"ramia-microphone-capture");
            capture.setDaemon(true);capture.start();
        }catch(Exception e){activeMicrophone=null;voiceTranscribing=false;control.setEnabled(true);control.setText("Parler");if(jarvisVisual!=null)jarvisVisual.setEnergy(.22);status.setText("Microphone indisponible : "+error(e));}
    }
    private record MicCapture(TargetDataLine line,AudioFormat format){}
    private static MicCapture openMicrophone()throws Exception{
        Exception last=null;
        for(float rate:new float[]{44100f,48000f,16000f}){
            AudioFormat format=new AudioFormat(rate,16,1,true,false);
            try{TargetDataLine line=(TargetDataLine)AudioSystem.getLine(new DataLine.Info(TargetDataLine.class,format));line.open(format);return new MicCapture(line,format);}
            catch(Exception error){last=error;}
        }
        throw new UnsupportedOperationException("Aucun format micro PCM pris en charge (44,1/48/16 kHz).",last);
    }
    private static byte[] toWav(byte[] pcm,int sampleRate,int channels,int bits)throws java.io.IOException{
        ByteArrayOutputStream out=new ByteArrayOutputStream(pcm.length+44);int byteRate=sampleRate*channels*bits/8,blockAlign=channels*bits/8;
        out.write("RIFF".getBytes(java.nio.charset.StandardCharsets.US_ASCII));writeLe(out,36+pcm.length,4);out.write("WAVEfmt ".getBytes(java.nio.charset.StandardCharsets.US_ASCII));writeLe(out,16,4);writeLe(out,1,2);writeLe(out,channels,2);writeLe(out,sampleRate,4);writeLe(out,byteRate,4);writeLe(out,blockAlign,2);writeLe(out,bits,2);out.write("data".getBytes(java.nio.charset.StandardCharsets.US_ASCII));writeLe(out,pcm.length,4);out.write(pcm);return out.toByteArray();
    }
    private static void writeLe(ByteArrayOutputStream out,int value,int bytes){for(int i=0;i<bytes;i++)out.write((value>>(8*i))&0xff);}

    private void append(String who,String text){transcript.append(who+"\n"+text+"\n\n");transcript.setCaretPosition(transcript.getDocument().getLength());}
    private void offerActions(List<?> proposals,String userRequest){Thread worker=new Thread(()->{for(Object value:proposals){Map<String,Object> proposal=Json.obj(value);String action=Objects.toString(proposal.get("action"),"");Map<String,Object> params=Json.obj(proposal.get("params"));Map<String,Object> step=DesktopApi.map("action",action,"params",params,"requires_confirmation",true);Map<String,Object> plan=DesktopApi.map("intent",userRequest,"risk_level","high","steps",List.of(step));String taskId="";String taskIntent=userRequest.length()>500?userRequest.substring(0,500):userRequest;try{taskId=Objects.toString(api.createTask(taskIntent,plan,"HIGH").get("id"),"");}catch(Exception e){String message=error(e);SwingUtilities.invokeLater(()->append("RAM · ACTION",message));continue;}int[] answer={JOptionPane.NO_OPTION};try{SwingUtilities.invokeAndWait(()->answer[0]=JOptionPane.showConfirmDialog(frame,actionDescription(action,params),"Confirmer une action RAM IA",JOptionPane.YES_NO_OPTION,JOptionPane.WARNING_MESSAGE));}catch(Exception e){return;}try{if(answer[0]!=JOptionPane.YES_OPTION){api.confirmTask(taskId,false);SwingUtilities.invokeLater(()->append("RAM","Action annulée. Aucune action n’a été lancée."));continue;}api.confirmTask(taskId,true);String result;String outcome;if("web.browser.mission".equals(action)){Map<String,Object> browser=runBrowserMissionBlocking(Objects.toString(params.get("mission"),""));result=Objects.toString(browser.get("content"),"Mission Web terminée.");outcome="completed".equals(browser.get("status"))?"SUCCEEDED":"REDIRECTED";}else{result=executeLocalAction(action,params);outcome="phone.screen.read".equals(action)?"FAILED":"REDIRECTED";}api.logAction(taskId,action,System.getProperty("os.name"),outcome,result);api.completeTask(taskId);String finalResult=result;SwingUtilities.invokeLater(()->append("RAM · ACTION",finalResult+"\nRésultat enregistré dans Tâches."));}catch(Exception e){String detail=error(e);try{api.logAction(taskId,action,System.getProperty("os.name"),"FAILED",detail);api.completeTask(taskId);}catch(Exception ignored){}SwingUtilities.invokeLater(()->append("RAM · ACTION",detail));}}},"ramia-confirmed-actions");worker.setDaemon(true);worker.start();}
    private String actionDescription(String action,Map<String,Object> p){return switch(action){case "phone.app.open"->"Ouvrir l’application prise en charge : "+p.get("app")+" ?";case "phone.settings.open","phone.settings.open_wifi"->"Ouvrir les réglages système "+p.getOrDefault("section","Wi-Fi")+" ? Tu effectueras toi-même la modification.";case "web.open"->"Ouvrir cette adresse HTTPS dans le navigateur :\n"+p.get("url");case "phone.call.prepare"->"Ouvrir le gestionnaire d’appel avec ce numéro ? RAM ne passera pas l’appel.";case "whatsapp.message.prepare"->"Préparer un message WhatsApp ? Le texte sera prérempli, mais ne sera pas envoyé par RAM.";case "social.post.prepare"->"Copier le brouillon et ouvrir le réseau social ? RAM ne publiera rien.";case "social.comment.prepare"->"Copier le commentaire et ouvrir sa page ? RAM ne publiera rien.";case "phone.screen.read"->"Cette version desktop ne peut pas lire le contenu global de l’écran.";case "web.browser.mission"->"Lancer une mission dans le navigateur distant RAM ? Les actions sensibles demanderont une confirmation supplémentaire.";default->"Action non reconnue : "+action+". Continuer ?";};}
    private String executeLocalAction(String action,Map<String,Object> p)throws Exception{return switch(action){case "phone.app.open"->systemActions.openApp(Objects.toString(p.get("app"),""));case "phone.settings.open_wifi"->systemActions.systemOperations("wifi");case "phone.settings.open"->systemActions.systemOperations(Objects.toString(p.get("section"),"main"));case "web.open"->{String url=Objects.toString(p.get("url"),"");api.validatePublicUrl(url);yield systemActions.openUrl(url);}case "phone.call.prepare"->{String n=Objects.toString(p.get("number"),"");if(!n.matches("[+0-9(). -]{3,32}"))throw new IllegalArgumentException("Numéro absent ou invalide.");if(!Desktop.isDesktopSupported()||!Desktop.getDesktop().isSupported(Desktop.Action.BROWSE))throw new UnsupportedOperationException("Aucun gestionnaire d’appel desktop n’est disponible.");Desktop.getDesktop().browse(URI.create("tel:"+java.net.URLEncoder.encode(n,java.nio.charset.StandardCharsets.UTF_8)));yield "Demande transmise au gestionnaire tel: du système. RAM n’a pas passé l’appel.";}case "whatsapp.message.prepare"->{String phone=Objects.toString(p.get("phone"),"").replaceAll("\\D","");String text=Objects.toString(p.get("text"),"");if(phone.length()<7||phone.length()>15||text.isBlank()||text.length()>4000)throw new IllegalArgumentException("Numéro ou texte WhatsApp invalide.");yield systemActions.openUrl("https://wa.me/"+phone+"?text="+java.net.URLEncoder.encode(text,java.nio.charset.StandardCharsets.UTF_8));}case "social.post.prepare"->{String app=Objects.toString(p.get("platform"),"");String text=Objects.toString(p.get("text"),"");if(text.isBlank()||text.length()>4000)throw new IllegalArgumentException("Brouillon vide ou trop long.");Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new java.awt.datatransfer.StringSelection(text),null);yield systemActions.openUrl(SystemActions.appUrl(app))+" Brouillon copié; vérifie-le et publie toi-même.";}case "social.comment.prepare"->{String url=SystemActions.https(Objects.toString(p.get("url"),""));String text=Objects.toString(p.get("text"),"");if(text.isBlank()||text.length()>4000)throw new IllegalArgumentException("Commentaire vide ou trop long.");Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new java.awt.datatransfer.StringSelection(text),null);yield systemActions.openUrl(url)+" Commentaire copié; colle-le et publie toi-même.";}case "phone.screen.read"->"Lecture globale d’écran indisponible sur Windows/macOS; aucune donnée d’écran n’a été lue.";default->throw new UnsupportedOperationException("Capacité non disponible dans cette version desktop : "+action);};}
    private Map<String,Object> runBrowserMissionBlocking(String mission)throws Exception{
        Map<String,Object> result=api.browserMission(mission);
        while("needs_confirmation".equals(result.get("status"))){
            int[] answer={JOptionPane.NO_OPTION};
            String preview=Objects.toString(result.get("preview"),Objects.toString(result.get("content"),"Autoriser cette action Web ?"));
            SwingUtilities.invokeAndWait(()->answer[0]=JOptionPane.showConfirmDialog(frame,preview,"Confirmation Web RAM IA",JOptionPane.YES_NO_OPTION,JOptionPane.WARNING_MESSAGE));
            boolean approved=answer[0]==JOptionPane.YES_OPTION;
            result=api.confirmBrowser(Objects.toString(result.get("session_id"),""),approved);
            if(!approved)break;
        }
        return result;
    }
    private void navigate(String item){
        if(!"chat".equals(item))voiceSessionGeneration++;
        cancelMicrophone();
        if(notificationTimer!=null){notificationTimer.stop();notificationTimer=null;}
        if("Assistant".equals(item)){showAssistant();return;}
        switch(item){
            case "Historique" -> loadRowsPage(item,api::conversations);
            case "Tâches" -> loadRowsPage(item,api::tasks);
            case "Automatisations" -> showAutomationsPage();
            case "Notifications" -> showNotificationsPage();
            case "Mémoires" -> showMemoriesPage();
            case "Vision" -> showVisionPage();
            case "Web Agent" -> showWebAgentPage();
            case "Profil" -> loadDetailPage(item,api::me);
            case "Abonnement" -> showSubscriptionPage();
            case "Paramètres" -> showSettingsPage();
            default -> status.setText("Page inconnue : "+item);
        }
    }
    private JPanel pagePanel(String heading){
        content.removeAll();
        JPanel page=new JPanel(new BorderLayout(10,10));page.setBackground(BG);
        JLabel title=new JLabel(heading);title.setForeground(CYAN);title.setFont(new Font(Font.MONOSPACED,Font.BOLD,18));
        page.add(title,BorderLayout.NORTH);content.add(page,BorderLayout.CENTER);content.revalidate();content.repaint();return page;
    }
    private void loadRowsPage(String heading,java.util.concurrent.Callable<Map<String,Object>> fetch){
        JPanel page=pagePanel(heading);JLabel state=new JLabel("Chargement…");state.setForeground(MUTED);page.add(state,BorderLayout.CENTER);
        new SwingWorker<Map<String,Object>,Void>(){
            protected Map<String,Object> doInBackground()throws Exception{return fetch.call();}
            protected void done(){try{
                Map<String,Object> result=get();List<Object> rows=Json.arr(result.get("items"));
                JPanel list=new JPanel();list.setBackground(BG);list.setLayout(new BoxLayout(list,BoxLayout.Y_AXIS));
                if(rows.isEmpty()){JLabel empty=new JLabel("Aucun élément enregistré.");empty.setForeground(MUTED);list.add(empty);}
                for(Object value:rows){Map<String,Object> row=Json.obj(value);String summary=Objects.toString(row.getOrDefault("title",row.getOrDefault("name",row.getOrDefault("intent",row.getOrDefault("content",row.getOrDefault("id","Élément"))))));
                    if("Historique".equals(heading)){JButton open=button(summary+"  ·  "+Objects.toString(row.get("updated_at"),""));open.setAlignmentX(Component.LEFT_ALIGNMENT);open.addActionListener(e->openConversation(Objects.toString(row.get("id"),"")));list.add(open);}
                    else {JTextArea detail=new JTextArea(Json.stringify(row));detail.setEditable(false);detail.setLineWrap(true);detail.setWrapStyleWord(true);detail.setBackground(PANEL);detail.setForeground(GREEN);detail.setBorder(BorderFactory.createEmptyBorder(9,10,9,10));detail.setMaximumSize(new Dimension(Integer.MAX_VALUE,110));list.add(detail);list.add(Box.createVerticalStrut(8));}
                }
                page.remove(state);page.add(new JScrollPane(list),BorderLayout.CENTER);page.revalidate();page.repaint();
            }catch(Exception e){state.setText(error(e));}}
        }.execute();
    }
    private void openConversation(String id){
        if(id.isBlank())return;status.setText("Chargement de la conversation…");
        new SwingWorker<Map<String,Object>,Void>(){
            protected Map<String,Object> doInBackground()throws Exception{return api.conversation(id);}
            protected void done(){try{Map<String,Object> data=get();JPanel page=pagePanel(Objects.toString(data.get("title"),"Historique"));JTextArea transcriptView=new JTextArea();transcriptView.setEditable(false);transcriptView.setLineWrap(true);transcriptView.setWrapStyleWord(true);transcriptView.setBackground(BG);transcriptView.setForeground(GREEN);
                for(Object value:Json.arr(data.get("messages"))){Map<String,Object> message=Json.obj(value);transcriptView.append(("user".equals(message.get("role"))?"TOI":"RAM")+"\n"+Objects.toString(message.get("content"),"")+"\n\n");}
                page.add(new JScrollPane(transcriptView),BorderLayout.CENTER);JPanel actions=new JPanel(new FlowLayout(FlowLayout.LEFT));actions.setOpaque(false);JButton back=button("Retour à l’historique"),continueChat=button("Continuer cette conversation");back.addActionListener(e->navigate("Historique"));continueChat.addActionListener(e->{if(busy||voiceTranscribing){status.setText("Attends la fin de la réponse avant de reprendre une conversation.");return;}conversationId=id;transcript.setText("RAM IA\nConversation reprise.\n\n");for(Object value:Json.arr(data.get("messages"))){Map<String,Object> message=Json.obj(value);append("user".equals(message.get("role"))?"TOI":"RAM",Objects.toString(message.get("content"),""));}showAssistant();});actions.add(back);actions.add(continueChat);page.add(actions,BorderLayout.SOUTH);
            }catch(Exception e){status.setText(error(e));}}
        }.execute();
    }
    private void showAutomationsPage(){
        JPanel page=pagePanel("Automatisations");
        JLabel intro=new JLabel("Rappels planifiés par le serveur · abonnement Ultra ou Agent · worker backend requis");intro.setForeground(MUTED);
        JTextField name=new JTextField("Mon rappel"),messageText=new JTextField();
        JComboBox<String> frequency=new JComboBox<>(new String[]{"ONCE","DELAY","DAILY","WEEKLY","MONTHLY"});
        JTextField date=new JTextField(LocalDate.now().plusDays(1).toString()),time=new JTextField("09:00"),delay=new JTextField("30"),monthDay=new JTextField("1");
        JComboBox<String> weekday=new JComboBox<>(new String[]{"Lundi","Mardi","Mercredi","Jeudi","Vendredi","Samedi","Dimanche"});
        JPanel fields=new JPanel(new GridLayout(0,2,8,8));fields.setOpaque(false);
        fields.add(labeled("Nom du rappel",name));fields.add(labeled("Texte à rappeler",messageText));fields.add(labeled("Fréquence",frequency));fields.add(labeled("Date (ONCE)",date));fields.add(labeled("Heure locale (HH:mm)",time));fields.add(labeled("Délai en minutes (DELAY)",delay));fields.add(labeled("Jour de la semaine (WEEKLY)",weekday));fields.add(labeled("Jour du mois (MONTHLY)",monthDay));
        JButton create=button("Créer le rappel");JLabel feedback=new JLabel(" ");feedback.setForeground(MUTED);
        JPanel form=new JPanel(new BorderLayout(8,8));form.setOpaque(false);form.add(intro,BorderLayout.NORTH);form.add(fields,BorderLayout.CENTER);JPanel formBottom=new JPanel(new BorderLayout());formBottom.setOpaque(false);formBottom.add(create,BorderLayout.WEST);formBottom.add(feedback,BorderLayout.CENTER);form.add(formBottom,BorderLayout.SOUTH);
        JPanel list=new JPanel();list.setBackground(BG);list.setLayout(new BoxLayout(list,BoxLayout.Y_AXIS));JScrollPane scroll=new JScrollPane(list);
        JPanel body=new JPanel(new BorderLayout(8,8));body.setOpaque(false);body.add(form,BorderLayout.NORTH);body.add(scroll,BorderLayout.CENTER);page.add(body,BorderLayout.CENTER);
        Runnable[] reload=new Runnable[1];reload[0]=()->{list.removeAll();JLabel loading=new JLabel("Chargement des rappels…");loading.setForeground(MUTED);list.add(loading);list.revalidate();list.repaint();
            new SwingWorker<Map<String,Object>,Void>(){protected Map<String,Object> doInBackground()throws Exception{api.automationAccess();return api.automations();}
                protected void done(){try{Map<String,Object> data=get();list.removeAll();List<Object> rows=Json.arr(data.get("items"));if(rows.isEmpty()){JLabel empty=new JLabel("Aucun rappel programmé.");empty.setForeground(MUTED);list.add(empty);}
                    for(Object value:rows){Map<String,Object> row=Json.obj(value);String id=Objects.toString(row.get("id"),"");String current=Objects.toString(row.get("status"),"");JPanel card=new JPanel(new BorderLayout(6,6));card.setBackground(PANEL);JLabel heading=new JLabel(Objects.toString(row.get("name"),"Rappel"));heading.setForeground(CYAN);JTextArea detail=new JTextArea("État : "+current+"\nProchaine exécution : "+Objects.toString(row.get("next_run"),"—")+"\nDernier résultat : "+Objects.toString(row.get("last_result"),"—"));detail.setEditable(false);detail.setLineWrap(true);detail.setBackground(PANEL);detail.setForeground(GREEN);JPanel actions=new JPanel(new FlowLayout(FlowLayout.LEFT));actions.setOpaque(false);JButton toggle=button(current.equals("ACTIVE")?"Mettre en pause":"Réactiver"),remove=button("Supprimer");toggle.addActionListener(e->run(feedback,()->{api.setAutomationStatus(id,current.equals("ACTIVE")?"PAUSED":"ACTIVE");return "État du rappel mis à jour.";},()->reload[0].run()));remove.addActionListener(e->run(feedback,()->{api.deleteAutomation(id);return "Rappel supprimé.";},()->reload[0].run()));actions.add(toggle);actions.add(remove);card.add(heading,BorderLayout.NORTH);card.add(detail,BorderLayout.CENTER);card.add(actions,BorderLayout.SOUTH);card.setMaximumSize(new Dimension(Integer.MAX_VALUE,170));list.add(card);list.add(Box.createVerticalStrut(8));}
                    list.revalidate();list.repaint();
                }catch(Exception e){list.removeAll();JLabel failed=new JLabel(error(e));failed.setForeground(new Color(255,189,112));list.add(failed);list.revalidate();}}
            }.execute();};
        create.addActionListener(e->{try{
            String f=Objects.toString(frequency.getSelectedItem(),"DAILY");Map<String,Object> trigger=DesktopApi.map("type","SCHEDULE","frequency",f,"time_zone",ZoneId.systemDefault().getId());
            if(f.equals("ONCE")){long epoch=ZonedDateTime.of(LocalDate.parse(date.getText().trim()),LocalTime.parse(time.getText().trim()),ZoneId.systemDefault()).toInstant().toEpochMilli();if(epoch<=System.currentTimeMillis())throw new IllegalArgumentException("La date doit être dans le futur.");trigger.put("at_epoch_millis",epoch);}
            else if(f.equals("DELAY")){int minutes=Integer.parseInt(delay.getText().trim());if(minutes<1||minutes>525600)throw new IllegalArgumentException("Le délai doit être compris entre 1 et 525600 minutes.");trigger.put("delay_minutes",minutes);}
            else {LocalTime local=LocalTime.parse(time.getText().trim());trigger.put("hour",local.getHour());trigger.put("minute",local.getMinute());if(f.equals("WEEKLY"))trigger.put("day_of_week",weekday.getSelectedIndex()+1);if(f.equals("MONTHLY")){int day=Integer.parseInt(monthDay.getText().trim());if(day<1||day>31)throw new IllegalArgumentException("Le jour du mois doit être entre 1 et 31.");trigger.put("day_of_month",day);}}
            String title=name.getText().trim(),bodyText=messageText.getText().trim();if(title.isEmpty()||bodyText.isEmpty()||bodyText.length()>500)throw new IllegalArgumentException("Le nom et le texte du rappel sont obligatoires (500 caractères maximum).");
            Map<String,Object> action=DesktopApi.map("tool","notification.remind","arguments",DesktopApi.map("text",bodyText),"requires_confirmation",false);
            Map<String,Object> payload=DesktopApi.map("name",title,"trigger",trigger,"conditions",List.of(),"actions",List.of(action),"requires_confirmation",false,"failure_policy","STOP");
            create.setEnabled(false);new SwingWorker<Map<String,Object>,Void>(){protected Map<String,Object> doInBackground()throws Exception{return api.createAutomation(payload);}protected void done(){create.setEnabled(true);try{get();feedback.setText("Rappel créé et programmé.");reload[0].run();}catch(Exception ex){feedback.setText(error(ex));}}}.execute();
        }catch(Exception ex){feedback.setText(error(ex));}});
        reload[0].run();
    }
    private void showNotificationsPage(){
        JPanel page=pagePanel("Notifications");JPanel header=new JPanel(new FlowLayout(FlowLayout.LEFT));header.setOpaque(false);JButton refresh=button("Actualiser");header.add(refresh);
        JPanel list=new JPanel();list.setBackground(BG);list.setLayout(new BoxLayout(list,BoxLayout.Y_AXIS));JScrollPane scroll=new JScrollPane(list);
        JPanel body=new JPanel(new BorderLayout(8,8));body.setOpaque(false);body.add(header,BorderLayout.NORTH);body.add(scroll,BorderLayout.CENTER);page.add(body,BorderLayout.CENTER);
        Runnable[] reload=new Runnable[1];reload[0]=()->{list.removeAll();JLabel loading=new JLabel("Chargement des notifications…");loading.setForeground(MUTED);list.add(loading);list.revalidate();list.repaint();
            new SwingWorker<Map<String,Object>,Void>(){protected Map<String,Object> doInBackground()throws Exception{return api.notifications();}
                protected void done(){try{Map<String,Object> data=get();list.removeAll();List<Object> rows=Json.arr(data.get("items"));if(rows.isEmpty()){JLabel empty=new JLabel("Aucun rappel ou notification en attente.");empty.setForeground(MUTED);list.add(empty);}
                    for(Object value:rows){Map<String,Object> row=Json.obj(value);JPanel card=new JPanel(new BorderLayout(6,6));card.setBackground(PANEL);JLabel title=new JLabel(Objects.toString(row.get("title"),"Notification"));title.setForeground(CYAN);JTextArea detail=new JTextArea(Objects.toString(row.get("body"),""));detail.setEditable(false);detail.setLineWrap(true);detail.setWrapStyleWord(true);detail.setBackground(PANEL);detail.setForeground(GREEN);JLabel date=new JLabel(Objects.toString(row.get("created_at"),""));date.setForeground(MUTED);JButton ack=button("Marquer comme lue");ack.addActionListener(e->run(status,()->{api.acknowledgeNotification(Objects.toString(row.get("id"),""));return "Notification traitée.";},()->reload[0].run()));JPanel footer=new JPanel(new BorderLayout());footer.setOpaque(false);footer.add(date,BorderLayout.WEST);footer.add(ack,BorderLayout.EAST);card.add(title,BorderLayout.NORTH);card.add(detail,BorderLayout.CENTER);card.add(footer,BorderLayout.SOUTH);card.setMaximumSize(new Dimension(Integer.MAX_VALUE,180));list.add(card);list.add(Box.createVerticalStrut(8));}
                    list.revalidate();list.repaint();
                }catch(Exception e){list.removeAll();JLabel failed=new JLabel(error(e));failed.setForeground(new Color(255,189,112));list.add(failed);list.revalidate();}}
            }.execute();};
        refresh.addActionListener(e->reload[0].run());reload[0].run();
        notificationTimer=new javax.swing.Timer(30_000,e->reload[0].run());notificationTimer.start();
    }
    private void showMemoriesPage(){
        JPanel page=pagePanel("Mémoires");JPanel top=new JPanel(new BorderLayout(8,0));top.setOpaque(false);JTextField value=new JTextField();value.setToolTipText("Nouvelle mémoire");JButton add=button("Ajouter");top.add(value,BorderLayout.CENTER);top.add(add,BorderLayout.EAST);/* top controls are placed in the page body below */
        JPanel list=new JPanel();list.setBackground(BG);list.setLayout(new BoxLayout(list,BoxLayout.Y_AXIS));JScrollPane listScroll=new JScrollPane(list);
        JPanel body=new JPanel(new BorderLayout(8,8));body.setOpaque(false);body.add(top,BorderLayout.NORTH);body.add(listScroll,BorderLayout.CENTER);page.add(body,BorderLayout.CENTER);
        Runnable[] reload=new Runnable[1];reload[0]=()->{list.removeAll();JLabel loading=new JLabel("Chargement des mémoires…");loading.setForeground(MUTED);list.add(loading);list.revalidate();list.repaint();
            new SwingWorker<Map<String,Object>,Void>(){protected Map<String,Object> doInBackground()throws Exception{return api.memories();}
                protected void done(){try{Map<String,Object> data=get();list.removeAll();List<Object> rows=Json.arr(data.get("items"));if(rows.isEmpty()){JLabel empty=new JLabel("Aucune mémoire enregistrée.");empty.setForeground(MUTED);list.add(empty);}
                    for(Object entry:rows){Map<String,Object> memory=Json.obj(entry);String id=Objects.toString(memory.get("id"),"");JTextArea editor=new JTextArea(Objects.toString(memory.get("content"),""),3,40);editor.setLineWrap(true);editor.setWrapStyleWord(true);editor.setBackground(PANEL);editor.setForeground(GREEN);
                        JPanel card=new JPanel(new BorderLayout(6,6));card.setBackground(BG);JPanel buttons=new JPanel(new FlowLayout(FlowLayout.LEFT));buttons.setOpaque(false);JButton save=button("Enregistrer"),remove=button("Supprimer");save.addActionListener(e->run(status,()->{api.updateMemory(id,editor.getText());return "Mémoire mise à jour.";},(Runnable)null));remove.addActionListener(e->run(status,()->{api.deleteMemory(id);return "Mémoire supprimée.";},()->reload[0].run()));buttons.add(save);buttons.add(remove);card.add(editor,BorderLayout.CENTER);card.add(buttons,BorderLayout.SOUTH);card.setMaximumSize(new Dimension(Integer.MAX_VALUE,150));list.add(card);list.add(Box.createVerticalStrut(8));}
                    list.revalidate();list.repaint();
                }catch(Exception e){list.removeAll();JLabel failed=new JLabel(error(e));failed.setForeground(new Color(255,189,112));list.add(failed);list.revalidate();}}
            }.execute();};
        add.addActionListener(e->{String text=value.getText().trim();if(text.isEmpty())return;add.setEnabled(false);new SwingWorker<Map<String,Object>,Void>(){protected Map<String,Object> doInBackground()throws Exception{return api.addMemory(text);}protected void done(){add.setEnabled(true);try{get();value.setText("");reload[0].run();}catch(Exception ex){status.setText(error(ex));}}}.execute();});
        reload[0].run();
    }
    private void showVisionPage(){
        JPanel page=pagePanel("Vision");JPanel controls=new JPanel(new BorderLayout(8,8));controls.setOpaque(false);JTextField question=new JTextField("Analyse cette image et décris ce qui est visible.");JButton choose=button("Choisir une image et analyser");JLabel selected=new JLabel("Aucune image sélectionnée.");selected.setForeground(MUTED);controls.add(question,BorderLayout.NORTH);controls.add(selected,BorderLayout.CENTER);controls.add(choose,BorderLayout.SOUTH);JTextArea result=new JTextArea();result.setEditable(false);result.setLineWrap(true);result.setWrapStyleWord(true);result.setBackground(BG);result.setForeground(GREEN);JPanel body=new JPanel(new BorderLayout(8,8));body.setOpaque(false);body.add(controls,BorderLayout.NORTH);body.add(new JScrollPane(result),BorderLayout.CENTER);page.add(body,BorderLayout.CENTER);
        choose.addActionListener(e->{JFileChooser chooser=new JFileChooser();if(chooser.showOpenDialog(frame)!=JFileChooser.APPROVE_OPTION)return;File file=chooser.getSelectedFile();String name=file.getName().toLowerCase(Locale.ROOT);String mime=name.endsWith(".png")?"image/png":(name.endsWith(".webp")?"image/webp":(name.endsWith(".jpg")||name.endsWith(".jpeg")?"image/jpeg":""));
            if(mime.isEmpty()||file.length()>8L*1024*1024){status.setText("Choisis une image JPEG, PNG ou WebP de 8 Mo maximum.");return;}
            if(JOptionPane.showConfirmDialog(frame,"Cette image sera envoyée au backend pour analyse. Continuer ?","Consentement Vision",JOptionPane.YES_NO_OPTION)!=JOptionPane.YES_OPTION)return;
            choose.setEnabled(false);selected.setText(file.getName());result.setText("Analyse en cours…");
            new SwingWorker<Map<String,Object>,Void>(){protected Map<String,Object> doInBackground()throws Exception{return api.analyzeVision(Base64.getEncoder().encodeToString(java.nio.file.Files.readAllBytes(file.toPath())),mime,question.getText());}
                protected void done(){choose.setEnabled(true);try{result.setText(Json.stringify(get()));}catch(Exception ex){result.setText(error(ex));}}}.execute();
        });
    }
    private void showWebAgentPage(){
        JPanel page=pagePanel("Web Agent");JTextArea mission=new JTextArea(4,50);mission.setLineWrap(true);mission.setWrapStyleWord(true);mission.setBackground(PANEL);mission.setForeground(GREEN);mission.setText("Recherche des informations utiles sur le Web…");JButton start=button("Démarrer la mission");JTextArea output=new JTextArea();output.setEditable(false);output.setLineWrap(true);output.setWrapStyleWord(true);output.setBackground(BG);output.setForeground(GREEN);
        JPanel top=new JPanel(new BorderLayout(8,8));top.setOpaque(false);top.add(new JScrollPane(mission),BorderLayout.CENTER);top.add(start,BorderLayout.SOUTH);JPanel body=new JPanel(new BorderLayout(8,8));body.setOpaque(false);body.add(top,BorderLayout.NORTH);body.add(new JScrollPane(output),BorderLayout.CENTER);page.add(body,BorderLayout.CENTER);
        start.addActionListener(e->{String request=mission.getText().trim();if(request.isEmpty())return;if(JOptionPane.showConfirmDialog(frame,"Le navigateur RAM visitera des sites publics. Les actions importantes demanderont une confirmation. Continuer ?","Confirmer la mission Web",JOptionPane.YES_NO_OPTION)!=JOptionPane.YES_OPTION)return;start.setEnabled(false);output.setText("Mission en cours…");
            new SwingWorker<Map<String,Object>,Void>(){protected Map<String,Object> doInBackground()throws Exception{return runBrowserMissionBlocking(request);}
                protected void done(){start.setEnabled(true);try{Map<String,Object> result=get();output.setText(Objects.toString(result.get("content"),Json.stringify(result))+"\n\nÉtat : "+Objects.toString(result.get("status"),"inconnu"));}catch(Exception ex){output.setText(error(ex));}}}.execute();
        });
    }
    private void showSubscriptionPage(){
        JPanel page=pagePanel("Abonnement");JTextArea details=new JTextArea("Chargement…");details.setEditable(false);details.setBackground(BG);details.setForeground(GREEN);details.setLineWrap(true);details.setWrapStyleWord(true);page.add(new JScrollPane(details),BorderLayout.CENTER);
        JPanel checkout=new JPanel(new GridLayout(0,2,8,8));checkout.setOpaque(false);
        JComboBox<String> method=new JComboBox<>(new String[]{"Mobile Money (23 000 XOF)","Carte bancaire (40 USD)"});
        JComboBox<String> country=new JComboBox<>(),network=new JComboBox<>();JTextField phone=new JTextField();JButton pay=button("Continuer vers le paiement"),verify=button("Vérifier le paiement"),open=button("Ouvrir SasPay");pay.setEnabled(false);
        JLabel paymentStatus=new JLabel(" ");String[] pendingId={""},checkoutUrl={""};List<Map<String,Object>> countries=new ArrayList<>();
        checkout.add(labeled("Moyen de paiement",method));checkout.add(labeled("Téléphone de paiement",phone));checkout.add(labeled("Pays Mobile Money",country));checkout.add(labeled("Opérateur",network));
        JPanel paymentButtons=new JPanel(new FlowLayout(FlowLayout.LEFT));paymentButtons.setOpaque(false);paymentButtons.add(pay);paymentButtons.add(verify);paymentButtons.add(open);
        JPanel south=new JPanel(new BorderLayout(6,6));south.setOpaque(false);south.add(checkout,BorderLayout.NORTH);south.add(paymentButtons,BorderLayout.CENTER);south.add(paymentStatus,BorderLayout.SOUTH);page.add(south,BorderLayout.SOUTH);
        Runnable updateNetworks=()->{network.removeAllItems();String selected=(String)country.getSelectedItem();if(selected==null)return;String code=selected.split(" — ")[0];for(Map<String,Object> item:countries)if(code.equals(Objects.toString(item.get("code"),"")))for(Object value:Json.arr(item.get("operators"))) {Map<String,Object> operator=Json.obj(value);network.addItem(Objects.toString(operator.get("code"),"")+" — "+Objects.toString(operator.get("name"),""));}};
        Runnable updateMethod=()->{boolean mobile=method.getSelectedIndex()==0;country.setEnabled(mobile);network.setEnabled(mobile);};
        country.addActionListener(e->updateNetworks.run());method.addActionListener(e->updateMethod.run());updateMethod();
        java.util.function.Consumer<Map<String,Object>> renderPayment=result->{
            pendingId[0]=Objects.toString(result.get("id"),pendingId[0]);checkoutUrl[0]=Objects.toString(result.get("checkout_url"),"");
            String storedMethod=Objects.toString(result.get("method"),"");if(!storedMethod.isBlank())method.setSelectedIndex("momo".equals(storedMethod)?0:1);
            String storedCountry=Objects.toString(result.get("country_code"),"");if(!storedCountry.isBlank()){boolean found=false;for(int i=0;i<country.getItemCount();i++)if(country.getItemAt(i).startsWith(storedCountry+" — ")){country.setSelectedIndex(i);found=true;break;}if(!found)country.addItem(storedCountry+" — "+storedCountry);country.setSelectedItem(storedCountry+" — "+(found?country.getSelectedItem().toString().split(" — ",2)[1]:storedCountry));updateNetworks.run();}
            String storedNetwork=Objects.toString(result.get("network"),"");if(!storedNetwork.isBlank()&&!"card".equals(storedNetwork)){boolean found=false;for(int i=0;i<network.getItemCount();i++)if(network.getItemAt(i).startsWith(storedNetwork+" — ")){network.setSelectedIndex(i);found=true;break;}if(!found)network.addItem(storedNetwork+" — "+storedNetwork);if(!found)network.setSelectedItem(storedNetwork+" — "+storedNetwork);}
            String state=Objects.toString(result.get("status"),"UNKNOWN");boolean retry=Boolean.TRUE.equals(result.get("retry_required"));
            paymentStatus.setText(Boolean.TRUE.equals(result.get("needs_support"))?"Ancienne demande de paiement : relance automatique indisponible. Vérifie le statut ou contacte le support.":"Paiement "+(pendingId[0].isBlank()?"":pendingId[0])+" · "+state+(retry?" · relance disponible — saisis les mêmes informations":""));
            open.setEnabled(!checkoutUrl[0].isBlank());verify.setEnabled(!pendingId[0].isBlank());
            if("SUCCESS".equals(state)||"FAILED".equals(state)||"CANCELLED".equals(state)||"EXPIRED".equals(state)){
                pendingId[0]="";checkoutUrl[0]="";method.setEnabled(true);updateMethod.run();open.setEnabled(false);verify.setEnabled(false);pay.setEnabled(true);pay.setText("Continuer vers le paiement");
                if("SUCCESS".equals(state)){paymentStatus.setText("Paiement confirmé. Abonnement PRO mis à jour.");refreshUsage();new SwingWorker<Map<String,Object>,Void>(){protected Map<String,Object> doInBackground()throws Exception{return DesktopApi.map("subscription",api.subscription(),"usage",api.usage());}protected void done(){try{details.setText(Json.stringify(get()));}catch(Exception e){details.setText(error(e));}}}.execute();}
            }else if("PENDING".equals(state)){method.setEnabled(false);country.setEnabled(false);network.setEnabled(false);pay.setEnabled(retry);pay.setText(retry?"Relancer la création":"Paiement en cours");}
        };
        pay.addActionListener(e->{
            String phoneValue=phone.getText().trim();if(phoneValue.isBlank()){paymentStatus.setText("Saisis le numéro de téléphone utilisé pour le paiement.");return;}
            boolean mobile=method.getSelectedIndex()==0;Map<String,Object> payload=DesktopApi.map("method",mobile?"momo":"card","phone",phoneValue);
            if(mobile){String selectedCountry=(String)country.getSelectedItem(),selectedNetwork=(String)network.getSelectedItem();if(selectedCountry==null||selectedNetwork==null){paymentStatus.setText("Choisis un pays et un opérateur Mobile Money.");return;}payload.put("country_code",selectedCountry.split(" — ")[0]);payload.put("network",selectedNetwork.split(" — ")[0]);}
            pay.setEnabled(false);paymentStatus.setText("Contact sécurisé avec SasPay…");
            new SwingWorker<Map<String,Object>,Void>(){protected Map<String,Object> doInBackground()throws Exception{
                if(!pendingId[0].isBlank()){Map<String,Object> current=api.paymentStatus(pendingId[0]);String state=Objects.toString(current.get("status"),"");if("SUCCESS".equals(state)||"PENDING".equals(state)){if("PENDING".equals(state)&&Boolean.TRUE.equals(current.get("retry_required")))return api.retryPayment(pendingId[0],payload);return current;}}
                return api.checkout(payload);
            }protected void done(){pay.setEnabled(true);try{renderPayment.accept(get());}catch(Exception ex){paymentStatus.setText(error(ex));}}}.execute();
        });
        verify.addActionListener(e->{if(pendingId[0].isBlank())return;verify.setEnabled(false);new SwingWorker<Map<String,Object>,Void>(){protected Map<String,Object> doInBackground()throws Exception{return api.paymentStatus(pendingId[0]);}protected void done(){verify.setEnabled(true);try{renderPayment.accept(get());}catch(Exception ex){paymentStatus.setText(error(ex));}}}.execute();});
        open.setEnabled(false);verify.setEnabled(false);open.addActionListener(e->{if(checkoutUrl[0].isBlank())return;String target=checkoutUrl[0];open.setEnabled(false);new SwingWorker<String,Void>(){protected String doInBackground()throws Exception{URI uri=URI.create(target);String host=uri.getHost();if(!"https".equalsIgnoreCase(uri.getScheme())||host==null||!(host.equalsIgnoreCase("saspay.me")||host.toLowerCase(Locale.ROOT).endsWith(".saspay.me")))throw new IllegalArgumentException("Domaine de paiement SasPay inattendu.");return systemActions.openUrl(target);}protected void done(){open.setEnabled(true);try{paymentStatus.setText(get());}catch(Exception ex){paymentStatus.setText(error(ex));}}}.execute();});
        new SwingWorker<Map<String,Object>,Void>(){protected Map<String,Object> doInBackground()throws Exception{
            Map<String,Object> summary=DesktopApi.map("subscription",api.subscription(),"usage",api.usage());Map<String,Object> options;try{options=api.paymentOptions();}catch(Exception ignored){options=DesktopApi.map("countries",List.of());}Map<String,Object> pending=api.pendingPayment();return DesktopApi.map("summary",summary,"options",options,"pending",pending);
        }protected void done(){try{Map<String,Object> data=get();details.setText(Json.stringify(data.get("summary")));Map<String,Object> options=Json.obj(data.get("options"));for(Object value:Json.arr(options.get("countries")))countries.add(Json.obj(value));for(Map<String,Object> item:countries)country.addItem(Objects.toString(item.get("code"),"")+" — "+Objects.toString(item.get("name"),""));updateNetworks.run();if(countries.isEmpty())method.setSelectedIndex(1);updateMethod.run();Map<String,Object> pending=Json.obj(data.get("pending"));if(!Objects.toString(pending.get("id"),"").isBlank())renderPayment.accept(pending);else{paymentStatus.setText(countries.isEmpty()?"Catalogue Mobile Money indisponible ; le paiement par carte reste proposé.":"PRO · Mobile Money ou carte bancaire via SasPay.");pay.setEnabled(true);}}catch(Exception ex){details.setText(error(ex));paymentStatus.setText(error(ex));}}}.execute();
    }
    private void loadDetailPage(String heading,java.util.concurrent.Callable<Map<String,Object>> fetch){
        JPanel page=pagePanel(heading);JTextArea details=new JTextArea("Chargement…");details.setEditable(false);details.setBackground(BG);details.setForeground(GREEN);page.add(new JScrollPane(details),BorderLayout.CENTER);
        new SwingWorker<Map<String,Object>,Void>(){protected Map<String,Object> doInBackground()throws Exception{return fetch.call();}protected void done(){try{details.setText(Json.stringify(get()));}catch(Exception e){details.setText(error(e));}}}.execute();
    }
    private void showSettingsPage(){
        JPanel page=pagePanel("Paramètres");JTextField base=new JTextField(System.getenv().getOrDefault("RAMIA_API_BASE_URL","https://api.ramia.invalid"));JButton save=button("Enregistrer l’URL HTTPS");JButton logout=button("Déconnexion");
        JPanel form=new JPanel(new BorderLayout(8,8));form.setOpaque(false);form.add(new JLabel("Adresse HTTPS du backend RAM IA"),BorderLayout.NORTH);form.add(base,BorderLayout.CENTER);JPanel buttons=new JPanel(new FlowLayout(FlowLayout.LEFT));buttons.setOpaque(false);buttons.add(save);buttons.add(logout);form.add(buttons,BorderLayout.SOUTH);page.add(form,BorderLayout.CENTER);
        save.addActionListener(e->{try{api.setBase(base.getText());status.setText("Adresse API mise à jour pour cette session.");}catch(Exception ex){status.setText(error(ex));}});
        logout.addActionListener(e->{try{api.logout();}catch(Exception ignored){}showLogin();});
    }

    private void refreshUsage(){new SwingWorker<Map<String,Object>,Void>(){protected Map<String,Object> doInBackground()throws Exception{return api.usage();}protected void done(){try{Map<String,Object> r=get();usage.setText(Objects.toString(r.get("plan"),"—")+" · "+Objects.toString(r.get("used"),"—")+"/"+Objects.toString(r.get("limit"),"—"));}catch(Exception e){status.setText(error(e));}}}.execute();}
    private void run(JLabel target,java.util.concurrent.Callable<String> work,Runnable success){run(target,work,success==null?null:s->success.run());}
    private void run(JLabel target,java.util.concurrent.Callable<String> work,java.util.function.Consumer<String> success){target.setText("Traitement…");new SwingWorker<String,Void>(){protected String doInBackground()throws Exception{return work.call();}protected void done(){try{target.setText(get());if(success!=null)success.accept(target.getText());}catch(Exception e){target.setText(error(e));}}}.execute();}
    private void showError(Exception e){status.setText(error(e));}
    private static String error(Throwable e){Throwable t=e;while(t.getCause()!=null)t=t.getCause();return t.getMessage()==null?"Erreur inattendue.":t.getMessage();}
}
