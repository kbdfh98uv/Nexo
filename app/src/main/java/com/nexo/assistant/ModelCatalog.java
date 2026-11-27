package com.nexo.assistant;
final class ModelCatalog {
    static final String PREFIX="@cf/black-forest-labs/";
    static final String[] IMAGE_IDS={PREFIX+"flux-2-klein-4b",PREFIX+"flux-2-klein-9b",PREFIX+"flux-2-dev",PREFIX+"flux-1-schnell"};
    static final String[] IMAGE_NAMES={"FLUX.2 Klein 4B","FLUX.2 Klein 9B","FLUX.2 Dev","FLUX.1 Schnell"};
    static final String[] IMAGE_DESCRIPTIONS={"Económico · generación y edición","Equilibrado · mejor calidad que 4B","Detalle y realismo · mayor consumo","Clásico · rápido, solo texto a imagen"};
    static final String[] TEXT_IDS={"gemini-3.1-flash-lite","gemini-3.5-flash-lite","gemini-3.6-flash","gemini-3.8-flash","gemini-3.1-pro-preview","gemini-4-hydrogen","gemini-4-argon","gemini-4-neon","gemini-4-carbon"};
    static final String[] TEXT_NAMES={"Gemini 3.1 Flash-Lite","Gemini 3.5 Flash-Lite","Gemini 3.6 Flash","Gemini 3.8 Flash","Gemini 3.1 Pro Preview","Gemini 4 Hydrogen","Gemini 4 Argon","Gemini 4 Neon","Gemini 4 Carbon"};
    static final String[] TEXT_DESCRIPTIONS={"Ligero · modelo anterior","Rápido · uso cotidiano","Equilibrado · tareas variadas","Avanzado · programación","Razonamiento · vista previa","Avanzado · tareas complejas","Eficiente · razonamiento avanzado","Avanzado · código y ciencia","Máxima capacidad · tareas difíciles"};
    static final String[] ASPECT_NAMES={"Cuadrada · 1024 × 1024","Horizontal · 1344 × 768","Vertical · 768 × 1344","Compacta · 512 × 512"};
    static final int[][] SIZES={{1024,1024},{1344,768},{768,1344},{512,512}};
    static boolean validImage(String id){for(String s:IMAGE_IDS)if(s.equals(id))return true;return false;}
    static boolean flux2(String id){return validImage(id)&&!IMAGE_IDS[3].equals(id);}
    static String imageName(String id){for(int i=0;i<IMAGE_IDS.length;i++)if(IMAGE_IDS[i].equals(id))return IMAGE_NAMES[i];return id;}
    static String textName(String id){for(int i=0;i<TEXT_IDS.length;i++)if(TEXT_IDS[i].equals(id))return TEXT_NAMES[i];return id;}
    static int sizeIndex(int value){return value>=0&&value<SIZES.length?value:0;}
    static String thinking(String model,String requested){
        if(model.equals("gemini-3.1-flash-lite")||model.equals("gemini-3.5-flash-lite")||model.equals("gemini-3.6-flash")||model.equals("gemini-3-flash-preview"))return requested;
        if(model.equals("gemini-3.8-flash")||model.equals("gemini-3.1-pro-preview")||model.startsWith("gemini-4-"))return "MINIMAL".equals(requested)?"LOW":requested;
        return "";
    }
}