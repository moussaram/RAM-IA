package com.ramia.desktop;

import java.awt.*;
import java.io.File;
import java.net.URI;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Locale;
import java.util.Map;

/** Small shared capability contract. Adapters only accept named, allow-listed actions. */
interface SystemActions {
    String openApp(String app) throws Exception;
    String openUrl(String value) throws Exception;
    String speak(String text) throws Exception;
    String showNotification(String title,String body);
    String getSystemInfo();
    String systemOperations(String section) throws Exception;
    String fileOperations(File userSelectedFile) throws Exception;
    void windowOperations(Window window,String operation);

    static SystemActions current() {
        String os=System.getProperty("os.name","").toLowerCase(Locale.ROOT);
        if(os.contains("win")) return new WindowsSystemActions();
        if(os.contains("mac")) return new MacOSSystemActions();
        if(os.contains("linux")||os.contains("unix")) return new LinuxSystemActions();
        return new UnsupportedSystemActions();
    }

    static String https(String raw) {
        if(raw==null||raw.length()>2048) throw new IllegalArgumentException("URL absente ou trop longue.");
        URI u=URI.create(raw);
        if(!"https".equalsIgnoreCase(u.getScheme())||u.getHost()==null||u.getUserInfo()!=null) throw new IllegalArgumentException("Seules les URL HTTPS publiques sont autorisées.");
        String host=u.getHost().toLowerCase(Locale.ROOT).replaceAll("^\\[|\\]$","");
        if(host.endsWith(".")||host.endsWith(".localhost")||host.equals("localhost")||host.endsWith(".local")||host.endsWith(".internal")||host.endsWith(".lan")||host.endsWith(".home")||host.endsWith(".test")||host.endsWith(".invalid")||host.contains("%"))
            throw new IllegalArgumentException("Les hôtes locaux ou réservés ne sont pas autorisés.");
        try {
            InetAddress[] addresses=InetAddress.getAllByName(host);
            if(addresses.length==0) throw new IllegalArgumentException("Hôte HTTPS introuvable.");
            for(InetAddress address:addresses) if(!publicAddress(address))
                throw new IllegalArgumentException("Les adresses privées, locales ou réservées ne sont pas autorisées.");
        } catch(UnknownHostException error) {
            throw new IllegalArgumentException("Impossible de vérifier l’hôte HTTPS.",error);
        }
        return u.toString();
    }
    private static boolean publicAddress(InetAddress address) {
        if(address.isAnyLocalAddress()||address.isLoopbackAddress()||address.isLinkLocalAddress()||address.isSiteLocalAddress()||address.isMulticastAddress()) return false;
        byte[] b=address.getAddress();
        if(b.length==4) {
            int a=b[0]&255,c=b[1]&255;
            if(a==0||a==10||a==127||a>=224||(a==169&&c==254)||(a==172&&c>=16&&c<=31)||(a==192&&(c==0||c==168))||(a==100&&c>=64&&c<=127)||(a==198&&(c==18||c==19||c==51))||(a==203&&c==0)) return false;
        } else if(b.length==16) {
            int first=b[0]&255,second=b[1]&255;
            if((first&0xfe)==0xfc||(first==0xfe&&(second&0xc0)==0x80)||(first==0xff)||(first==0x20&&second==0x01&&(b[2]&255)==0x0d&&(b[3]&255)==0xb8)) return false;
        }
        return true;
    }
    static String appUrl(String app) {
        return switch(app==null?"":app.toLowerCase(Locale.ROOT)) {
            case "whatsapp" -> "https://web.whatsapp.com/";
            case "instagram" -> "https://www.instagram.com/";
            case "facebook" -> "https://www.facebook.com/";
            case "tiktok" -> "https://www.tiktok.com/";
            case "youtube" -> "https://www.youtube.com/";
            case "google_maps" -> "https://maps.google.com/";
            case "chrome" -> "https://www.google.com/chrome/";
            default -> throw new IllegalArgumentException("Application non disponible dans la liste RAM IA.");
        };
    }
}

