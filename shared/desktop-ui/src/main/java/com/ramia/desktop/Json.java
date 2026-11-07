package com.ramia.desktop;

import java.util.*;

/** Small JSON codec for the desktop client; no provider secrets or third-party runtime required. */
final class Json {
    private Json() {}
    static Object parse(String text) { Parser p=new Parser(text);Object value=p.value();p.ws();if(p.i!=text.length())throw p.bad();return value; }
    static String stringify(Object value) {
        if (value == null) return "null";
        if (value instanceof String s) return quote(s);
        if (value instanceof Number || value instanceof Boolean) return value.toString();
        if (value instanceof Map<?, ?> map) {
            StringJoiner j = new StringJoiner(",", "{", "}");
            map.forEach((k, v) -> j.add(quote(String.valueOf(k)) + ":" + stringify(v)));
            return j.toString();
        }
        if (value instanceof Iterable<?> list) {
            StringJoiner j = new StringJoiner(",", "[", "]");
            list.forEach(v -> j.add(stringify(v)));
            return j.toString();
        }
        return quote(value.toString());
    }
    static String quote(String s) {
        StringBuilder b = new StringBuilder("\"");
        for (char c : s.toCharArray()) switch (c) {
            case '"' -> b.append("\\\""); case '\\' -> b.append("\\\\"); case '\n' -> b.append("\\n");
            case '\r' -> b.append("\\r"); case '\t' -> b.append("\\t");
            default -> { if (c < 32) b.append(String.format("\\u%04x", (int)c)); else b.append(c); }
        }
        return b.append('"').toString();
    }
    @SuppressWarnings("unchecked") static Map<String,Object> obj(Object o) { return o instanceof Map<?,?> m ? (Map<String,Object>)m : Map.of(); }
    @SuppressWarnings("unchecked") static List<Object> arr(Object o) { return o instanceof List<?> l ? (List<Object>)l : List.of(); }
    private static final class Parser {
        final String s; int i;
        Parser(String s) { this.s = Objects.requireNonNull(s); }
        Object value() { ws(); if (i >= s.length()) throw bad(); char c=s.charAt(i);
            if(c=='{') return object(); if(c=='[') return array(); if(c=='"') return string();
            if(c=='t'&&take("true")) return true; if(c=='f'&&take("false")) return false; if(c=='n'&&take("null")) return null;
            return number(); }
        Map<String,Object> object() { i++; Map<String,Object> m=new LinkedHashMap<>(); ws(); if(ch('}')) return m;
            do { ws(); String k=string(); ws(); need(':'); m.put(k,value()); ws(); if(ch('}')) return m; need(','); } while(true); }
        List<Object> array() { i++; List<Object> a=new ArrayList<>(); ws(); if(ch(']')) return a;
            do { a.add(value()); ws(); if(ch(']')) return a; need(','); } while(true); }
        String string() { need('"'); StringBuilder b=new StringBuilder(); while(i<s.length()) { char c=s.charAt(i++); if(c=='"') return b.toString();
            if(c=='\\') { if(i>=s.length()) throw bad(); char e=s.charAt(i++); switch(e) { case '"','\\','/' -> b.append(e); case 'b' -> b.append('\b'); case 'f' -> b.append('\f'); case 'n' -> b.append('\n'); case 'r' -> b.append('\r'); case 't' -> b.append('\t'); case 'u' -> { if(i+4>s.length()) throw bad(); b.append((char)Integer.parseInt(s.substring(i,i+4),16)); i+=4; } default -> throw bad(); } } else b.append(c); } throw bad(); }
        Number number() { int start=i; if(ch('-')){} while(i<s.length()&&Character.isDigit(s.charAt(i))) i++; if(ch('.')) while(i<s.length()&&Character.isDigit(s.charAt(i))) i++; if(i<s.length()&&(s.charAt(i)=='e'||s.charAt(i)=='E')) { i++; if(i<s.length()&&(s.charAt(i)=='+'||s.charAt(i)=='-')) i++; while(i<s.length()&&Character.isDigit(s.charAt(i))) i++; } try { return Double.valueOf(s.substring(start,i)); } catch(Exception e) { throw bad(); } }
        void ws(){while(i<s.length()&&Character.isWhitespace(s.charAt(i)))i++;} boolean ch(char c){if(i<s.length()&&s.charAt(i)==c){i++;return true;}return false;}
        void need(char c){ws();if(!ch(c))throw bad();} boolean take(String x){if(s.startsWith(x,i)){i+=x.length();return true;}return false;} IllegalArgumentException bad(){return new IllegalArgumentException("Réponse JSON invalide à la position "+i);}
    }
}
