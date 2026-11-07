package com.ramia.desktop;

import java.util.*;

/** Dependency-free smoke checks for shared desktop contracts. */
public final class DesktopCoreCheck {
    public static void main(String[] args) {
        Object parsed=Json.parse("{\"name\":\"RAM IA\",\"ready\":true,\"items\":[1,\"é\"]}");
        Map<String,Object> object=Json.obj(parsed);
        require("RAM IA".equals(object.get("name")),"JSON object parsing");
        require(Json.arr(object.get("items")).size()==2,"JSON array parsing");
        require(Json.obj(Json.parse(Json.stringify(object))).get("ready").equals(true),"JSON round trip");
        expectFailure(()->Json.parse("{} trailing"),"reject trailing JSON data");
        new DesktopApi("https://api.ramia.invalid");
        expectFailure(()->new DesktopApi("http://example.com"),"reject non-HTTPS API");
        expectFailure(()->SystemActions.https("https://user:secret@example.com"),"reject URL credentials");
        expectFailure(()->SystemActions.https("http://example.com"),"reject insecure URL");
        require(SystemActions.https("https://example.com/path").startsWith("https://"),"allow public HTTPS URL");
        require(SystemActions.appUrl("whatsapp").equals("https://web.whatsapp.com/"),"known application mapping");
        expectFailure(()->SystemActions.appUrl("unknown-command"),"reject unlisted application");
        require(!SystemActions.current().getSystemInfo().isBlank(),"system capability reporting");
        System.out.println("Desktop core checks passed.");
    }
    private static void require(boolean condition,String label){if(!condition)throw new AssertionError(label);}
    private static void expectFailure(Runnable task,String label){try{task.run();throw new AssertionError(label);}catch(IllegalArgumentException expected){}}
}
