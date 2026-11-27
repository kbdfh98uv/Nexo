package com.nexo.assistant;

import android.app.*;
import android.content.*;
import android.content.res.Configuration;
import android.database.Cursor;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.provider.OpenableColumns;
import android.text.InputType;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

public final class MainActivity extends Activity {
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final java.util.concurrent.ExecutorService io=java.util.concurrent.Executors.newSingleThreadExecutor();
    private int bg,panel,accent,fg,muted,border,userBg,soft,onAccent; private boolean light;
    private LinearLayout root, transcript, composer, attachedRow;
    private ScrollView scroll; private EditText input; private TextView modeButton,effortButton,status,streamText;
    private JSONArray chats=new JSONArray(); private JSONObject chat; private JSONArray attachments=new JSONArray();
    private String key="",model="gemini-3.1-flash-lite",custom="",theme="Oscuro",effort="MINIMAL";
    private static final String[] EFFORTS={"MINIMAL","LOW","MEDIUM","HIGH"}, EFFORT_LABELS={"Mínimo","Bajo","Medio","Máximo"};
    private boolean busy,follow=true,destroyed; private Gemini job; private final StringBuilder pending=new StringBuilder(); private JSONObject latestUsage; private final StringBuilder answer=new StringBuilder(); private long started;
    private final Runnable flush=new Runnable(){public void run(){flushNow();if(busy&&!destroyed)ui.postDelayed(this,60);}};
    private int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
    private int color(String v){return Color.parseColor(v);}
    private JSONObject obj(Object... kv){JSONObject o=new JSONObject();try{for(int i=0;i<kv.length;i+=2)o.put((String)kv[i],kv[i+1]);}catch(JSONException e){throw new IllegalStateException(e);}return o;}
    private void put(JSONObject o,String k,Object v){try{o.put(k,v);}catch(JSONException e){throw new IllegalStateException(e);}}
    @Override public void onCreate(Bundle b){super.onCreate(b);getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);load();if(chat==null)newChat();else render();}
    @Override protected void onDestroy(){destroyed=true;if(job!=null)job.cancel();ui.removeCallbacks(flush);io.shutdown();super.onDestroy();}
    @Override public void onConfigurationChanged(Configuration c){super.onConfigurationChanged(c);if(!busy)render();}
    private void load(){android.content.SharedPreferences p=getSharedPreferences("preferences",0);model=p.getString("model",model);custom=p.getString("custom","");theme=p.getString("theme","Oscuro");effort=p.getString("effort","MINIMAL");String active=p.getString("active","");try{android.util.AtomicFile file=new android.util.AtomicFile(new File(getFilesDir(),"chats.json"));chats=new JSONArray(new String(file.readFully(),StandardCharsets.UTF_8));for(int i=0;i<chats.length();i++){JSONObject c=chats.getJSONObject(i);if(c.optString("id").equals(active))chat=c;}if(chat==null&&chats.length()>0)chat=chats.optJSONObject(0);}catch(FileNotFoundException e){}catch(Exception e){File old=new File(getFilesDir(),"chats.json");if(old.exists())old.renameTo(new File(getFilesDir(),"chats-corrupt-"+System.currentTimeMillis()+".json"));chats=new JSONArray();chat=null;toast("No se pudo leer el historial. Revisá los archivos locales.");}}
    private void save(){if(chat==null)return;getSharedPreferences("preferences",0).edit().putString("model",model).putString("custom",custom).putString("theme",theme).putString("effort",effort).putString("active",chat.optString("id")).apply();final byte[] bytes=chats.toString().getBytes(StandardCharsets.UTF_8);try{io.execute(()->{android.util.AtomicFile f=new android.util.AtomicFile(new File(getFilesDir(),"chats.json"));FileOutputStream out=null;try{out=f.startWrite();out.write(bytes);f.finishWrite(out);}catch(IOException e){if(out!=null)f.failWrite(out);ui.post(()->toast("No se pudo guardar el historial"));}});}catch(java.util.concurrent.RejectedExecutionException ignored){}}
    private void newChat(){if(busy)return;chat=obj("id",UUID.randomUUID().toString(),"title","Nuevo chat","mode",0,"messages",new JSONArray());chats.put(chat);attachments=new JSONArray();save();render();}
    private JSONArray messages(){return chat.optJSONArray("messages");}
    private void palette(){
        light=theme.equals("Claro")||(theme.equals("Automático")&&(getResources().getConfiguration().uiMode&Configuration.UI_MODE_NIGHT_MASK)!=Configuration.UI_MODE_NIGHT_YES);
        bg=color(light?"#F7F9F6":"#0A1510");panel=color(light?"#FFFFFF":"#14251D");accent=color(light?"#246D48":"#A0F5B5");fg=color(light?"#14251C":"#F2F5F3");muted=color(light?"#536B5E":"#A5B5AC");border=color(light?"#DCE5DE":"#2B4437");userBg=color(light?"#E1F1E5":"#233E30");soft=color(light?"#EAF0EA":"#192F23");onAccent=color(light?"#FFFFFF":"#092016");
        getWindow().setStatusBarColor(bg);getWindow().setNavigationBarColor(bg);getWindow().getDecorView().setSystemUiVisibility(light?View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR:0);
    }
    private GradientDrawable shape(int fill,int stroke,int radius){GradientDrawable g=new GradientDrawable();g.setColor(fill);g.setCornerRadius(dp(radius));if(stroke!=0)g.setStroke(dp(1),stroke);return g;}
    private Drawable touch(int fill,int stroke,int radius){return new RippleDrawable(ColorStateList.valueOf(light?0x14246D48:0x28A0F5B5),shape(fill,stroke,radius),shape(Color.WHITE,0,radius));}
    private LinearLayout col(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    private TextView text(String s,int size,int c){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(c);t.setFontFeatureSettings("kern");t.setTypeface(Typeface.create("sans-serif",Typeface.NORMAL));t.setIncludeFontPadding(false);return t;}
    private void weight(TextView t,int w){if(Build.VERSION.SDK_INT>=28)t.setTypeface(Typeface.create(Typeface.create("sans-serif",0),w,false));else t.setTypeface(Typeface.create(w>=600?"sans-serif-medium":"sans-serif",0));}
    private TextView button(String s,Runnable action){TextView t=text(s,13,fg);weight(t,500);t.setGravity(Gravity.CENTER);t.setPadding(dp(12),dp(10),dp(12),dp(10));t.setMinHeight(dp(44));t.setBackground(touch(soft,0,22));t.setOnClickListener(v->action.run());t.setFocusable(true);return t;}
    private void gap(LinearLayout l,int n){View v=new View(this);l.addView(v,new LinearLayout.LayoutParams(l.getOrientation()==LinearLayout.VERTICAL?1:dp(n),l.getOrientation()==LinearLayout.VERTICAL?dp(n):1));}
    private void divider(LinearLayout l){View v=new View(this);v.setBackgroundColor(border);l.addView(v,new LinearLayout.LayoutParams(-1,dp(1)));}
    // Small original line icons; all strokes share a 24-unit grid.
    private final class Glyph extends Drawable {
        private final String kind; private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        Glyph(String kind,int c){this.kind=kind;p.setColor(c);p.setStrokeWidth(1.65f);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);p.setStyle(Paint.Style.STROKE);}
        private void line(Canvas c,float... v){Path a=new Path();a.moveTo(v[0],v[1]);for(int i=2;i<v.length;i+=2)a.lineTo(v[i],v[i+1]);c.drawPath(a,p);}
        @Override public void draw(Canvas c){c.save();c.translate(getBounds().left,getBounds().top);c.scale(getBounds().width()/24f,getBounds().height()/24f);
            switch(kind){
                case "menu": line(c,4,7,20,7);line(c,4,12,16,12);line(c,4,17,12,17);break;
                case "plus":line(c,12,5,12,19);line(c,5,12,19,12);break;
                case "send":line(c,12,20,12,4);line(c,5,11,12,4,19,11);break;
                case "stop":c.drawRoundRect(6,6,18,18,2,2,p);break;
                case "code":line(c,8,5,2,12,8,19);line(c,16,5,22,12,16,19);line(c,14,3,10,21);break;
                case "book":c.drawRoundRect(3,4,12,20,2,2,p);c.drawRoundRect(12,4,21,20,2,2,p);break;
                case "edit":line(c,4,20,5,14,16,3,21,8,10,19,4,20);line(c,13,6,18,11);break;
                case "bulb":c.drawArc(5,2,19,16,0,360,false,p);line(c,8,15,9,19,15,19,16,15);line(c,10,22,14,22);break;
                case "attach":{Path q=new Path();q.moveTo(8,13);q.lineTo(14,7);q.cubicTo(19,2,23,8,19,12);q.lineTo(11,20);q.cubicTo(5,26,0,18,5,13);q.lineTo(13,5);c.drawPath(q,p);break;}
                case "settings":c.drawCircle(12,12,7,p);c.drawCircle(12,12,2.5f,p);for(int i=0;i<8;i++){double a=i*Math.PI/4;line(c,12+7*(float)Math.cos(a),12+7*(float)Math.sin(a),12+10*(float)Math.cos(a),12+10*(float)Math.sin(a));}break;
                case "copy":c.drawRoundRect(8,8,21,21,2,2,p);line(c,5,16,3,16,3,3,16,3,16,5);break;
                case "retry":c.drawArc(4,4,20,20,35,290,false,p);line(c,20,3,20,9,14,9);break;
                default:{Path q=new Path();q.moveTo(12,2);q.quadTo(13.8f,10.2f,22,12);q.quadTo(13.8f,13.8f,12,22);q.quadTo(10.2f,13.8f,2,12);q.quadTo(10.2f,10.2f,12,2);q.close();c.drawPath(q,p);}
            }c.restore();}
        @Override public void setAlpha(int a){p.setAlpha(a);}
        @Override public void setColorFilter(ColorFilter f){p.setColorFilter(f);}
        @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
    }
    private ImageView icon(String kind,int c,int size){ImageView v=new ImageView(this);v.setImageDrawable(new Glyph(kind,c));v.setScaleType(ImageView.ScaleType.FIT_CENTER);v.setLayoutParams(new LinearLayout.LayoutParams(dp(size),dp(size)));return v;}
    private ImageView iconButton(String kind,String label,int fill,int c,Runnable action){ImageView v=icon(kind,c,46);v.setPadding(dp(12),dp(12),dp(12),dp(12));v.setBackground(touch(fill,0,23));v.setContentDescription(label);v.setOnClickListener(x->action.run());v.setFocusable(true);return v;}
    private final class Atmosphere extends Drawable {
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);private Shader upper,lower;
        @Override protected void onBoundsChange(Rect b){float w=b.width(),h=b.height();if(w<1||h<1)return;upper=new RadialGradient(w*.88f,h*.09f,w*.95f,light?0x2246B879:0x2435B56A,Color.TRANSPARENT,Shader.TileMode.CLAMP);lower=new RadialGradient(w*.04f,h*.74f,w*.8f,light?0x1257A878:0x142E895A,Color.TRANSPARENT,Shader.TileMode.CLAMP);}
        @Override public void draw(Canvas c){c.drawColor(bg);if(upper!=null){p.setShader(upper);c.drawRect(getBounds(),p);p.setShader(lower);c.drawRect(getBounds(),p);p.setShader(null);}}
        @Override public void setAlpha(int a){p.setAlpha(a);}
        @Override public void setColorFilter(ColorFilter f){p.setColorFilter(f);}
        @Override public int getOpacity(){return PixelFormat.OPAQUE;}
    }
    private ImageView sendIcon;
    private void setSendState(boolean generating){sendIcon.setImageDrawable(new Glyph(generating?"stop":"send",onAccent));sendIcon.setContentDescription(generating?"Detener generación":"Enviar mensaje");sendIcon.setEnabled(true);}
    private void render(){
        String draft=input==null?"":input.getText().toString();palette();root=col();root.setBackground(new Atmosphere());root.setPadding(dp(16),dp(8),dp(16),dp(8));root.setFocusableInTouchMode(true);setContentView(root);root.requestFocus();
        LinearLayout top=row();top.addView(iconButton("menu","Historial",soft,fg,this::history));gap(top,10);
        LinearLayout brand=col();LinearLayout nameRow=row();nameRow.addView(icon("spark",accent,20));gap(nameRow,5);TextView name=text("nexo.",25,fg);weight(name,750);name.setLetterSpacing(-.045f);nameRow.addView(name);brand.addView(nameRow);gap(brand,3);TextView modelText=text(model,11,muted);modelText.setSingleLine(true);modelText.setEllipsize(android.text.TextUtils.TruncateAt.END);brand.addView(modelText);top.addView(brand,new LinearLayout.LayoutParams(0,-2,1));
        top.addView(iconButton("plus","Nuevo chat",Color.TRANSPARENT,fg,()->{if(!busy){input.setText("");newChat();}}));gap(top,4);top.addView(iconButton("settings","Configuración",soft,fg,this::settings));root.addView(top);gap(root,10);
        status=text(key.isEmpty()?"●  Configurá tu clave de Gemini":"●  Gemini · clave de sesión configurada",11,muted);status.setPadding(dp(3),0,dp(3),0);status.setSingleLine(true);status.setEllipsize(android.text.TextUtils.TruncateAt.END);root.addView(status);gap(root,10);
        scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setVerticalScrollBarEnabled(false);scroll.setClipToPadding(false);transcript=col();transcript.setPadding(dp(2),dp(12),dp(2),dp(16));scroll.addView(transcript,new ScrollView.LayoutParams(-1,-2));root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));scroll.setOnScrollChangeListener((v,x,y,ox,oy)->{if(y!=oy)follow=y+scroll.getHeight()>=transcript.getHeight()-dp(90);});
        if(messages().length()==0)welcome();else for(int i=0;i<messages().length();i++)addMessage(messages().optJSONObject(i),i);
        composer=col();composer.setPadding(dp(12),dp(8),dp(10),dp(10));composer.setBackground(shape(panel,border,29));composer.setElevation(dp(5));attachedRow=col();composer.addView(attachedRow);
        input=new EditText(this);input.setTextColor(fg);input.setHintTextColor(muted);input.setTextSize(16);input.setTypeface(Typeface.create("sans-serif",0));input.setBackgroundColor(Color.TRANSPARENT);input.setPadding(dp(6),dp(11),dp(6),dp(11));input.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);input.setMinLines(1);input.setMaxLines(5);input.setHint(Modes.HINTS[Modes.safe(chat.optInt("mode"))]);input.setText(draft);composer.addView(input,new LinearLayout.LayoutParams(-1,-2));
        LinearLayout bottom=row();bottom.addView(iconButton("attach","Adjuntar archivo",soft,fg,this::pick));gap(bottom,6);
        modeButton=button(Modes.LABELS[Modes.safe(chat.optInt("mode"))]+" ▾",this::chooseMode);modeButton.setSingleLine();modeButton.setEllipsize(android.text.TextUtils.TruncateAt.END);modeButton.setPadding(dp(6),dp(8),dp(6),dp(8));bottom.addView(modeButton,new LinearLayout.LayoutParams(0,dp(44),1.25f));gap(bottom,5);
        effortButton=button(effortLabel()+" ▾",this::chooseEffort);effortButton.setSingleLine();effortButton.setEllipsize(android.text.TextUtils.TruncateAt.END);effortButton.setPadding(dp(4),dp(8),dp(4),dp(8));bottom.addView(effortButton,new LinearLayout.LayoutParams(0,dp(44),1));gap(bottom,7);
        sendIcon=iconButton("send","Enviar mensaje",accent,onAccent,this::sendOrStop);bottom.addView(sendIcon,new LinearLayout.LayoutParams(dp(46),dp(46)));composer.addView(bottom);root.addView(composer);refreshAttachments();gap(root,8);TextView note=text("Nexo puede equivocarse. Verificá la información importante.",10,muted);note.setGravity(Gravity.CENTER);root.addView(note);if(messages().length()>0)scrollBottom();
    }
    private void welcome(){
        transcript.setGravity(Gravity.CENTER_VERTICAL);LinearLayout intro=col();intro.setPadding(dp(5),dp(4),dp(5),dp(6));
        LinearLayout mark=row();mark.addView(icon("spark",accent,16));gap(mark,7);TextView eyebrow=text("TU ESPACIO PARA PENSAR",10,accent);eyebrow.setLetterSpacing(.16f);weight(eyebrow,700);mark.addView(eyebrow);intro.addView(mark);gap(intro,16);
        int heroSize=getResources().getConfiguration().screenWidthDp<360?30:36;TextView hero=text("Las buenas ideas\nempiezan con un",heroSize,fg);hero.setLetterSpacing(-.04f);weight(hero,700);hero.setLineSpacing(dp(2),1);intro.addView(hero);
        TextView hello=text("hola.",heroSize+16,accent);hello.setTypeface(Typeface.create("serif",Typeface.ITALIC));hello.setLetterSpacing(-.025f);intro.addView(hello);gap(intro,10);
        TextView desc=text("Preguntá, creá, aprendé y resolvé lo que tengas en mente. Una conversación a la vez.",14,muted);desc.setLineSpacing(dp(4),1);intro.addView(desc);transcript.addView(intro);gap(transcript,18);
        String[] titles={"Escribir código","Aprender algo","Mejorar un texto","Explorar ideas"}, subs={"Creá desde cero","Entendé lo complejo","Encontrá las palabras","Pensá diferente"}, glyphs={"code","book","edit","bulb"},prompts={"Ayudame a escribir código para ","Explicame de forma sencilla ","Ayudame a mejorar este texto: ","Ayudame a explorar ideas sobre "};
        for(int i=0;i<4;i+=2){LinearLayout r=row();r.setGravity(Gravity.TOP);for(int j=i;j<i+2;j++){final int k=j;LinearLayout card=col();card.setPadding(dp(13),dp(12),dp(10),dp(12));card.setBackground(touch(panel,border,22));card.setMinimumHeight(dp(112));ImageView v=icon(glyphs[j],accent,34);v.setBackground(shape(soft,0,12));v.setPadding(dp(7),dp(7),dp(7),dp(7));card.addView(v);gap(card,9);TextView title=text(titles[j],14,fg);weight(title,650);card.addView(title);gap(card,4);TextView sub=text(subs[j],11,muted);card.addView(sub);card.setFocusable(true);card.setOnClickListener(x->{input.setText(prompts[k]);input.setSelection(input.length());input.requestFocus();((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).showSoftInput(input,InputMethodManager.SHOW_IMPLICIT);});r.addView(card,new LinearLayout.LayoutParams(0,-2,1));if(j==i)gap(r,10);}transcript.addView(r);gap(transcript,10);}
    }
    private TextView addMessage(JSONObject m,int index){
        boolean user=m.optString("role").equals("user");LinearLayout card=col();card.setPadding(dp(user?16:3),dp(12),dp(user?16:3),dp(12));if(user)card.setBackground(shape(userBg,0,24));
        LinearLayout labelRow=row();if(!user){ImageView mark=icon("spark",accent,30);mark.setBackground(shape(soft,0,11));mark.setPadding(dp(6),dp(6),dp(6),dp(6));labelRow.addView(mark);gap(labelRow,8);}TextView label=text(user?"Vos":"nexo.",13,user?muted:accent);weight(label,700);labelRow.addView(label);if(!user){gap(labelRow,8);labelRow.addView(text("Gemini",11,muted));}card.addView(labelRow);gap(card,8);
        String value=m.optString("text");JSONArray fs=m.optJSONArray("files");if(fs!=null)for(int i=0;i<fs.length();i++)value+="\n📎 "+fs.optString(i);TextView body=text(value,16,fg);body.setTextIsSelectable(true);body.setLineSpacing(dp(4),1.10f);card.addView(body);
        if(index>=0){gap(card,7);LinearLayout actions=row();actions.addView(iconButton("copy","Copiar mensaje",Color.TRANSPARENT,muted,()->copy(m.optString("text"))));if(!user&&index==messages().length()-1){gap(actions,4);actions.addView(iconButton("retry","Regenerar respuesta",Color.TRANSPARENT,muted,this::regenerate));}card.addView(actions);}
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.setMargins(user?dp(36):0,0,user?0:dp(6),dp(15));transcript.addView(card,p);return body;
    }
    private void copy(String s){((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Nexo",s));toast("Texto copiado");}
    private void scrollBottom(){scroll.post(()->scroll.scrollTo(0,Math.max(0,transcript.getHeight()-scroll.getHeight())));}
    private String effortLabel(){for(int i=0;i<EFFORTS.length;i++)if(EFFORTS[i].equals(effort))return EFFORT_LABELS[i];return EFFORT_LABELS[0];}
    private void chooseMode(){if(busy)return;new AlertDialog.Builder(this).setTitle("Modo de asistencia").setSingleChoiceItems(Modes.LABELS,Modes.safe(chat.optInt("mode")),(d,n)->{put(chat,"mode",n);modeButton.setText(Modes.LABELS[n]+" ▾");input.setHint(Modes.HINTS[n]);save();d.dismiss();}).setNegativeButton("Cancelar",null).show();}
    private void chooseEffort(){if(busy)return;new AlertDialog.Builder(this).setTitle("Razonamiento · Gemini 3.1 Flash-Lite").setItems(EFFORT_LABELS,(d,n)->{effort=EFFORTS[n];effortButton.setText(effortLabel()+" ▾");save();}).show();}
    private void settings(){if(busy){toast("Detené la generación primero");return;}LinearLayout form=col();form.setPadding(dp(20),dp(10),dp(20),dp(10));EditText k=new EditText(this);k.setHint("Clave API Gemini (solo sesión)");k.setText(key);k.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);form.addView(k);EditText m=new EditText(this);m.setHint("Identificador del modelo");m.setText(model);m.setSingleLine();form.addView(m);EditText ins=new EditText(this);ins.setHint("Instrucciones personalizadas");ins.setText(custom);ins.setMaxLines(5);form.addView(ins);Spinner themes=new Spinner(this);String[] ts={"Oscuro","Claro","Automático"};themes.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,ts));themes.setSelection(Arrays.asList(ts).indexOf(theme)<0?0:Arrays.asList(ts).indexOf(theme));form.addView(themes);new AlertDialog.Builder(this).setTitle("Configuración de Nexo").setView(form).setPositiveButton("Guardar",(d,w)->{key=k.getText().toString().trim();model=m.getText().toString().trim();custom=ins.getText().toString();theme=ts[themes.getSelectedItemPosition()];save();render();}).setNegativeButton("Cancelar",null).show();}
    private void history(){if(busy){toast("Detené la generación primero");return;}LinearLayout box=col();box.setPadding(dp(16),dp(8),dp(16),dp(8));EditText search=new EditText(this);search.setHint("Buscar conversaciones");box.addView(search);ScrollView sc=new ScrollView(this);LinearLayout list=col();sc.addView(list);box.addView(sc,new LinearLayout.LayoutParams(-1,dp(320)));AlertDialog d=new AlertDialog.Builder(this).setTitle("Conversaciones").setView(box).setPositiveButton("Cerrar",null).create();Runnable fill=()->{list.removeAllViews();String q=search.getText().toString().toLowerCase(Locale.ROOT);for(int i=chats.length()-1;i>=0;i--){JSONObject c=chats.optJSONObject(i);if(c==null||!c.optString("title").toLowerCase(Locale.ROOT).contains(q))continue;TextView b=button(c.optString("title")+" · "+Modes.LABELS[Modes.safe(c.optInt("mode"))],()->{chat=c;attachments=new JSONArray();input.setText("");save();d.dismiss();render();});b.setOnLongClickListener(v->{new AlertDialog.Builder(this).setTitle(c.optString("title")).setItems(new String[]{"Renombrar","Eliminar"},(x,w)->{if(w==0){EditText n=new EditText(this);n.setText(c.optString("title"));new AlertDialog.Builder(this).setTitle("Renombrar").setView(n).setPositiveButton("Guardar",(z,y)->{put(c,"title",n.getText().toString());save();d.dismiss();history();}).setNegativeButton("Cancelar",null).show();}else new AlertDialog.Builder(this).setMessage("¿Eliminar esta conversación?").setPositiveButton("Eliminar",(z,y)->{for(int j=0;j<chats.length();j++)if(chats.optJSONObject(j)==c){chats.remove(j);break;}d.dismiss();if(chat==c){input.setText("");newChat();}else{save();render();}}).setNegativeButton("Cancelar",null).show();}).show();return true;});list.addView(b);gap(list,6);}};search.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}public void onTextChanged(CharSequence s,int a,int b,int c){fill.run();}public void afterTextChanged(android.text.Editable e){}});fill.run();d.show();}
    private void pick(){if(busy)return;Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("*/*");i.addCategory(Intent.CATEGORY_OPENABLE);i.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"image/*","application/pdf","text/*","application/json"});try{startActivityForResult(i,14);}catch(ActivityNotFoundException e){toast("No hay selector de archivos disponible");}}
    @Override protected void onActivityResult(int r,int result,Intent data){super.onActivityResult(r,result,data);if(r!=14||result!=RESULT_OK||data==null||data.getData()==null)return;Uri uri=data.getData();try{String mime=getContentResolver().getType(uri);String name="Adjunto";try(Cursor c=getContentResolver().query(uri,null,null,null,null)){if(c!=null&&c.moveToFirst()){int idx=c.getColumnIndex(OpenableColumns.DISPLAY_NAME);if(idx>=0)name=c.getString(idx);}}if(mime==null)mime="";if(!mime.startsWith("image/")&&!mime.equals("application/pdf")&&!mime.startsWith("text/")&&!mime.equals("application/json"))throw new IOException("Formato no compatible");byte[] bytes;try(InputStream in=getContentResolver().openInputStream(uri);ByteArrayOutputStream out=new ByteArrayOutputStream()){if(in==null)throw new IOException("Archivo inaccesible");byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1){if(out.size()+n>12*1024*1024)throw new IOException("Máximo 12 MiB por archivo");out.write(b,0,n);}bytes=out.toByteArray();}JSONObject part=mime.startsWith("text/")||mime.equals("application/json")?obj("text","Archivo: "+name+"\n"+new String(bytes,StandardCharsets.UTF_8)):obj("inlineData",obj("mimeType",mime,"data",android.util.Base64.encodeToString(bytes,android.util.Base64.NO_WRAP)));attachments.put(obj("name",name,"part",part));refreshAttachments();}catch(Exception e){toast(e.getMessage());}}
    private void refreshAttachments(){attachedRow.removeAllViews();for(int i=0;i<attachments.length();i++){final int n=i;JSONObject a=attachments.optJSONObject(i);attachedRow.addView(button("📎 "+a.optString("name")+"  ×",()->{if(!busy){attachments.remove(n);refreshAttachments();}}));}}
    private void sendOrStop(){if(busy){if(job!=null){Gemini active=job;new Thread(active::cancel,"nexo-cancel").start();}sendIcon.setEnabled(false);status.setText("Deteniendo…");return;}if(key.isEmpty()){settings();return;}String s=input.getText().toString().trim();if(s.isEmpty()&&attachments.length()==0)return;JSONArray parts=new JSONArray(),names=new JSONArray();if(!s.isEmpty())parts.put(obj("text",s));for(int i=0;i<attachments.length();i++){JSONObject a=attachments.optJSONObject(i);parts.put(a.optJSONObject("part"));names.put(a.optString("name"));}if(messages().length()==0)put(chat,"title",s.isEmpty()?"Adjunto":s.substring(0,Math.min(45,s.length())));messages().put(obj("role","user","text",s,"parts",parts,"files",names));attachments=new JSONArray();input.setText("");save();render();generate();}
    private void regenerate(){if(busy||messages().length()==0)return;if(key.isEmpty()){settings();return;}int n=messages().length()-1;if(!messages().optJSONObject(n).optString("role").equals("model"))return;messages().remove(n);save();render();generate();}
    private void generate(){if(busy)return;JSONArray hist=new JSONArray();for(int i=0;i<messages().length();i++){JSONObject m=messages().optJSONObject(i);JSONArray p=m.optJSONArray("parts");if(p!=null&&p.length()>0)hist.put(obj("role",m.optString("role"),"parts",p));}final String requestKey=key,requestModel=model,requestEffort=effort,instruction=Modes.INSTRUCTIONS[Modes.safe(chat.optInt("mode"))]+"\n\n"+custom;busy=true;follow=true;started=SystemClock.elapsedRealtime();answer.setLength(0);synchronized(pending){pending.setLength(0);latestUsage=null;}job=new Gemini();final Gemini g=job;setSendState(true);status.setText("Generando respuesta…");streamText=addMessage(obj("role","model","text",""),-1);ui.post(flush);new Thread(()->{String error=null;try{g.run(requestKey,requestModel,requestEffort,instruction,hist,(delta,usage)->{synchronized(pending){pending.append(delta);if(usage!=null)latestUsage=usage;}});}catch(Exception e){error=g.cancelled?"Generación detenida":(e.getMessage()==null?"Error de conexión":e.getMessage());}String err=error;ui.post(()->finish(g,err));},"nexo-stream").start();}
    private void flushNow(){String s;synchronized(pending){s=pending.toString();pending.setLength(0);}if(!s.isEmpty()&&streamText!=null){answer.append(s);streamText.append(s);if(follow)scrollBottom();}}
    private void finish(Gemini g,String err){if(destroyed||g!=job)return;flushNow();busy=false;ui.removeCallbacks(flush);String response=answer.toString();JSONObject usage; synchronized(pending){usage=latestUsage;}if(!response.isEmpty()){JSONArray p=err==null&&g.parts.length()>0?g.parts:new JSONArray().put(obj("text",response));messages().put(obj("role","model","text",response,"parts",p,"interrupted",err!=null));}job=null;save();render();String info=err==null?"Respuesta finalizada":err;if(usage!=null)info+=" · "+usage.optInt("totalTokenCount")+" tokens";info+=" · "+(SystemClock.elapsedRealtime()-started)/1000.0+" s";status.setText(info);}
    private void toast(String s){Toast.makeText(this,s==null?"Error":s,Toast.LENGTH_SHORT).show();}
}
