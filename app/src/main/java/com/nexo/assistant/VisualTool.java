package com.nexo.assistant;
import java.util.Locale;
final class VisualTool {
    static final String NAME="create_image";
    static final String RULES="Si el usuario quiere crear una imagen real, acepta una propuesta visual anterior (por ejemplo 'haz esa'), pide otra versión o modifica una imagen anterior, llamá a create_image con una descripción visual autónoma basada en la conversación. Para editar una imagen anterior generada, marcá use_previous_image=true; para crear una escena nueva, false. Las imágenes adjuntas al turno se usan como referencia. No llames la herramienta para preguntas, análisis, consejos, código, prompts de ejemplo, ni si el usuario rechaza generar una imagen. Si la referencia es ambigua, preguntá. Redactá caption en el idioma del usuario, natural y breve; se mostrará solo si la imagen se genera correctamente. Nunca escribas llamadas JSON, action/action_input, dalle.text2im ni simules herramientas. No digas que se creó una imagen antes de recibir el resultado.";
    static final String TEXT_ONLY="En este turno no hay herramienta de generación visual habilitada. Contestá con texto; no simules llamadas ni digas que generaste una imagen.";
    static boolean validPrompt(String p){return p!=null&&!p.trim().isEmpty()&&p.length()<=2048;}
    static String caption(String value){if(value==null||value.trim().isEmpty()||value.length()>240||fake(value))return "Acá tenés la imagen.";return value.trim();}
    static boolean fake(String value){if(value==null)return false;String n=value.trim().toLowerCase(Locale.ROOT);return (n.startsWith("{")||n.startsWith("\u0060\u0060\u0060"))&&n.contains("\"action\"")&&(n.contains("dalle.text2im")||n.contains("create_image"));}
}
