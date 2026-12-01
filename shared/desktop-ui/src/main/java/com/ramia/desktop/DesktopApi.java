package com.ramia.desktop;

import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;

/** HTTPS API client used identically by the Windows and macOS applications. */
final class DesktopApi {
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(12)).followRedirects(HttpClient.Redirect.NEVER).build();
    private String base, accessToken, refreshToken;
    DesktopApi(String base) { setBase(base); }
    void setBase(String value) {
        String b=value.trim().replaceAll("/+$", "");
        URI uri=URI.create(b);
        if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost()==null) throw new IllegalArgumentException("L’API RAM IA doit utiliser une URL HTTPS valide.");
        base=b;
    }
    boolean connected() { return accessToken != null; }
    void clearSession() { accessToken=null; refreshToken=null; }
    Map<String,Object> login(String email,String password) throws Exception {
        Map<String,Object> result=call("POST","/auth/login",map("email",email,"password",password),false,false);
        accessToken=string(result.get("access_token")); refreshToken=string(result.get("refresh_token")); return result;
    }
    Map<String,Object> register(String name,String username,String email,String password) throws Exception { return call("POST","/auth/register",map("name",name,"username",username,"email",email,"password",password),false,false); }
    Map<String,Object> forgotPassword(String email) throws Exception { return call("POST","/auth/forgot-password",map("email",email),false,false); }
    Map<String,Object> resetPassword(String email,String code,String newPassword) throws Exception { return call("POST","/auth/reset-password",map("email",email,"code",code,"new_password",newPassword),false,false); }
    Map<String,Object> verify(String email,String code) throws Exception { return call("POST","/auth/verify-email",map("email",email,"code",code),false,false); }
    Map<String,Object> resend(String email) throws Exception { return call("POST","/auth/resend-verification",map("email",email),false,false); }
    Map<String,Object> me() throws Exception { return call("GET","/me",null,true,true); }
    Map<String,Object> usage() throws Exception { return call("GET","/usage",null,true,true); }
    Map<String,Object> subscription() throws Exception { return call("GET","/subscription",null,true,true); }
    Map<String,Object> paymentOptions() throws Exception { return call("GET","/subscription/payment-options",null,true,true); }
    Map<String,Object> pendingPayment() throws Exception { return call("GET","/subscription/payments/pending",null,true,true); }
    Map<String,Object> paymentStatus(String id) throws Exception { return call("GET","/subscription/payments/"+enc(id),null,true,true); }
    Map<String,Object> checkout(Map<String,Object> payload) throws Exception { return call("POST","/payments/init",payload,true,true); }
    Map<String,Object> retryPayment(String id,Map<String,Object> payload) throws Exception { return call("POST","/subscription/payments/"+enc(id)+"/retry",payload,true,true); }
    Map<String,Object> conversations() throws Exception { return call("GET","/conversations",null,true,true); }
    Map<String,Object> conversation(String id) throws Exception { return call("GET","/conversations/"+enc(id),null,true,true); }
    Map<String,Object> memories() throws Exception { return call("GET","/memories",null,true,true); }
    Map<String,Object> tasks() throws Exception { return call("GET","/agent/tasks",null,true,true); }
    Map<String,Object> automations() throws Exception { return call("GET","/automations",null,true,true); }
    Map<String,Object> automationAccess() throws Exception { return call("GET","/automations/access",null,true,true); }
    Map<String,Object> createAutomation(Map<String,Object> value) throws Exception { return call("POST","/automations",value,true,true); }
    Map<String,Object> setAutomationStatus(String id,String status) throws Exception { return call("PATCH","/automations/"+enc(id)+"/status",map("status",status),true,true); }
    Map<String,Object> deleteAutomation(String id) throws Exception { return call("DELETE","/automations/"+enc(id),null,true,true); }
    Map<String,Object> notifications() throws Exception { return call("GET","/notifications/inbox",null,true,true); }
    Map<String,Object> acknowledgeNotification(String id) throws Exception { return call("POST","/notifications/"+enc(id)+"/ack",Map.of(),true,true); }
    Map<String,Object> createTask(String intent,Map<String,Object> plan,String risk) throws Exception { return call("POST","/agent/tasks",map("intent",intent,"plan",plan,"risk_level",risk),true,true); }
    Map<String,Object> confirmTask(String id,boolean confirmed) throws Exception { return call("POST","/agent/tasks/"+enc(id)+"/confirm",map("confirmed",confirmed),true,true); }
    Map<String,Object> logAction(String id,String action,String mechanism,String status,String detail) throws Exception { return call("POST","/agent/tasks/"+enc(id)+"/logs",map("action_type",action,"mechanism",mechanism,"status",status,"detail",detail),true,true); }
    Map<String,Object> completeTask(String id) throws Exception { return call("POST","/agent/tasks/"+enc(id)+"/complete",Map.of(),true,true); }
    Map<String,Object> agentTurn(String content,String conversationId) throws Exception {
        Map<String,Object> payload=map("content",content);
        if(conversationId!=null&&!conversationId.isBlank()) payload.put("conversation_id",conversationId);
        return call("POST","/agent/turn",payload,true,true);
    }
    Map<String,Object> addMemory(String content) throws Exception { return call("POST","/memories",map("content",content,"category","note"),true,true); }
    Map<String,Object> updateMemory(String id,String content) throws Exception { return call("PUT","/memories/"+enc(id),map("content",content,"category","note"),true,true); }
    Map<String,Object> deleteMemory(String id) throws Exception { return call("DELETE","/memories/"+enc(id),null,true,true); }
    String transcribeSpeech(byte[] wav) throws Exception { return transcribeSpeech(wav,true); }
    private String transcribeSpeech(byte[] wav,boolean retry) throws Exception {
        if(wav==null||wav.length==0||wav.length>8*1024*1024)throw new IllegalArgumentException("Capture audio vide ou trop volumineuse.");
        String boundary="----RAMIA"+UUID.randomUUID().toString().replace("-","");
        java.io.ByteArrayOutputStream body=new java.io.ByteArrayOutputStream();
        body.write(("--"+boundary+"\r\nContent-Disposition: form-data; name=\"audio\"; filename=\"ramia.wav\"\r\nContent-Type: audio/wav\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        body.write(wav);
        body.write(("\r\n--"+boundary+"--\r\n").getBytes(StandardCharsets.UTF_8));
        HttpRequest.Builder request=HttpRequest.newBuilder(URI.create(base+"/voice/transcribe")).timeout(Duration.ofSeconds(90))
            .header("Accept","application/json").header("Content-Type","multipart/form-data; boundary="+boundary);
        if(accessToken!=null)request.header("Authorization","Bearer "+accessToken);
        HttpResponse<String> response=http.send(request.POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray())).build(),HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if(response.statusCode()==401&&retry&&refreshToken!=null){refreshSession();return transcribeSpeech(wav,false);}
        Map<String,Object> parsed=Map.of();
        if(!response.body().isBlank())try{parsed=Json.obj(Json.parse(response.body()));}catch(RuntimeException ignored){}
        if(response.statusCode()/100!=2)throw new ApiError(response.statusCode(),string(parsed.getOrDefault("detail","La transcription vocale a échoué.")));
        return string(parsed.get("text"));
    }
    Map<String,Object> analyzeVision(String imageBase64,String mimeType,String question) throws Exception { return call("POST","/vision/analyze",map("consent",true,"image_base64",imageBase64,"mime_type",mimeType,"question",question),true,true); }
    Map<String,Object> browserMission(String mission) throws Exception { return call("POST","/agent/browser/mission",map("mission",mission),true,true); }
    Map<String,Object> validatePublicUrl(String url) throws Exception { return call("POST","/agent/url/validate",map("url",url),true,true); }
    Map<String,Object> confirmBrowser(String id,boolean yes) throws Exception { return call("POST","/agent/browser/"+enc(id)+"/confirm",map("approved",yes),true,true); }
    Map<String,Object> logout() throws Exception { try { return call("POST","/auth/logout",Map.of(),true,false); } finally { clearSession(); } }
    private Map<String,Object> call(String method,String path,Map<String,Object> body,boolean auth,boolean retry) throws Exception {
        HttpRequest.Builder b=HttpRequest.newBuilder(URI.create(base+path)).timeout(Duration.ofSeconds(path.contains("browser")?240:90)).header("Accept","application/json");
        if(body!=null) b.header("Content-Type","application/json; charset=utf-8");
        if(auth&&accessToken!=null) b.header("Authorization","Bearer "+accessToken);
        b.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(Json.stringify(body),StandardCharsets.UTF_8));
        HttpResponse<String> response=http.send(b.build(),HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if(response.statusCode()==401&&auth&&retry&&refreshToken!=null) {
            refreshSession();
            return call(method,path,body,auth,false);
        }
        Map<String,Object> parsed=Map.of();
        if(!response.body().isBlank()) try { Object o=Json.parse(response.body()); parsed=o instanceof List<?>?map("items",o):Json.obj(o); } catch(RuntimeException ignored) {}
        if(response.statusCode()/100!=2) throw new ApiError(response.statusCode(),string(parsed.getOrDefault("detail","Le serveur RAM IA n’a pas pu traiter la demande.")));
        return parsed;
    }
    private void refreshSession() throws Exception {
        HttpRequest req=HttpRequest.newBuilder(URI.create(base+"/auth/refresh")).timeout(Duration.ofSeconds(20)).header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(Json.stringify(map("refresh_token",refreshToken)))).build();
        HttpResponse<String> refreshed=http.send(req,HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if(refreshed.statusCode()/100!=2){clearSession();throw new ApiError(401,"Session expirée. Reconnectez-vous.");}
        Map<String,Object> tokens=Json.obj(Json.parse(refreshed.body()));accessToken=string(tokens.get("access_token"));refreshToken=string(tokens.get("refresh_token"));
    }
    private static String enc(String s){return java.net.URLEncoder.encode(s,StandardCharsets.UTF_8);}
    private static String string(Object o){return o==null?"":String.valueOf(o);}
    static Map<String,Object> map(Object... values){Map<String,Object> m=new LinkedHashMap<>();for(int i=0;i+1<values.length;i+=2)m.put(String.valueOf(values[i]),values[i+1]);return m;}
    static final class ApiError extends Exception { private static final long serialVersionUID=1L; final int status; ApiError(int status,String message){super(message);this.status=status;} }
}
