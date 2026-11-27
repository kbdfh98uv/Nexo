package com.nexo.assistant;

import java.io.IOException;
import java.util.Locale;

/** Strict local-only import; errors never include credential values. */
final class ApiImport {
    final String gemini, cloudflare, account;
    private ApiImport(String gemini,String cloudflare,String account){this.gemini=gemini;this.cloudflare=cloudflare;this.account=account;}
    static ApiImport parse(String source)throws IOException{
        if(source==null||source.length()>16384)throw new IOException("Archivo vacío o demasiado grande.");
        if(source.startsWith("\uFEFF"))source=source.substring(1);
        String section="",gemini=null,cloudflare=null,account=null;boolean seenGemini=false,seenCloudflare=false;
        for(String line:source.split("\\R",-1)){
            line=line.trim();if(line.isEmpty())continue;
            String lower=line.toLowerCase(Locale.ROOT);
            if(lower.equals("gemini")||lower.equals("gemini:")||lower.equals("[gemini]")){
                if(seenGemini)throw new IOException("La sección Gemini está repetida.");seenGemini=true;section="gemini";continue;
            }
            if(lower.equals("cloudflare")||lower.equals("cloudflare:")||lower.equals("[cloudflare]")){
                if(seenCloudflare)throw new IOException("La sección Cloudflare está repetida.");seenCloudflare=true;section="cloudflare";continue;
            }
            int colon=line.indexOf(':');if(colon<0||section.isEmpty())throw new IOException("Formato incorrecto: usá las secciones Gemini y Cloudflare.");
            String label=line.substring(0,colon).trim().toLowerCase(Locale.ROOT),value=line.substring(colon+1).trim();
            if(label.equals("api")){
                if(!value.matches("[A-Za-z0-9_.~-]{10,1024}"))throw new IOException("Una clave API está vacía o contiene caracteres no válidos.");
                if(section.equals("gemini")){if(gemini!=null)throw new IOException("API de Gemini repetida.");gemini=value;}
                else{if(cloudflare!=null)throw new IOException("API de Cloudflare repetida.");cloudflare=value;}
            }else if(label.equals("id")&&section.equals("cloudflare")){
                if(account!=null)throw new IOException("Account ID repetido.");
                if(!value.matches("[a-fA-F0-9]{32}"))throw new IOException("El Account ID debe tener 32 caracteres hexadecimales.");account=value;
            }else throw new IOException("Campo desconocido o fuera de su sección.");
        }
        if(gemini==null||cloudflare==null||account==null)throw new IOException("Faltan credenciales: se necesitan las dos API y el ID de Cloudflare.");
        return new ApiImport(gemini,cloudflare,account);
    }
}
