package com.nexo.assistant;
import java.io.*;
final class Sse {
    interface Sink { void event(String data) throws Exception; }
    static void read(BufferedReader r, Sink sink) throws Exception {
        StringBuilder data=new StringBuilder(); String line;
        while((line=r.readLine())!=null){
            if(Thread.currentThread().isInterrupted()) throw new InterruptedIOException();
            if(line.isEmpty()){if(data.length()>0){sink.event(data.toString());data.setLength(0);}continue;}
            if(line.startsWith("data:")){if(data.length()>0)data.append('\n'); String part=line.substring(5); if(part.startsWith(" "))part=part.substring(1);data.append(part);if(data.length()>20*1024*1024)throw new IOException("Evento demasiado grande");}
        }
        if(data.length()>0)sink.event(data.toString());
    }
}
