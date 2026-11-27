package com.nexo.assistant;
import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;
final class ImageIntent {
    static String normalize(String text){return Normalizer.normalize(text==null?"":text,Normalizer.Form.NFD).replaceAll("\\p{M}+","").toLowerCase(Locale.ROOT).trim();}
    private static final Pattern CREATE=Pattern.compile("\\b(crea(?:me|r)?|genera(?:me|r)?|haz(?:me)?|hace(?:me|r)?|dibuja(?:me|r)?|disena(?:me|r)?|ilustra(?:me|r)?|make|create|generate|draw|design)\\b.{0,90}\\b(imagen(?:es)?|foto(?:grafia)?s?|ilustracion(?:es)?|dibujo(?:s)?|logo(?:s)?|cartel(?:es)?|poster(?:s)?|afiche(?:s)?|infografia(?:s)?|image(?:s)?|picture(?:s)?|illustration(?:s)?|logo|poster)\\b",Pattern.DOTALL);
    private static final Pattern EDIT=Pattern.compile("\\b(edita(?:me|r)?|modifica(?:me|r)?|retoca(?:me|r)?|transforma(?:me|r)?|cambia(?:me|r)?|quita(?:me|r)?|elimina(?:me|r)?|mejora(?:me|r)?|edit|remove|change)\\b");
    private static final Pattern EXCLUDE=Pattern.compile("\\b(como (?:se |puedo |podemos )?(?:crear|generar|hacer|dibujar|editar)|codigo|programa(?:r|cion)?|script|prompt|tutorial|instrucciones|explica(?:me|r)?|analiza(?:me|r)?|describe|descripcion|svg|html|ascii|busca(?:me|r)?|buscar|no (?:crees|generes|hagas|quiero)|how to|how do i|code|explain|describe|search)\\b");
    static boolean edit(String text,boolean hasImage){String n=normalize(text);return hasImage&&!EXCLUDE.matcher(n).find()&&EDIT.matcher(n).find();}
    static boolean detect(String text,boolean hasImage){String n=normalize(text);if(EXCLUDE.matcher(n).find())return false;return CREATE.matcher(n).find()||n.matches("(?s)^(?:una|un|quiero (?:una|un)) (?:imagen|foto|ilustracion|dibujo|logo|poster|cartel|afiche)\\b.*")||edit(text,hasImage);}
}