class UnsupportedSystemActions implements SystemActions {
    public String openApp(String app)throws Exception{return "Lancement d’applications non pris en charge sur ce système.";}
    public String openUrl(String value)throws Exception {if(!Desktop.isDesktopSupported()||!Desktop.getDesktop().isSupported(Desktop.Action.BROWSE))throw new UnsupportedOperationException("Ouverture Web indisponible.");Desktop.getDesktop().browse(URI.create(SystemActions.https(value)));return "URL HTTPS ouverte dans le navigateur par défaut.";}
    public String speak(String text)throws Exception { throw new UnsupportedOperationException("Aucun moteur vocal local n’est disponible sur ce système."); }
    public String showNotification(String title,String body){
        if(!SystemTray.isSupported())return "Les notifications système sont indisponibles dans cette session.";
        try{SystemTray tray=SystemTray.getSystemTray();Image image=new java.awt.image.BufferedImage(16,16,java.awt.image.BufferedImage.TYPE_INT_ARGB);TrayIcon icon=new TrayIcon(image,"RAM IA");icon.setImageAutoSize(true);tray.add(icon);icon.displayMessage(title,body,TrayIcon.MessageType.INFO);new java.util.Timer(true).schedule(new java.util.TimerTask(){public void run(){tray.remove(icon);}},10000);return "Notification transmise au système.";}catch(Exception e){return "Le système a refusé la notification : "+e.getClass().getSimpleName();}
    }
    public String getSystemInfo(){return System.getProperty("os.name")+" "+System.getProperty("os.version")+" · "+System.getProperty("os.arch");}
    public String systemOperations(String section)throws Exception{return "Réglages système non pris en charge sur ce système.";}
    public String fileOperations(File file)throws Exception {if(file==null||!file.exists())throw new IllegalArgumentException("Fichier sélectionné introuvable.");if(!Desktop.isDesktopSupported())throw new UnsupportedOperationException("Ouverture de fichier indisponible.");Desktop.getDesktop().open(file);return "Fichier ouvert par le système.";}
    public void windowOperations(Window window,String operation){if("minimize".equals(operation)&&window instanceof Frame f)f.setState(Frame.ICONIFIED);else if("restore".equals(operation)){window.setVisible(true);window.toFront();}}
}


/** Linux desktop adapter: uses desktop standards and never runs arbitrary user commands. */
final class LinuxSystemActions extends UnsupportedSystemActions {
    private static final java.util.Map<String,String> URLS=java.util.Map.of("whatsapp","https://web.whatsapp.com/","instagram","https://www.instagram.com/","facebook","https://www.facebook.com/","tiktok","https://www.tiktok.com/","youtube","https://www.youtube.com/","google_maps","https://maps.google.com/","chrome","https://www.google.com/chrome/");
    private static boolean available(String command) {
        for(String dir: java.util.List.of("/usr/bin/","/bin/","/usr/local/bin/")) if(new java.io.File(dir+command).canExecute()) return true;
        return false;
    }
    private static void launch(String... argv)throws Exception {
        Process p=new ProcessBuilder(argv).redirectErrorStream(true).start();
        if(!p.waitFor(3,java.util.concurrent.TimeUnit.SECONDS)) return;
        if(p.exitValue()!=0) throw new UnsupportedOperationException("Le bureau Linux a refusé la demande : "+argv[0]);
    }
    public String openApp(String app)throws Exception { String url=URLS.get(app==null?"":app.toLowerCase(java.util.Locale.ROOT)); if(url==null) throw new IllegalArgumentException("Application non disponible dans la liste RAM IA."); return openUrl(url)+" Application native non garantie : ouverture Web de secours."; }
    public String openUrl(String raw)throws Exception { String url=SystemActions.https(raw); if(available("xdg-open")) launch("xdg-open",url); else return super.openUrl(url); return "URL HTTPS transmise au navigateur Linux par défaut."; }
    public String speak(String raw)throws Exception {
        String text=raw==null?"":raw.strip();if(text.isEmpty())return "Aucun texte à lire.";if(text.length()>4000)text=text.substring(0,4000);
        String[] command=available("espeak-ng")?new String[]{"espeak-ng","-v","fr",text}:
            available("espeak")?new String[]{"espeak","-v","fr",text}:
            available("spd-say")?new String[]{"spd-say","-l","fr",text}:null;
        if(command==null)throw new UnsupportedOperationException("Installe espeak-ng, espeak ou speech-dispatcher pour activer la voix Linux.");
        Process process=new ProcessBuilder(command).redirectErrorStream(true).start();
        if(!process.waitFor(60,java.util.concurrent.TimeUnit.SECONDS)){process.destroyForcibly();throw new UnsupportedOperationException("La synthèse vocale Linux a dépassé le délai autorisé.");}
        if(process.exitValue()!=0)throw new UnsupportedOperationException("Le moteur vocal Linux a signalé une erreur.");
        return "Réponse lue à voix haute par le moteur vocal Linux.";
    }

    public String showNotification(String title,String body) { try { if(available("notify-send")) { launch("notify-send","--app-name=RAM IA",title==null?"RAM IA":title,body==null?"":body); return "Notification transmise au service Linux."; } return super.showNotification(title,body); } catch(Exception e) { return "Notification Linux indisponible : "+e.getClass().getSimpleName(); } }
    public String getSystemInfo() { return super.getSystemInfo()+" · "+System.getenv().getOrDefault("XDG_CURRENT_DESKTOP","bureau non identifié"); }
    public String systemOperations(String section)throws Exception {
        String key=section==null?"main":section.toLowerCase(java.util.Locale.ROOT);
        if(!java.util.Set.of("main","settings","wifi","network","bluetooth","display","sound","notifications").contains(key)) throw new IllegalArgumentException("Panneau Linux non autorisé.");
        if(available("gnome-control-center")) { if(key.equals("main")||key.equals("settings")) launch("gnome-control-center"); else launch("gnome-control-center",key.equals("wifi")?"network":key); return "Réglages GNOME ouverts. Effectue toi-même les changements."; }
        if(available("systemsettings")) { launch("systemsettings"); return "Réglages KDE ouverts. Effectue toi-même les changements."; }
        if(available("systemsettings5")) { launch("systemsettings5"); return "Réglages KDE ouverts. Effectue toi-même les changements."; }
        throw new UnsupportedOperationException("Aucun centre de réglages GNOME/KDE reconnu sur cette session.");
    }
}

