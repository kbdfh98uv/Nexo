package com.nexo.assistant;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import org.json.*;
final class Gemini {
    interface Sink { void update(String delta,JSONObject usage); }
    volatile HttpURLConnection connection;
    volatile boolean cancelled, incomplete;
    final JSONArray parts=new JSONArray(); JSONObject imageCall;
    void cancel(){cancelled=true;HttpURLConnection c=connection;if(c!=null)c.disconnect();}
    void run(String key,String model,String effort,String instruction,JSONArray history,boolean allowImage,Sink sink) throws Exception {
        if(!model.matches("[a-zA-Z0-9._-]+"))throw new IOException("Nombre de modelo inválido");
        JSONObject body=new JSONObject().put("contents",history).put("systemInstruction",new JSONObject().put("parts",new JSONArray().put(new JSONObject().put("text",instruction))));
        if(allowImage){JSONObject fields=new JSONObject().put("prompt",new JSONObject().put("type","STRING").put("description","Descripción visual autónoma, máximo 2048 caracteres, incluye el contexto y cambios pedidos.")).put("use_previous_image",new JSONObject().put("type","BOOLEAN").put("description","Editar la última imagen generada; false para una imagen nueva.")).put("caption",new JSONObject().put("type","STRING").put("description","Frase breve para mostrar solo si se generó la imagen."));JSONObject decl=new JSONObject().put("name",VisualTool.NAME).put("description","Genera o edita una imagen real usando el proveedor visual elegido en NexoAI.").put("parameters",new JSONObject().put("type","OBJECT").put("properties",fields).put("required",new JSONArray().put("prompt").put("use_previous_image").put("caption")));body.put("tools",new JSONArray().put(new JSONObject().put("functionDeclarations",new JSONArray().put(decl)))).put("toolConfig",new JSONObject().put("functionCallingConfig",new JSONObject().put("mode","AUTO")));}
        String level=ModelCatalog.thinking(model,effort);if(!level.isEmpty())body.put("generationConfig",new JSONObject().put("thinkingConfig",new JSONObject().put("thinkingLevel",level)));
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
                JSONArray candidates=event.optJSONArray("candidates");StringBuilder delta=new StringBuilder();if(candidates!=null&&candidates.length()>0){JSONObject cand=candidates.getJSONObject(0);JSONObject content=cand.optJSONObject("content");if(content!=null){JSONArray p=content.optJSONArray("parts");if(p!=null)for(int i=0;i<p.length();i++){JSONObject part=p.getJSONObject(i);JSONObject call=part.optJSONObject("functionCall");if(call!=null){if(!allowImage||!VisualTool.NAME.equals(call.optString("name"))||imageCall!=null)throw new IOException("Llamada de herramienta no admitida.");JSONObject args=call.optJSONObject("args");if(args==null||!VisualTool.validPrompt(args.optString("prompt"))||!(args.opt("use_previous_image") instanceof Boolean))throw new IOException("No se recibió una solicitud de imagen válida.");imageCall=args;continue;}if(!part.optBoolean("thought",false)){delta.append(part.optString("text"));parts.put(part);}else if(part.has("thoughtSignature")){parts.put(part);}}}String finish=cand.optString("finishReason");if(finish.equals("MAX_TOKENS"))incomplete=true;if(!finish.isEmpty()&&!finish.equals("STOP")&&!finish.equals("MAX_TOKENS"))throw new IOException("Generación finalizada: "+finish);}
                sink.update(delta.toString(),event.optJSONObject("usageMetadata"));
            });}
        } finally {c.disconnect();connection=null;}
    }

    boolean hasImage(){for(int i=0;i<parts.length();i++){JSONObject p=parts.optJSONObject(i),b=p==null?null:p.optJSONObject("inlineData");if(b!=null&&b.optString("mimeType").startsWith("image/")&&!b.optString("data").isEmpty())return true;}return false;}
    void runImage(String key,String model,JSONArray history,Sink sink)throws Exception{
        if(!model.matches("[a-zA-Z0-9._-]+"))throw new IOException("Nombre de modelo inválido");
        JSONObject body=new JSONObject().put("contents",history).put("generationConfig",new JSONObject().put("responseModalities",new JSONArray().put("TEXT").put("IMAGE")));
        byte[] bytes=body.toString().getBytes(StandardCharsets.UTF_8);if(bytes.length>19*1024*1024)throw new IOException("La solicitud de imagen supera 19 MiB.");
        if(cancelled)throw new InterruptedIOException();HttpURLConnection c=(HttpURLConnection)new URL("https://generativelanguage.googleapis.com/v1beta/models/"+model+":generateContent").openConnection();connection=c;
        try{if(cancelled)throw new InterruptedIOException();c.setInstanceFollowRedirects(false);c.setConnectTimeout(20000);c.setReadTimeout(180000);c.setRequestMethod("POST");c.setDoOutput(true);c.setRequestProperty("x-goog-api-key",key);c.setRequestProperty("Content-Type","application/json");c.setFixedLengthStreamingMode(bytes.length);try(OutputStream out=c.getOutputStream()){out.write(bytes);}
            int status=c.getResponseCode();if(status!=200)throw new IOException("HTTP "+status);
            byte[] raw;try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1){if(cancelled)throw new InterruptedIOException();if(out.size()+n>24*1024*1024)throw new IOException("La imagen supera el límite de respuesta.");out.write(buf,0,n);}raw=out.toByteArray();}
            JSONObject result=new JSONObject(new String(raw,StandardCharsets.UTF_8));JSONArray candidates=result.optJSONArray("candidates");StringBuilder text=new StringBuilder();
            if(candidates!=null&&candidates.length()>0){JSONObject candidate=candidates.getJSONObject(0);JSONObject content=candidate.optJSONObject("content");JSONArray output=content==null?null:content.optJSONArray("parts");if(output!=null)for(int i=0;i<output.length();i++){JSONObject p=output.getJSONObject(i);if(p.optBoolean("thought",false))continue;JSONObject inline=p.optJSONObject("inlineData");if(inline!=null&&inline.optString("mimeType").startsWith("image/")&&!inline.optString("data").isEmpty())parts.put(p);else if(p.has("text")){text.append(p.optString("text"));parts.put(p);}}}
            if(cancelled)throw new InterruptedIOException();sink.update(text.toString(),result.optJSONObject("usageMetadata"));if(!hasImage())throw new IOException("El modelo no devolvió una imagen. Revisá el texto o probá otra solicitud.");
        }finally{c.disconnect();connection=null;}
    }

    void runCloudImage(String account,String token,String model,String prompt,JSONArray history,int width,int height,Sink sink)throws Exception{
        if(!account.matches("[a-fA-F0-9]{32}")||token.isEmpty())throw new IOException("Configurá las credenciales de Cloudflare.");
        if(prompt.trim().isEmpty()||prompt.length()>2048)throw new IOException("FLUX necesita una descripción de hasta 2048 caracteres.");
        if(!ModelCatalog.validImage(model))throw new IOException("Modelo de Cloudflare no válido.");boolean flux2=ModelCatalog.flux2(model);String boundary="NexoAI"+java.util.UUID.randomUUID().toString().replace("-","");byte[] bytes=flux2?imageMultipart(boundary,model,prompt,history,width,height):new JSONObject().put("prompt",prompt).put("steps",4).toString().getBytes(StandardCharsets.UTF_8);
        if(cancelled)throw new InterruptedIOException();
        HttpURLConnection c=(HttpURLConnection)new URL("https://api.cloudflare.com/client/v4/accounts/"+account+"/ai/run/"+model).openConnection();connection=c;
        try{
            if(cancelled)throw new InterruptedIOException();c.setInstanceFollowRedirects(false);c.setConnectTimeout(20000);c.setReadTimeout(180000);c.setRequestMethod("POST");c.setDoOutput(true);c.setRequestProperty("Authorization","Bearer "+token);c.setRequestProperty("Content-Type",flux2?"multipart/form-data; boundary="+boundary:"application/json");c.setRequestProperty("Accept","application/json, image/*");c.setFixedLengthStreamingMode(bytes.length);
            try(OutputStream out=c.getOutputStream()){out.write(bytes);}
            int status=c.getResponseCode();if(status!=200)throw new IOException("HTTP "+status);
            byte[] raw;try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1){if(cancelled)throw new InterruptedIOException();if(out.size()+n>16*1024*1024)throw new IOException("La imagen supera el límite de respuesta.");out.write(buf,0,n);}raw=out.toByteArray();}
            String contentType=c.getContentType();String data;
            if(contentType!=null&&contentType.startsWith("image/"))data=android.util.Base64.encodeToString(raw,android.util.Base64.NO_WRAP);
            else{JSONObject envelope=new JSONObject(new String(raw,StandardCharsets.UTF_8));JSONObject result=envelope.optJSONObject("result");if(!envelope.optBoolean("success",true)||result==null)throw new IOException("Cloudflare no pudo generar la imagen. Revisá la cuota y los permisos en su panel.");data=result.optString("image");}
            if(data.isEmpty())throw new IOException("Cloudflare no devolvió una imagen.");
            byte[] image=android.util.Base64.decode(data,android.util.Base64.DEFAULT);if(image.length<12)throw new IOException("Imagen inválida.");
            String mime;if((image[0]&255)==255&&(image[1]&255)==216)mime="image/jpeg";else if((image[0]&255)==137&&image[1]==80&&image[2]==78&&image[3]==71)mime="image/png";else if(image[0]==82&&image[1]==73&&image[2]==70&&image[3]==70&&image[8]==87&&image[9]==69&&image[10]==66&&image[11]==80)mime="image/webp";else throw new IOException("Formato de imagen no compatible.");
            if(cancelled)throw new InterruptedIOException();
            parts.put(new JSONObject().put("inlineData",new JSONObject().put("mimeType",mime).put("data",data)));sink.update("Imagen generada con "+ModelCatalog.imageName(model)+".",null);
        }finally{c.disconnect();connection=null;}
    }

    private void writeUtf8(OutputStream out,String s)throws IOException{out.write(s.getBytes(StandardCharsets.UTF_8));}
    private void formField(OutputStream out,String boundary,String name,String value)throws IOException{writeUtf8(out,"--"+boundary+"\r\nContent-Disposition: form-data; name=\""+name+"\"\r\n\r\n"+value+"\r\n");}
    private byte[] imageMultipart(String boundary,String model,String prompt,JSONArray history,int width,int height)throws Exception{
        ByteArrayOutputStream out=new ByteArrayOutputStream();formField(out,boundary,"prompt",prompt);formField(out,boundary,"width",Integer.toString(width));formField(out,boundary,"height",Integer.toString(height));
        if(model.equals(ModelCatalog.IMAGE_IDS[2]))formField(out,boundary,"steps","28");
        JSONObject last=history.optJSONObject(history.length()-1);JSONArray input=last==null?null:last.optJSONArray("parts");int refs=0;
        if(input!=null)for(int i=0;i<input.length();i++){JSONObject part=input.optJSONObject(i),blob=part==null?null:part.optJSONObject("inlineData");if(blob==null)continue;if(!blob.optString("mimeType").startsWith("image/"))throw new IOException("Solo se admiten imágenes de referencia.");if(refs>=4)throw new IOException("Máximo cuatro referencias.");if(cancelled)throw new InterruptedIOException();
            byte[] raw=android.util.Base64.decode(blob.optString("data"),android.util.Base64.DEFAULT);
            android.graphics.BitmapFactory.Options opts=new android.graphics.BitmapFactory.Options();opts.inJustDecodeBounds=true;android.graphics.BitmapFactory.decodeByteArray(raw,0,raw.length,opts);if(opts.outWidth<=0||opts.outHeight<=0)throw new IOException("No se pudo leer una imagen de referencia.");
            int sample=1;while(Math.max(opts.outWidth,opts.outHeight)/sample>960&&sample<32768)sample*=2;opts.inJustDecodeBounds=false;opts.inSampleSize=sample;android.graphics.Bitmap bmp=android.graphics.BitmapFactory.decodeByteArray(raw,0,raw.length,opts);if(bmp==null)throw new IOException("Imagen de referencia inválida.");
            android.graphics.Bitmap scaled=bmp;try{int max=Math.max(bmp.getWidth(),bmp.getHeight());if(max>480){float scale=480f/max;scaled=android.graphics.Bitmap.createScaledBitmap(bmp,Math.max(1,Math.round(bmp.getWidth()*scale)),Math.max(1,Math.round(bmp.getHeight()*scale)),true);}writeUtf8(out,"--"+boundary+"\r\nContent-Disposition: form-data; name=\"input_image_"+refs+"\"; filename=\"reference-"+refs+".jpg\"\r\nContent-Type: image/jpeg\r\n\r\n");if(!scaled.compress(android.graphics.Bitmap.CompressFormat.JPEG,90,out))throw new IOException("No se pudo preparar la referencia.");writeUtf8(out,"\r\n");refs++;}finally{if(scaled!=bmp)scaled.recycle();bmp.recycle();}
        }
        writeUtf8(out,"--"+boundary+"--\r\n");return out.toByteArray();
    }
}
