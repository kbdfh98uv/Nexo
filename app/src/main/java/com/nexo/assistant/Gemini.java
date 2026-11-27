package com.nexo.assistant;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import org.json.*;
final class Gemini {
    interface Sink { void update(String delta,JSONObject usage); }
    volatile HttpURLConnection connection;
    volatile boolean cancelled, incomplete;
    final JSONArray parts=new JSONArray();
    void cancel(){cancelled=true;HttpURLConnection c=connection;if(c!=null)c.disconnect();}
    void run(String key,String model,String effort,String instruction,JSONArray history,Sink sink) throws Exception {
        if(!model.matches("[a-zA-Z0-9._-]+"))throw new IOException("Nombre de modelo inválido");
        JSONObject body=new JSONObject().put("contents",history).put("systemInstruction",new JSONObject().put("parts",new JSONArray().put(new JSONObject().put("text",instruction))));
        if(model.startsWith("gemini-3.1-flash-lite"))body.put("generationConfig",new JSONObject().put("thinkingConfig",new JSONObject().put("thinkingLevel",effort)));
        byte[] bytes=body.toString().getBytes(StandardCharsets.UTF_8);if(bytes.length>19*1024*1024)throw new IOException("La conversación supera 19 MiB; iniciá otro chat.");
        if(cancelled)throw new InterruptedIOException();
        HttpURLConnection c=(HttpURLConnection)new URL("https://generativelanguage.googleapis.com/v1beta/models/"+model+":streamGenerateContent?alt=sse").openConnection();connection=c;
        try {
            if(cancelled)throw new InterruptedIOException();
            c.setInstanceFollowRedirects(false);c.setConnectTimeout(20000);c.setReadTimeout(120000);c.setRequestMethod("POST");c.setDoOutput(true);c.setRequestProperty("x-goog-api-key",key);c.setRequestProperty("Content-Type","application/json");c.setRequestProperty("Accept","text/event-stream");c.setFixedLengthStreamingMode(bytes.length);
            try(OutputStream out=c.getOutputStream()){out.write(bytes);}
            int status=c.getResponseCode();if(status!=200){String msg="HTTP "+status; if(status==429)msg+=" — cuota o límite de solicitudes";if(status==401||status==403)msg+=" — revisá la clave y permisos";throw new IOException(msg);}
            try(BufferedReader reader=new BufferedReader(new InputStreamReader(c.getInputStream(),StandardCharsets.UTF_8))){Sse.read(reader,data->{
                if(cancelled)throw new InterruptedIOException();if(data.equals("[DONE]"))return;
                JSONObject event=new JSONObject(data);if(event.has("error"))throw new IOException(event.getJSONObject("error").optString("message","Error del proveedor"));
                JSONObject feedback=event.optJSONObject("promptFeedback");if(feedback!=null&&!feedback.optString("blockReason").isEmpty())throw new IOException("Solicitud bloqueada: "+feedback.optString("blockReason"));
                JSONArray candidates=event.optJSONArray("candidates");StringBuilder delta=new StringBuilder();if(candidates!=null&&candidates.length()>0){JSONObject cand=candidates.getJSONObject(0);JSONObject content=cand.optJSONObject("content");if(content!=null){JSONArray p=content.optJSONArray("parts");if(p!=null)for(int i=0;i<p.length();i++){JSONObject part=p.getJSONObject(i);if(!part.optBoolean("thought",false)){delta.append(part.optString("text"));parts.put(part);}else if(part.has("thoughtSignature")){parts.put(part);}}}String finish=cand.optString("finishReason");if(finish.equals("MAX_TOKENS"))incomplete=true;if(!finish.isEmpty()&&!finish.equals("STOP")&&!finish.equals("MAX_TOKENS"))throw new IOException("Generación finalizada: "+finish);}
                sink.update(delta.toString(),event.optJSONObject("usageMetadata"));
            });}
        } finally {c.disconnect();connection=null;}
    }
}