final class WindowsSystemActions extends UnsupportedSystemActions {
    public String speak(String raw)throws Exception {
        String text=raw==null?"":raw.strip();if(text.isEmpty())return "Aucun texte à lire.";if(text.length()>4000)text=text.substring(0,4000);
        String script="[Console]::InputEncoding = New-Object System.Text.UTF8Encoding; $text = [Console]::In.ReadToEnd(); Add-Type -AssemblyName System.Speech; $s = New-Object System.Speech.Synthesis.SpeechSynthesizer; try { $s.SelectVoiceByHints([System.Speech.Synthesis.VoiceGender]::NotSet,[System.Speech.Synthesis.VoiceAge]::NotSet,0,[System.Globalization.CultureInfo]::GetCultureInfo('fr-FR')) } catch {}; $s.Speak($text); $s.Dispose()";
        Process process=new ProcessBuilder("powershell.exe","-NoProfile","-NonInteractive","-Command",script).start();
        try(java.io.OutputStream input=process.getOutputStream()){input.write(text.getBytes(java.nio.charset.StandardCharsets.UTF_8));}
        if(!process.waitFor(60,java.util.concurrent.TimeUnit.SECONDS)){process.destroyForcibly();throw new UnsupportedOperationException("La synthèse vocale Windows a dépassé le délai autorisé.");}
        if(process.exitValue()!=0)throw new UnsupportedOperationException("Le moteur vocal Windows System.Speech est indisponible.");
        return "Réponse lue à voix haute par Windows.";
    }
    public String openApp(String app)throws Exception {
        String key=app==null?"":app.toLowerCase(Locale.ROOT);
        String scheme=switch(key){case "whatsapp"->"whatsapp:";case "instagram"->"instagram:";case "facebook"->"fb:";case "tiktok"->"snssdk1233:";case "youtube"->"youtube:";case "google_maps"->"googlemaps:";default->null;};
        if(scheme!=null&&Desktop.isDesktopSupported()){try{Desktop.getDesktop().browse(URI.create(scheme));return "Demande d’ouverture transmise à Windows pour "+key+". Termine l’action dans l’application.";}catch(Exception ignored){}}
        return openUrl(SystemActions.appUrl(key));
    }
    public String systemOperations(String section)throws Exception {
        String uri=switch(section==null?"":section.toLowerCase(Locale.ROOT)){case "wifi","network"->"ms-settings:network-status";case "bluetooth"->"ms-settings:bluetooth";case "display"->"ms-settings:display";case "sound"->"ms-settings:sound";case "notifications"->"ms-settings:notifications";case "location"->"ms-settings:privacy-location";case "main","settings"->"ms-settings:";default->throw new IllegalArgumentException("Page de paramètres Windows non autorisée.");};
        new ProcessBuilder("cmd.exe","/c","start","",uri).start();return "Paramètres Windows ouverts. Vérifie et effectue le changement toi-même.";
    }
}

final class MacOSSystemActions extends UnsupportedSystemActions {
    public String speak(String raw)throws Exception {
        String text=raw==null?"":raw.strip();if(text.isEmpty())return "Aucun texte à lire.";if(text.length()>4000)text=text.substring(0,4000);
        Process process=new ProcessBuilder("say",text).start();
        if(!process.waitFor(60,java.util.concurrent.TimeUnit.SECONDS)){process.destroyForcibly();throw new UnsupportedOperationException("La synthèse vocale macOS a dépassé le délai autorisé.");}
        if(process.exitValue()!=0)throw new UnsupportedOperationException("Le moteur vocal macOS a signalé une erreur.");
        return "Réponse lue à voix haute par macOS.";
    }
    private static final Map<String,String> APPS=Map.of("whatsapp","WhatsApp","instagram","Instagram","facebook","Facebook","tiktok","TikTok","youtube","YouTube","chrome","Google Chrome","google_maps","Google Maps");
    public String openApp(String app)throws Exception {String key=app==null?"":app.toLowerCase(Locale.ROOT);String name=APPS.get(key);if(name==null)throw new IllegalArgumentException("Application non disponible dans la liste RAM IA.");Process p=new ProcessBuilder("open","-a",name).start();if(!p.waitFor(4,java.util.concurrent.TimeUnit.SECONDS))return "Demande d’ouverture transmise à macOS pour "+name+".";if(p.exitValue()!=0)return openUrl(SystemActions.appUrl(key));return "Application demandée à macOS : "+name+". Termine l’action dans cette application.";}
    public String systemOperations(String section)throws Exception {if(!"main".equals(section)&&!"settings".equals(section))throw new IllegalArgumentException("Les réglages macOS détaillés nécessitent une autorisation dédiée non configurée.");new ProcessBuilder("open","-a","System Settings").start();return "Réglages Système ouverts. Vérifie et effectue le changement toi-même.";}
}
