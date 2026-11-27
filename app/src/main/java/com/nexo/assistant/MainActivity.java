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
import io.noties.markwon.Markwon;
import io.noties.markwon.AbstractMarkwonPlugin;
import io.noties.markwon.MarkwonConfiguration;
import io.noties.markwon.core.MarkwonTheme;
import io.noties.markwon.ext.tables.TablePlugin;
import io.noties.markwon.ext.strikethrough.StrikethroughPlugin;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

public final class MainActivity extends Activity {
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final java.util.concurrent.ExecutorService io=java.util.concurrent.Executors.newSingleThreadExecutor();
    private int bg,panel,accent,fg,muted,border,userBg,soft,onAccent; private boolean light;
    private Markwon markdown; private CredentialVault vault; private boolean credentialUnavailable, loadingAttachments; private final java.util.concurrent.ExecutorService filesIo=java.util.concurrent.Executors.newSingleThreadExecutor(); private android.speech.tts.TextToSpeech tts; private boolean ttsReady; private String speakingId; private LinearLayout conversationBar; private TextView conversationTitle; private String exportText; private String voiceChatId; private android.animation.ObjectAnimator thinkingAnimation; private boolean animateNextRender; private boolean reduceMotion; private Runnable draftWrite; private String draftId; private LinearLayout statusRow; private TextView retryStatus; private TextView continueStatus; private String exportSuccess="Archivo guardado"; private int firstVisibleMessage; private TextView olderButton; private static final int PAGE_SIZE=24;
    private void initMarkdown(){
        markdown=Markwon.builder(this)
            .usePlugin(StrikethroughPlugin.create())
            .usePlugin(TablePlugin.create(builder -> builder.tableBorderColor(border).tableBorderWidth(dp(1)).tableCellPadding(dp(6)).tableHeaderRowBackgroundColor(soft).tableEvenRowBackgroundColor(panel).tableOddRowBackgroundColor(bg)))
            .usePlugin(new AbstractMarkwonPlugin(){
                @Override public void configureTheme(MarkwonTheme.Builder builder){
                    builder.linkColor(accent).blockMargin(dp(20)).blockQuoteColor(accent).codeTextColor(fg).codeBackgroundColor(soft).codeBlockTextColor(fg).codeBlockBackgroundColor(panel).listItemColor(accent);
                }
                @Override public void configureConfiguration(MarkwonConfiguration.Builder builder){
                    builder.linkResolver((view,link)->{
                        Uri uri=Uri.parse(link);
                        String scheme=uri.getScheme();
                        if(!"https".equalsIgnoreCase(scheme)&&!"http".equalsIgnoreCase(scheme)){toast("Enlace no compatible");return;}
                        if(uri.getHost()==null)return;
                        try{startActivity(new Intent(Intent.ACTION_VIEW,uri));}catch(ActivityNotFoundException ex){toast("No hay una aplicación para abrir este enlace");}
                    });
                }
            }).build();
    }
    private void showMarkdown(TextView target,String source){
        markdown.setMarkdown(target,source);
    }
    private LinearLayout root, transcript, composer, attachedRow;
    private ScrollView scroll; private EditText input; private TextView modeButton,status,streamText; private int defaultMode=0; private boolean importingBackup;
    private JSONArray chats=new JSONArray(); private JSONObject chat; private JSONArray attachments=new JSONArray();
    private String key="",model="gemini-3.1-flash-lite",custom="",systemPrompt=Personality.DEFAULT,theme="Oscuro",effort="MINIMAL";
    private static final String[] EFFORTS={"MINIMAL","LOW","MEDIUM","HIGH"}, EFFORT_LABELS={"Mínimo","Bajo","Medio","Máximo"};
    private boolean busy,follow=true,destroyed; private Gemini job; private final StringBuilder pending=new StringBuilder(); private JSONObject latestUsage; private final StringBuilder answer=new StringBuilder(); private long started;
    private final Runnable flush=new Runnable(){public void run(){flushNow();if(busy&&!destroyed)ui.postDelayed(this,150);}};
    private int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
    private int color(String v){return Color.parseColor(v);}
    private JSONObject obj(Object... kv){JSONObject o=new JSONObject();try{for(int i=0;i<kv.length;i+=2)o.put((String)kv[i],kv[i+1]);}catch(JSONException e){throw new IllegalStateException(e);}return o;}
    private void put(JSONObject o,String k,Object v){try{o.put(k,v);}catch(JSONException e){throw new IllegalStateException(e);}}
    @Override public void onCreate(Bundle b){super.onCreate(b);getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);vault=new CredentialVault(this);try{key=vault.read();}catch(Exception e){credentialUnavailable=true;}load();animateNextRender=true;if(chat==null)newChat();else{restoreAttachments();render();}if(credentialUnavailable)toast("No se pudo recuperar la clave guardada. Volvé a ingresarla en Configuración.");}
    @Override protected void onPause(){persistDraft();super.onPause();}
    @Override protected void onDestroy(){if(draftWrite!=null)ui.removeCallbacks(draftWrite);destroyed=true;stopThinking();if(tts!=null){tts.stop();tts.shutdown();tts=null;}filesIo.shutdownNow();if(job!=null)job.cancel();ui.removeCallbacks(flush);io.shutdown();super.onDestroy();}
    @Override public void onConfigurationChanged(Configuration c){super.onConfigurationChanged(c);if(!busy)render();}
    private void load(){android.content.SharedPreferences p=getSharedPreferences("preferences",0);model=p.getString("model",model);custom=p.getString("custom","");systemPrompt=p.getString("systemPrompt",Personality.DEFAULT);theme=p.getString("theme","Oscuro");effort=p.getString("effort","MINIMAL");fontSize=Math.max(14,Math.min(22,p.getInt("fontSize",16)));reduceMotion=p.getBoolean("reduceMotion",false);defaultMode=Modes.safe(p.getInt("defaultMode",0));String active=p.getString("active","");try{android.util.AtomicFile file=new android.util.AtomicFile(new File(getFilesDir(),"chats.json"));chats=new JSONArray(new String(file.readFully(),StandardCharsets.UTF_8));for(int i=0;i<chats.length();i++){JSONObject c=chats.getJSONObject(i);if(c.optString("id").equals(active))chat=c;}if(chat==null&&chats.length()>0)chat=chats.optJSONObject(0);}catch(FileNotFoundException e){}catch(Exception e){File old=new File(getFilesDir(),"chats.json");if(old.exists())old.renameTo(new File(getFilesDir(),"chats-corrupt-"+System.currentTimeMillis()+".json"));chats=new JSONArray();chat=null;toast("No se pudo leer el historial. Revisá los archivos locales.");}}
    private void save(){if(chat==null)return;getSharedPreferences("preferences",0).edit().putString("model",model).putString("custom",custom).putString("systemPrompt",systemPrompt).putString("theme",theme).putString("effort",effort).putInt("fontSize",fontSize).putBoolean("reduceMotion",reduceMotion).putInt("defaultMode",defaultMode).putString("active",chat.optString("id")).apply();final byte[] bytes=chats.toString().getBytes(StandardCharsets.UTF_8);try{io.execute(()->{android.util.AtomicFile f=new android.util.AtomicFile(new File(getFilesDir(),"chats.json"));FileOutputStream out=null;try{out=f.startWrite();out.write(bytes);f.finishWrite(out);}catch(IOException e){if(out!=null)f.failWrite(out);ui.post(()->toast("No se pudo guardar el historial"));}});}catch(java.util.concurrent.RejectedExecutionException ignored){}}
    private void newChat(){if(busy||loadingAttachments||importingBackup){toast("Esperá a que termine la operación actual.");return;}stopSpeech();persistDraft();chat=obj("id",UUID.randomUUID().toString(),"title","Nuevo chat","mode",defaultMode,"messages",new JSONArray());chats.put(chat);attachments=new JSONArray();animateNextRender=true;save();render();}
    private JSONArray messages(){return chat.optJSONArray("messages");}
    private void restoreAttachments(){JSONArray saved=chat.optJSONArray("pendingAttachments");attachments=saved==null?new JSONArray():saved;}
    private void persistAttachments(){if(attachments.length()==0)chat.remove("pendingAttachments");else put(chat,"pendingAttachments",attachments);save();}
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
                case "down":line(c,12,4,12,20);line(c,5,13,12,20,19,13);break;
                case "chat":c.drawRoundRect(3,3,21,17,5,5,p);line(c,7,17,5,21,12,17);break;
                case "bolt":line(c,13,2,4,14,11,14,10,22,20,9,13,9,13,2);break;
                case "fitness":line(c,7,12,17,12);line(c,4,7,4,17);line(c,7,5,7,19);line(c,17,5,17,19);line(c,20,7,20,17);break;
                case "close":line(c,6,6,18,18);line(c,18,6,6,18);break;
                case "chevron":line(c,8,5,15,12,8,19);break;
                case "share":line(c,12,15,12,3,7,8);line(c,12,3,17,8);line(c,5,12,5,21,19,21,19,12);break;
                case "stop":c.drawRoundRect(6,6,18,18,2,2,p);break;
                case "search":c.drawCircle(10,10,6,p);line(c,14.5f,14.5f,21,21);break;
                case "mic":c.drawRoundRect(9,2,15,14,3,3,p);c.drawArc(5,4,19,18,0,180,false,p);line(c,12,18,12,22);line(c,8,22,16,22);break;
                case "speaker":line(c,3,9,7,9,12,5,12,19,7,15,3,15,3,9);c.drawArc(10,6,22,18,-55,110,false,p);c.drawArc(10,2,26,22,-55,110,false,p);break;
                case "download":line(c,12,3,12,15,7,10);line(c,12,15,17,10);line(c,4,17,4,21,20,21,20,17);break;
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
    private ImageView iconButton(String kind,String label,int fill,int c,Runnable action){ImageView v=icon(kind,c,46);v.setPadding(dp(12),dp(12),dp(12),dp(12));v.setBackground(touch(fill,0,23));v.setContentDescription(label);v.setOnClickListener(x->action.run());v.setTooltipText(label);v.setFocusable(true);return v;}
    private final class Atmosphere extends Drawable {
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);private Shader upper,lower;
        @Override protected void onBoundsChange(Rect b){float w=b.width(),h=b.height();if(w<1||h<1)return;upper=new RadialGradient(w*.88f,h*.09f,w*.95f,light?0x2246B879:0x2435B56A,Color.TRANSPARENT,Shader.TileMode.CLAMP);lower=new RadialGradient(w*.04f,h*.74f,w*.8f,light?0x1257A878:0x142E895A,Color.TRANSPARENT,Shader.TileMode.CLAMP);}
        @Override public void draw(Canvas c){c.drawColor(bg);if(upper!=null){p.setShader(upper);c.drawRect(getBounds(),p);p.setShader(lower);c.drawRect(getBounds(),p);p.setShader(null);}}
        @Override public void setAlpha(int a){p.setAlpha(a);}
        @Override public void setColorFilter(ColorFilter f){p.setColorFilter(f);}
        @Override public int getOpacity(){return PixelFormat.OPAQUE;}
    }
    private ImageView sendIcon, jumpButton; private HorizontalScrollView attachmentStrip; private TextView thinking; private int fontSize=16;
    private void setSendState(boolean generating){sendIcon.setImageDrawable(new Glyph(generating?"stop":"send",onAccent));sendIcon.setContentDescription(generating?"Detener generación":"Enviar mensaje");sendIcon.setEnabled(true);}
    private void render(){
        persistDraft();draftId=chat.optString("id");String draft=getSharedPreferences("drafts",0).getString(draftId,"");palette();initMarkdown();
        FrameLayout outer=new FrameLayout(this);outer.setBackground(new Atmosphere());root=col();root.setPadding(dp(18),dp(8),dp(18),dp(8));root.setFocusableInTouchMode(true);
        FrameLayout.LayoutParams main=new FrameLayout.LayoutParams(Math.min(getResources().getDisplayMetrics().widthPixels,dp(760)),-1,Gravity.CENTER_HORIZONTAL);outer.addView(root,main);setContentView(outer);root.requestFocus();
        LinearLayout top=row();top.addView(iconButton("menu","Historial",soft,fg,this::history));gap(top,12);
        LinearLayout brand=col();LinearLayout nameRow=row();nameRow.addView(icon("spark",accent,19));gap(nameRow,5);TextView name=text("NexoAI",25,fg);weight(name,750);name.setLetterSpacing(-.035f);nameRow.addView(name);brand.addView(nameRow);gap(brand,4);TextView modelText=text("Tu espacio para pensar",11,muted);modelText.setSingleLine(true);modelText.setEllipsize(android.text.TextUtils.TruncateAt.END);brand.addView(modelText);brand.setOnClickListener(v->settings());top.addView(brand,new LinearLayout.LayoutParams(0,-2,1));
        top.addView(iconButton("plus","Nuevo chat",Color.TRANSPARENT,fg,()->{if(!busy)newChat();}));gap(top,4);top.addView(iconButton("settings","Configuración",Color.TRANSPARENT,fg,this::settings));root.addView(top);gap(root,10);
        conversationBar=col();LinearLayout titleRow=row();conversationTitle=text(chat.optString("title"),13,muted);conversationTitle.setSingleLine(true);conversationTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);conversationTitle.setPadding(dp(3),dp(3),dp(3),dp(5));titleRow.addView(conversationTitle,new LinearLayout.LayoutParams(0,-2,1));titleRow.addView(iconButton("search","Buscar dentro del chat",Color.TRANSPARENT,muted,this::findInChat),new LinearLayout.LayoutParams(dp(44),dp(44)));TextView moreChat=button("⋯",()->{if(!busy&&!loadingAttachments)chatActions(chat);});moreChat.setContentDescription("Opciones de la conversación");moreChat.setPadding(0,0,0,0);titleRow.addView(moreChat,new LinearLayout.LayoutParams(dp(44),dp(44)));conversationBar.addView(titleRow);divider(conversationBar);root.addView(conversationBar);conversationBar.setVisibility(messages().length()>0?View.VISIBLE:View.GONE);
        FrameLayout reading=new FrameLayout(this);scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setVerticalScrollBarEnabled(false);scroll.setClipToPadding(false);transcript=col();transcript.setPadding(dp(2),dp(14),dp(2),dp(18));scroll.addView(transcript,new ScrollView.LayoutParams(-1,-2));reading.addView(scroll,new FrameLayout.LayoutParams(-1,-1));root.addView(reading,new LinearLayout.LayoutParams(-1,0,1));
        jumpButton=iconButton("down","Ir al último mensaje",panel,accent,()->{follow=true;scroll.smoothScrollTo(0,Math.max(0,transcript.getHeight()-scroll.getHeight()));});jumpButton.setElevation(dp(6));FrameLayout.LayoutParams jump=new FrameLayout.LayoutParams(dp(44),dp(44),Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);jump.bottomMargin=dp(12);reading.addView(jumpButton,jump);jumpButton.setVisibility(View.GONE);
        scroll.setOnScrollChangeListener((v,x,y,ox,oy)->{follow=y+scroll.getHeight()>=transcript.getHeight()-dp(90);updateJump();});
        firstVisibleMessage=Math.max(0,messages().length()-PAGE_SIZE);olderButton=null;if(messages().length()==0)welcome();else{if(firstVisibleMessage>0)installOlderButton();for(int i=firstVisibleMessage;i<messages().length();i++)addMessage(messages().optJSONObject(i),i);}
        gap(root,6);status=text(key.isEmpty()?"Configurá tu clave API para comenzar":"NexoAI · clave guardada",11,muted);status.setSingleLine(true);status.setEllipsize(android.text.TextUtils.TruncateAt.END);status.setGravity(Gravity.CENTER);status.setPadding(dp(8),dp(3),dp(8),dp(6));status.setOnClickListener(v->{if(!busy&&key.isEmpty())settings();});statusRow=row();statusRow.addView(status,new LinearLayout.LayoutParams(0,-2,1));retryStatus=button("Reintentar",this::retryLast);retryStatus.setVisibility(View.GONE);statusRow.addView(retryStatus);continueStatus=button("Continuar",this::continueResponse);continueStatus.setVisibility(View.GONE);statusRow.addView(continueStatus);root.addView(statusRow);updateRecovery();
        composer=col();composer.setPadding(dp(11),dp(9),dp(10),dp(10));composer.setBackground(shape(panel,border,30));composer.setElevation(dp(4));
        attachmentStrip=new HorizontalScrollView(this);attachmentStrip.setHorizontalScrollBarEnabled(false);attachedRow=row();attachmentStrip.addView(attachedRow,new HorizontalScrollView.LayoutParams(-2,-2));composer.addView(attachmentStrip);
        input=new EditText(this);input.setTextColor(fg);input.setHintTextColor(muted);input.setTextSize(16);input.setTypeface(Typeface.create("sans-serif",0));input.setBackgroundColor(Color.TRANSPARENT);input.setPadding(dp(9),dp(10),dp(8),dp(12));input.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);input.setMinLines(1);input.setMaxLines(5);input.setHint(Modes.HINTS[Modes.safe(chat.optInt("mode"))]);input.setText(draft);composer.addView(input,new LinearLayout.LayoutParams(-1,-2));input.setOnFocusChangeListener((v,f)->composer.setBackground(shape(panel,f?accent:border,30)));
        LinearLayout bottom=row();bottom.addView(iconButton("attach","Adjuntar archivos",Color.TRANSPARENT,muted,this::pick),new LinearLayout.LayoutParams(dp(44),dp(44)));bottom.addView(iconButton("mic","Dictar mensaje",Color.TRANSPARENT,muted,this::dictate),new LinearLayout.LayoutParams(dp(44),dp(44)));gap(bottom,3);
        modeButton=button("",this::quickOptions);modeButton.setTextColor(accent);modeButton.setBackground(touch(soft,0,20));modeButton.setPadding(dp(5),dp(5),dp(5),dp(5));modeButton.setTextSize(12);modeButton.setMaxLines(2);modeButton.setEllipsize(android.text.TextUtils.TruncateAt.END);updateModeControl();bottom.addView(modeButton,new LinearLayout.LayoutParams(0,dp(46),1));gap(bottom,6);
        sendIcon=iconButton("send","Enviar mensaje",accent,onAccent,this::sendOrStop);bottom.addView(sendIcon,new LinearLayout.LayoutParams(dp(48),dp(48)));composer.addView(bottom);root.addView(composer);
        input.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}public void onTextChanged(CharSequence s,int a,int b,int c){updateSendAvailability();scheduleDraft();}public void afterTextChanged(android.text.Editable e){}});
        refreshAttachments();gap(root,8);TextView note=text("NexoAI puede equivocarse. Verificá la información importante.",10,muted);note.setGravity(Gravity.CENTER);root.addView(note);if(messages().length()>0)scrollBottom();if(animateNextRender){animateNextRender=false;appear(reading,10,220);}
    }
    private void installOlderButton(){
        olderButton=button("Ver mensajes anteriores · "+firstVisibleMessage,()->loadOlder(Math.max(0,firstVisibleMessage-PAGE_SIZE),true));
        olderButton.setTextColor(accent);olderButton.setBackground(touch(soft,0,20));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(44));lp.bottomMargin=dp(14);transcript.addView(olderButton,0,lp);
    }
    private void loadOlder(int target,boolean preserve){
        if(target>=firstVisibleMessage||target<0)return;int oldFirst=firstVisibleMessage;View anchor=transcript.findViewWithTag("message-"+oldFirst);int anchorOffset=anchor==null?0:anchor.getTop()-scroll.getScrollY();
        if(olderButton!=null){transcript.removeView(olderButton);olderButton=null;}
        for(int i=target;i<oldFirst;i++){TextView body=addMessage(messages().optJSONObject(i),i);View card=(View)body.getParent();transcript.removeView(card);transcript.addView(card,i-target);}
        firstVisibleMessage=target;if(target>0)installOlderButton();
        if(preserve&&anchor!=null)scroll.post(()->{scroll.scrollTo(0,Math.max(0,anchor.getTop()-anchorOffset));follow=false;updateJump();});
    }
    private void focusMessage(int index){
        if(index<firstVisibleMessage)loadOlder(index,false);
        scroll.post(()->{View card=transcript.findViewWithTag("message-"+index);if(card!=null){follow=false;scroll.smoothScrollTo(0,card.getTop());card.animate().cancel();if(motionAllowed()){card.setAlpha(.6f);card.animate().alpha(1f).setDuration(550).start();}}});
    }
    private void updateSendAvailability(){if(sendIcon==null||input==null||busy)return;boolean ready=!loadingAttachments&&!importingBackup&&(!input.getText().toString().trim().isEmpty()||attachments.length()>0);float target=ready?1f:.45f;if(sendIcon.isEnabled()!=ready){sendIcon.animate().cancel();if(motionAllowed())sendIcon.animate().alpha(target).setDuration(150).start();else sendIcon.setAlpha(target);}else sendIcon.setAlpha(target);sendIcon.setEnabled(ready);}
    private void updateJump(){if(jumpButton==null)return;boolean needed=messages().length()>0&&!follow&&transcript.getHeight()>scroll.getHeight()+dp(100);if(needed&&jumpButton.getVisibility()!=View.VISIBLE){jumpButton.setVisibility(View.VISIBLE);appear(jumpButton,6,180);}else if(!needed&&jumpButton.getVisibility()==View.VISIBLE){jumpButton.animate().cancel();jumpButton.setVisibility(View.GONE);}}
    private void welcome(){
        int mode=Modes.safe(chat.optInt("mode"));transcript.setGravity(Gravity.CENTER_VERTICAL);LinearLayout intro=col();intro.setPadding(dp(5),dp(5),dp(5),dp(5));
        String[] tag={"TU ESPACIO PARA PENSAR","TU ESPACIO PARA ENTRENAR","TU ESPACIO PARA APRENDER","TU ESPACIO PARA CREAR"};
        String[] heroText={"Las buenas ideas\nempiezan con un","Cada progreso\nempieza con un","Aprender abre\nnuevas","Las grandes ideas\nempiezan con"};
        String[] end={"hola.","paso.","puertas.","código."};
        String[] descText={"Preguntá, creá, aprendé y resolvé lo que tengas en mente.","Entrená con intención. Planificá tus rutinas y mejorá tu técnica.","Comprendé tus textos, practicá ejercicios y prepará tus clases.","Diseñá, depurá y optimizá tus proyectos, una idea a la vez."};
        LinearLayout mark=row();ImageView badge=icon(new String[]{"spark","fitness","book","code"}[mode],accent,34);badge.setBackground(shape(soft,0,13));badge.setPadding(dp(8),dp(8),dp(8),dp(8));mark.addView(badge);gap(mark,9);TextView eyebrow=text(tag[mode],10,accent);eyebrow.setLetterSpacing(.13f);weight(eyebrow,700);mark.addView(eyebrow);intro.addView(mark);gap(intro,16);
        int heroSize=getResources().getConfiguration().screenWidthDp<360?29:35;TextView hero=text(heroText[mode],heroSize,fg);hero.setLetterSpacing(-.045f);weight(hero,700);hero.setLineSpacing(dp(2),1);intro.addView(hero);
        TextView hello=text(end[mode],heroSize+14,accent);hello.setTypeface(Typeface.create("serif",Typeface.ITALIC));hello.setLetterSpacing(-.035f);intro.addView(hello);gap(intro,12);TextView desc=text(descText[mode],14,muted);desc.setLineSpacing(dp(4),1);intro.addView(desc);transcript.addView(intro);gap(transcript,20);
        String[][] titles={{"Escribir código","Aprender algo","Mejorar un texto","Explorar ideas"},{"Crear rutina","Mejorar técnica","Plan semanal","Recuperación"},{"Comprender un texto","Resolver ejercicios","Preparar una prueba","Hacer un resumen"},{"Escribir código","Depurar errores","Optimizar código","Diseñar un proyecto"}};
        String[][] prompts={{"Ayudame a escribir código para ","Explicame de forma sencilla ","Ayudame a mejorar este texto: ","Ayudame a explorar ideas sobre "},{"Ayudame a crear una rutina de entrenamiento para ","Explicame cómo mejorar mi técnica en ","Ayudame a planificar mi semana de entrenamiento ","Dame recomendaciones de recuperación para "},{"Ayudame a comprender este texto: ","Explicame paso a paso este ejercicio: ","Ayudame a preparar una prueba de ","Ayudame a resumir este material: "},{"Ayudame a escribir código para ","Ayudame a depurar este error: ","Revisá y optimizá este código: ","Ayudame a diseñar la arquitectura de "}};
        String[][] glyphs={{"code","book","edit","bulb"},{"fitness","bolt","book","spark"},{"book","edit","bulb","chat"},{"code","retry","bolt","bulb"}};
        for(int i=0;i<4;i+=2){LinearLayout r=row();r.setGravity(Gravity.TOP);for(int j=i;j<i+2;j++){final int k=j;LinearLayout card=col();card.setPadding(dp(12),dp(11),dp(12),dp(12));card.setBackground(touch(panel,border,23));LinearLayout icons=row();ImageView v=icon(glyphs[mode][j],accent,32);v.setBackground(shape(soft,0,11));v.setPadding(dp(7),dp(7),dp(7),dp(7));icons.addView(v);icons.addView(new View(this),new LinearLayout.LayoutParams(0,1,1));icons.addView(icon("chevron",muted,16));card.addView(icons);gap(card,12);TextView title=text(titles[mode][j],14,fg);weight(title,600);card.addView(title);card.setMinimumHeight(dp(100));card.setFocusable(true);card.setOnClickListener(x->{input.setText(prompts[mode][k]);input.setSelection(input.length());input.requestFocus();((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).showSoftInput(input,InputMethodManager.SHOW_IMPLICIT);});r.addView(card,new LinearLayout.LayoutParams(0,-2,1));if(j==i)gap(r,10);}transcript.addView(r);gap(transcript,10);}
    }
    private boolean motionAllowed(){return !reduceMotion&&android.animation.ValueAnimator.areAnimatorsEnabled();}
    private void appear(View v,int offset,int millis){
        if(!motionAllowed())return;v.animate().cancel();v.setAlpha(0f);v.setTranslationY(dp(offset));v.animate().alpha(1f).translationY(0f).setDuration(millis).setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
    }
    private void stopThinking(){if(thinkingAnimation!=null){thinkingAnimation.cancel();thinkingAnimation=null;}if(thinking!=null)thinking.setAlpha(1f);}
    private TextView addMessage(JSONObject m,int index){
        boolean user="user".equals(m.optString("role"));
        String value=m.optString("text");JSONArray fs=m.optJSONArray("files");if(fs!=null)for(int i=0;i<fs.length();i++)value+="\n📎 "+fs.optString(i);
        LinearLayout card=col();card.setPadding(dp(user?14:3),dp(10),dp(user?14:3),dp(10));
        LinearLayout.LayoutParams p;
        if(user){
            // Explicit bubble width avoids the selectable TextView / nested WRAP_CONTENT
            // measurement cycle that collapsed short messages into a narrow vertical strip.
            int available=Math.min(getResources().getDisplayMetrics().widthPixels,dp(760))-dp(40);
            int maximum=Math.max(dp(100),(int)(available*.83f));
            TextView measure=text(value,fontSize,fg);float widest=0;
            for(String line:value.split("\n",-1))widest=Math.max(widest,measure.getPaint().measureText(line));
            int width=Math.min(maximum,Math.max(dp(120),(int)Math.ceil(widest)+dp(32)));
            p=new LinearLayout.LayoutParams(width,-2);p.gravity=Gravity.END;p.setMargins(dp(12),0,0,dp(12));
            GradientDrawable bubble=shape(userBg,0,22);bubble.setCornerRadii(new float[]{dp(22),dp(22),dp(22),dp(22),dp(8),dp(8),dp(22),dp(22)});card.setBackground(bubble);
            TextView label=text("Vos",11,muted);weight(label,600);card.addView(label,new LinearLayout.LayoutParams(-1,-2));gap(card,5);
        }else{
            p=new LinearLayout.LayoutParams(-1,-2);p.setMargins(0,0,dp(4),dp(14));
            LinearLayout labelRow=row();ImageView mark=icon("spark",accent,30);mark.setBackground(shape(soft,0,11));mark.setPadding(dp(6),dp(6),dp(6),dp(6));labelRow.addView(mark);gap(labelRow,8);
            TextView label=text("NexoAI",13,accent);weight(label,700);labelRow.addView(label);card.addView(labelRow,new LinearLayout.LayoutParams(-1,-2));gap(card,9);
        }
        TextView body=text(value,fontSize,fg);body.setTextIsSelectable(true);body.setLineSpacing(dp(3),1.10f);body.setHorizontallyScrolling(false);body.setSingleLine(false);if(!user)showMarkdown(body,value);card.addView(body,new LinearLayout.LayoutParams(-1,-2));
        if(index<0&&!user){thinking=text("Preparando respuesta…",12,muted);thinking.setPadding(0,dp(4),0,dp(8));card.addView(thinking);if(motionAllowed()){thinkingAnimation=android.animation.ObjectAnimator.ofFloat(thinking,"alpha",1f,.45f,1f);thinkingAnimation.setDuration(1100);thinkingAnimation.setRepeatCount(android.animation.ValueAnimator.INFINITE);thinkingAnimation.start();}}
        if(index>=0){gap(card,3);LinearLayout actions=row();if(user)actions.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);actions.addView(iconButton("copy","Copiar mensaje",Color.TRANSPARENT,muted,()->copy(m.optString("text"))),new LinearLayout.LayoutParams(dp(44),dp(44)));if(user&&(fs==null||fs.length()==0)){actions.addView(iconButton("edit","Editar mensaje",Color.TRANSPARENT,muted,()->editMessage(m,index)),new LinearLayout.LayoutParams(dp(44),dp(44)));}else if(!user){actions.addView(iconButton("share","Compartir respuesta",Color.TRANSPARENT,muted,()->shareText(m.optString("text"))),new LinearLayout.LayoutParams(dp(44),dp(44)));actions.addView(iconButton("speaker","Leer o detener lectura",Color.TRANSPARENT,muted,()->speak(m,index)),new LinearLayout.LayoutParams(dp(44),dp(44)));}if(!user){java.util.List<org.commonmark.node.Node> blocks=codeBlocks(value);if(!blocks.isEmpty())actions.addView(iconButton("code","Bloques de código",Color.TRANSPARENT,muted,()->showCodeBlocks(blocks)),new LinearLayout.LayoutParams(dp(44),dp(44)));}if(!user&&index==messages().length()-1){gap(actions,4);ImageView retry=iconButton("retry","Regenerar respuesta",Color.TRANSPARENT,muted,this::regenerate);retry.setTag("last-retry");actions.addView(retry,new LinearLayout.LayoutParams(dp(44),dp(40)));}card.addView(actions,new LinearLayout.LayoutParams(-1,-2));}
        if(index>=0)card.setTag("message-"+index);transcript.addView(card,p);if(index<0)appear(card,8,200);return body;
    }
    private java.util.List<org.commonmark.node.Node> codeBlocks(String source){
        java.util.ArrayList<org.commonmark.node.Node> out=new java.util.ArrayList<>();org.commonmark.node.Node doc=markdown.parse(source);
        doc.accept(new org.commonmark.node.AbstractVisitor(){
            @Override public void visit(org.commonmark.node.FencedCodeBlock n){out.add(n);}
            @Override public void visit(org.commonmark.node.IndentedCodeBlock n){out.add(n);}
        });return out;
    }
    private void showCodeBlocks(java.util.List<org.commonmark.node.Node> blocks){
        Sheet sh=new Sheet("Bloques de código","Copiá o guardá cada bloque por separado.");ScrollView sc=new ScrollView(this);LinearLayout list=col();sc.addView(list);sh.body.addView(sc,new LinearLayout.LayoutParams(-1,Math.min(dp(420),getResources().getDisplayMetrics().heightPixels/2)));
        int count=0;for(org.commonmark.node.Node block:blocks){final int n=++count;String lang=block instanceof org.commonmark.node.FencedCodeBlock?((org.commonmark.node.FencedCodeBlock)block).getInfo():"";if(lang==null)lang="";lang=lang.trim().split("\\s+",2)[0];final String language=lang;final String code=block instanceof org.commonmark.node.FencedCodeBlock?((org.commonmark.node.FencedCodeBlock)block).getLiteral():((org.commonmark.node.IndentedCodeBlock)block).getLiteral();
            LinearLayout item=col();item.setPadding(dp(12),dp(12),dp(12),dp(10));item.setBackground(shape(bg,border,18));TextView title=text("Bloque "+n+" · "+(language.isEmpty()?"Texto":language),13,accent);weight(title,650);item.addView(title);gap(item,10);HorizontalScrollView horizontal=new HorizontalScrollView(this);TextView preview=text(code.length()>6000?code.substring(0,6000)+"\n…":code,13,fg);preview.setTypeface(Typeface.MONOSPACE);preview.setTextIsSelectable(true);preview.setHorizontallyScrolling(true);horizontal.addView(preview,new HorizontalScrollView.LayoutParams(-2,-2));item.addView(horizontal);gap(item,8);LinearLayout tools=row();tools.addView(button("Copiar",()->copy(code)),new LinearLayout.LayoutParams(0,-2,1));gap(tools,7);tools.addView(button("Guardar",()->{sh.dialog.dismiss();saveTextFile(code,"nexo-codigo-"+n+"."+extension(language),"text/plain","Código guardado");}),new LinearLayout.LayoutParams(0,-2,1));item.addView(tools);list.addView(item);gap(list,10);
        }sh.show();
    }
    private String extension(String lang){switch(lang.toLowerCase(Locale.ROOT)){case "python":case "py":return "py";case "javascript":case "js":return "js";case "typescript":case "ts":return "ts";case "cpp":case "c++":return "cpp";case "c":return "c";case "java":return "java";case "kotlin":case "kt":return "kt";case "html":return "html";case "css":return "css";case "json":return "json";case "bash":case "sh":return "sh";case "rust":case "rs":return "rs";case "go":return "go";case "sql":return "sql";case "xml":return "xml";case "yaml":case "yml":return "yaml";case "powershell":case "ps1":return "ps1";default:return "txt";}}
    private void saveTextFile(String value,String name,String mime,String success){exportText=value;exportSuccess=success;Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT);intent.addCategory(Intent.CATEGORY_OPENABLE);intent.setType(mime);intent.putExtra(Intent.EXTRA_TITLE,name);try{startActivityForResult(intent,16);}catch(ActivityNotFoundException ex){exportText=null;toast("No hay un selector de destino disponible.");}}
    private void scheduleDraft(){if(draftWrite!=null)ui.removeCallbacks(draftWrite);draftWrite=()->{draftWrite=null;persistDraft();};ui.postDelayed(draftWrite,350);}
    private void persistDraft(){if(draftWrite!=null){ui.removeCallbacks(draftWrite);draftWrite=null;}if(input==null||draftId==null)return;String v=input.getText().toString();android.content.SharedPreferences p=getSharedPreferences("drafts",0);if(!v.equals(p.getString(draftId,"")))p.edit().putString(draftId,v).apply();}
    private boolean canContinue(){int n=messages().length();if(n==0)return false;JSONObject last=messages().optJSONObject(n-1);return "model".equals(last.optString("role"))&&last.optBoolean("interrupted")&&!last.optString("text").trim().isEmpty();}
    private void updateRecovery(){if(retryStatus==null||continueStatus==null)return;retryStatus.setVisibility(!busy&&!key.isEmpty()&&canRetry()?View.VISIBLE:View.GONE);continueStatus.setVisibility(!busy&&!key.isEmpty()&&canContinue()?View.VISIBLE:View.GONE);if(canContinue()&&!busy)status.setText("Respuesta incompleta");}
    private void continueResponse(){if(busy||loadingAttachments||!canContinue())return;if(key.isEmpty()){settings();return;}String prompt="Continuá tu respuesta anterior exactamente desde donde quedó, sin repetir lo ya explicado.";JSONObject message=obj("role","user","text",prompt,"parts",new JSONArray().put(obj("text",prompt)),"files",new JSONArray());messages().put(message);save();View retry=transcript.findViewWithTag("last-retry");if(retry!=null)retry.setVisibility(View.GONE);addMessage(message,messages().length()-1);generate();}
    private boolean canRetry(){int n=messages().length();if(n==0)return false;JSONObject last=messages().optJSONObject(n-1);return "user".equals(last.optString("role"))||last.optBoolean("interrupted");}
    private void retryLast(){if(busy||loadingAttachments||!canRetry())return;if(key.isEmpty()){settings();return;}if("model".equals(messages().optJSONObject(messages().length()-1).optString("role"))){regenerate();}else generate();}
    private void shareText(String text){Intent i=new Intent(Intent.ACTION_SEND);i.setType("text/plain");i.putExtra(Intent.EXTRA_TEXT,text);startActivity(Intent.createChooser(i,"Compartir con"));}
    private void editMessage(JSONObject m,int index){if(busy||loadingAttachments||index<0||messages().optJSONObject(index)!=m)return;JSONArray files=m.optJSONArray("files");if(files!=null&&files.length()>0){toast("Los mensajes con adjuntos todavía no se pueden editar.");return;}Sheet sh=new Sheet("Editar mensaje","Al enviar, se reemplazará este mensaje y se descartarán las respuestas posteriores.");EditText e=field("Mensaje",m.optString("text"),false);e.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE);e.setMinLines(3);sh.body.addView(e);gap(sh.body,10);TextView send=button("Guardar y enviar",()->{String v=e.getText().toString().trim();if(v.isEmpty()){toast("Escribí un mensaje.");return;}if(key.isEmpty()){sh.dialog.dismiss();settings();return;}while(messages().length()>index+1)messages().remove(messages().length()-1);put(m,"text",v);put(m,"parts",new JSONArray().put(obj("text",v)));if(index==0)put(chat,"title",v.substring(0,Math.min(45,v.length())));sh.dialog.dismiss();save();render();generate();});send.setBackground(touch(accent,0,24));send.setTextColor(onAccent);sh.body.addView(send);sh.show();}
    private void copy(String s){((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Nexo",s));toast("Texto copiado");}
    private void scrollBottom(){scroll.post(()->scroll.scrollTo(0,Math.max(0,transcript.getHeight()-scroll.getHeight())));}
    private String effortLabel(){for(int i=0;i<EFFORTS.length;i++)if(EFFORTS[i].equals(effort))return EFFORT_LABELS[i];return EFFORT_LABELS[0];}
    // A native bottom sheet with the same palette as the conversation screen.
    private final class Sheet {
        final Dialog dialog; final LinearLayout body,outer;
        Sheet(String title,String subtitle){
            dialog=new Dialog(MainActivity.this);dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
            outer=col();outer.setPadding(dp(20),dp(9),dp(20),dp(18));outer.setBackground(shape(panel,border,30));
            View handle=new View(MainActivity.this);handle.setBackground(shape(border,0,4));LinearLayout.LayoutParams hp=new LinearLayout.LayoutParams(dp(34),dp(4));hp.gravity=Gravity.CENTER_HORIZONTAL;outer.addView(handle,hp);gap(outer,17);
            LinearLayout heading=row();TextView t=text(title,23,fg);weight(t,700);heading.addView(t,new LinearLayout.LayoutParams(0,-2,1));heading.addView(button("×",dialog::dismiss),new LinearLayout.LayoutParams(dp(44),dp(44)));outer.addView(heading);if(!subtitle.isEmpty()){gap(outer,3);outer.addView(text(subtitle,13,muted));}gap(outer,15);
            body=col();outer.addView(body);outer.setFocusableInTouchMode(true);outer.requestFocus();dialog.setContentView(outer);Window w=dialog.getWindow();if(w!=null){w.setBackgroundDrawableResource(android.R.color.transparent);w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);w.setDimAmount(.52f);w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);}
        }
        void show(){dialog.show();Window w=dialog.getWindow();if(w!=null){w.setLayout(-1,-2);w.setGravity(Gravity.BOTTOM);w.setWindowAnimations(android.R.style.Animation_Dialog);}}
    }
    private TextView option(String title,String subtitle,boolean selected,Runnable action){
        TextView t=button(title+(selected?"   ✓":"")+(subtitle.isEmpty()?"":"\n"+subtitle),action);t.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);t.setPadding(dp(16),dp(12),dp(16),dp(12));t.setLineSpacing(dp(4),1);t.setMinHeight(dp(58));t.setBackground(touch(selected?userBg:soft,selected?accent:0,18));return t;
    }
    private void updateModeControl(){if(modeButton==null)return;String mode=Modes.LABELS[Modes.safe(chat.optInt("mode"))];modeButton.setText(mode+" ▾\n"+effortLabel());modeButton.setContentDescription("Modo "+mode+", razonamiento "+effortLabel()+". Cambiar opciones.");}
    private void quickOptions(){
        if(busy||loadingAttachments)return;Sheet sh=new Sheet("Opciones rápidas","Ajustá la próxima respuesta sin salir del chat.");
        sh.body.addView(option("Modo de asistencia",Modes.LABELS[Modes.safe(chat.optInt("mode"))],false,()->{sh.dialog.dismiss();chooseMode();}));gap(sh.body,8);
        sh.body.addView(option("Razonamiento",effortLabel(),false,()->{sh.dialog.dismiss();chooseEffort();}));gap(sh.body,8);
        sh.body.addView(option("Nuevo chat","Empezá otra conversación; tu borrador queda guardado.",false,()->{sh.dialog.dismiss();newChat();}));gap(sh.body,8);
        sh.body.addView(option("Historial","Retomá una conversación anterior.",false,()->{sh.dialog.dismiss();history();}));sh.show();
    }
    private void chooseMode(){
        if(busy||loadingAttachments)return;Sheet sh=new Sheet("Modo de asistencia","Elegí cómo querés que Nexo te ayude.");String[] subtitles={"Conversaciones y preguntas de todos los días","Rutinas, técnica y progresión","Estudiá, comprendé textos y resolvé ejercicios","Escribí, depurá y optimizá código"};
        for(int i=0;i<Modes.LABELS.length;i++){final int n=i;sh.body.addView(option(Modes.LABELS[i],subtitles[i],Modes.safe(chat.optInt("mode"))==i,()->{put(chat,"mode",n);updateModeControl();input.setHint(Modes.HINTS[n]);save();sh.dialog.dismiss();if(messages().length()==0){transcript.removeAllViews();welcome();appear(transcript,8,200);}}));gap(sh.body,8);}sh.show();
    }
    private void chooseEffort(){
        if(busy||loadingAttachments)return;Sheet sh=new Sheet("Razonamiento","Elegí el esfuerzo para la próxima respuesta.");String[] subtitles={"Rápido para consultas simples","Un poco más de análisis","Equilibrio entre tiempo y profundidad","Para tareas que necesitan más razonamiento"};
        for(int i=0;i<EFFORTS.length;i++){final int n=i;sh.body.addView(option(EFFORT_LABELS[i],subtitles[i],effort.equals(EFFORTS[i]),()->{effort=EFFORTS[n];updateModeControl();save();sh.dialog.dismiss();}));gap(sh.body,8);}sh.show();
    }
    private EditText field(String hint,String value,boolean single){
        EditText e=new EditText(this);e.setTextColor(fg);e.setHintTextColor(muted);e.setTextSize(15);e.setBackground(shape(bg,border,16));e.setPadding(dp(14),dp(13),dp(14),dp(13));e.setHint(hint);e.setText(value);if(single)e.setSingleLine(true);else e.setMaxLines(5);return e;
    }
    private void fieldLabel(LinearLayout l,String title,String subtitle){TextView a=text(title,14,fg);weight(a,650);l.addView(a);gap(l,4);if(!subtitle.isEmpty()){l.addView(text(subtitle,12,muted));gap(l,8);}}
    private void settings(){
        if(busy||loadingAttachments||importingBackup){toast("Detené la generación primero");return;}Sheet sh=new Sheet("Configuración","Personalizá tu espacio para pensar.");
        LinearLayout tabs=row();sh.body.addView(tabs);gap(sh.body,10);ScrollView sc=new ScrollView(this);sc.setVerticalScrollBarEnabled(false);LinearLayout container=col();sc.addView(container);LinearLayout form=col(),personalityForm=col(),appearanceForm=col();LinearLayout[] pages={form,personalityForm,appearanceForm};for(LinearLayout page:pages)container.addView(page,new LinearLayout.LayoutParams(-1,-2));String[] categories={"Conexión","Personalidad","Apariencia"};TextView[] tabButtons=new TextView[3];for(int i=0;i<3;i++){final int n=i;tabButtons[i]=button(categories[i],()->{for(int j=0;j<3;j++){pages[j].setVisibility(j==n?View.VISIBLE:View.GONE);tabButtons[j].setBackground(touch(j==n?userBg:soft,j==n?accent:0,16));}sc.scrollTo(0,0);});tabButtons[i].setPadding(dp(4),dp(10),dp(4),dp(10));tabButtons[i].setTextSize(12);tabButtons[i].setBackground(touch(i==0?userBg:soft,i==0?accent:0,16));tabs.addView(tabButtons[i],new LinearLayout.LayoutParams(0,-2,1));if(i<2)gap(tabs,5);pages[i].setVisibility(i==0?View.VISIBLE:View.GONE);}int height=Math.min(dp(420),getResources().getDisplayMetrics().heightPixels/2);sh.body.addView(sc,new LinearLayout.LayoutParams(-1,height));
        fieldLabel(form,"Gemini API","Guardada de forma cifrada en este dispositivo. Podés cambiarla o borrarla aquí.");EditText k=field("Clave API",key,true);k.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);form.addView(k);gap(form,18);
        fieldLabel(form,"Modelo","Identificador compatible con Gemini.");EditText m=field("Identificador del modelo",model,true);form.addView(m);gap(form,18);form.addView(button("Ver consumo de tokens",()->usageStats()));gap(form,12);form.addView(button("Copia de seguridad",()->{sh.dialog.dismiss();backupOptions();}));gap(form,12);
        fieldLabel(personalityForm,"Personalidad de NexoAI","System prompt global. Se guarda en este dispositivo y se aplica a todos los chats.");EditText sys=field("System prompt",systemPrompt,false);sys.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);sys.setMinLines(4);sys.setMaxLines(8);personalityForm.addView(sys);gap(personalityForm,8);personalityForm.addView(button("Restaurar personalidad original",()->sys.setText(Personality.DEFAULT)));gap(personalityForm,18);
        fieldLabel(personalityForm,"Modo inicial","Se aplica a las conversaciones nuevas.");Spinner initialMode=new Spinner(this);ArrayAdapter<String> modeAdapter=new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,Modes.LABELS){@Override public View getView(int pos,View convert,ViewGroup parent){TextView v=text(getItem(pos),15,fg);v.setPadding(dp(12),dp(12),dp(12),dp(12));return v;}@Override public View getDropDownView(int pos,View convert,ViewGroup parent){TextView v=text(getItem(pos),15,fg);v.setPadding(dp(16),dp(14),dp(16),dp(14));v.setBackgroundColor(panel);return v;}};initialMode.setAdapter(modeAdapter);initialMode.setBackground(shape(bg,border,16));initialMode.setSelection(defaultMode);personalityForm.addView(initialMode);gap(personalityForm,18);
        fieldLabel(personalityForm,"Instrucciones personalizadas","Preferencias adicionales, también persistentes.");EditText ins=field("Tus preferencias…",custom,false);personalityForm.addView(ins);gap(personalityForm,18);
        fieldLabel(appearanceForm,"Apariencia","Elegí el tema de la aplicación.");String[] ts={"Oscuro","Claro","Automático"};final String[] selected={theme};LinearLayout themes=row();TextView[] chips=new TextView[ts.length];for(int i=0;i<ts.length;i++){final int n=i;chips[i]=button(ts[i],()->{selected[0]=ts[n];for(int j=0;j<chips.length;j++)chips[j].setBackground(touch(ts[j].equals(selected[0])?userBg:soft,ts[j].equals(selected[0])?accent:0,20));});chips[i].setPadding(dp(4),dp(10),dp(4),dp(10));chips[i].setBackground(touch(ts[i].equals(theme)?userBg:soft,ts[i].equals(theme)?accent:0,20));themes.addView(chips[i],new LinearLayout.LayoutParams(0,-2,1));if(i<2)gap(themes,5);}appearanceForm.addView(themes);gap(appearanceForm,18);fieldLabel(appearanceForm,"Tamaño de texto","Ajustá el tamaño de las respuestas.");TextView fontPreview=text("Así se verá el texto · "+fontSize+" sp",fontSize,fg);appearanceForm.addView(fontPreview);SeekBar size=new SeekBar(this);size.setMax(8);size.setProgress(fontSize-14);size.setProgressTintList(ColorStateList.valueOf(accent));size.setThumbTintList(ColorStateList.valueOf(accent));size.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar bar){}public void onStopTrackingTouch(SeekBar bar){}public void onProgressChanged(SeekBar bar,int p,boolean user){fontPreview.setTextSize(p+14);fontPreview.setText("Así se verá el texto · "+(p+14)+" sp");}});appearanceForm.addView(size);gap(appearanceForm,18);fieldLabel(appearanceForm,"Movimiento","Reducí las animaciones si preferís una interfaz más tranquila.");Switch motion=new Switch(this);motion.setText("Reducir animaciones");motion.setTextColor(fg);motion.setChecked(reduceMotion);appearanceForm.addView(motion);gap(appearanceForm,8);
        gap(sh.body,14);TextView saveButton=button("Guardar cambios",()->{String nextKey=k.getText().toString().trim();try{if(credentialUnavailable||!nextKey.equals(key))vault.write(nextKey);}catch(Exception ex){toast("No se pudo guardar la clave de forma segura. No se aplicaron los cambios.");return;}credentialUnavailable=false;key=nextKey;model=m.getText().toString().trim();custom=ins.getText().toString();systemPrompt=sys.getText().toString().trim().isEmpty()?Personality.DEFAULT:sys.getText().toString();theme=selected[0];fontSize=size.getProgress()+14;reduceMotion=motion.isChecked();defaultMode=Modes.safe(initialMode.getSelectedItemPosition());save();sh.dialog.dismiss();render();});saveButton.setBackground(touch(accent,0,24));saveButton.setTextColor(onAccent);sh.body.addView(saveButton);sh.show();
    }
    private void history(){
        if(busy||loadingAttachments||importingBackup){toast("Esperá a que termine la operación actual.");return;}Sheet sh=new Sheet("Conversaciones","Retomá tus ideas cuando quieras.");
        TextView fresh=button("＋  Nuevo chat",()->{sh.dialog.dismiss();newChat();});fresh.setBackground(touch(accent,0,23));fresh.setTextColor(onAccent);sh.body.addView(fresh);gap(sh.body,10);
        EditText search=field("Buscar conversaciones","",true);sh.body.addView(search);gap(sh.body,10);
        ScrollView sc=new ScrollView(this);sc.setVerticalScrollBarEnabled(false);LinearLayout list=col();sc.addView(list);sh.body.addView(sc,new LinearLayout.LayoutParams(-1,0,1));
        Runnable fill=()->{list.removeAllViews();String q=search.getText().toString().trim().toLowerCase(Locale.ROOT);boolean any=false;
            for(int group=0;group<2;group++){boolean heading=false;for(int i=chats.length()-1;i>=0;i--){JSONObject c=chats.optJSONObject(i);if(c==null||c.optBoolean("favorite")!=(group==0)||!matchesChat(c,q))continue;
                if(!heading){TextView h=text(group==0?"FAVORITOS":"CONVERSACIONES",11,muted);h.setLetterSpacing(.1f);h.setPadding(dp(4),dp(10),0,dp(8));weight(h,650);list.addView(h);heading=true;}any=true;
                LinearLayout item=row();TextView title=option(c.optString("title"),Modes.LABELS[Modes.safe(c.optInt("mode"))],c==chat,()->{persistDraft();stopSpeech();chat=c;restoreAttachments();save();sh.dialog.dismiss();animateNextRender=true;render();});title.setMaxLines(3);title.setEllipsize(android.text.TextUtils.TruncateAt.END);item.addView(title,new LinearLayout.LayoutParams(0,-2,1));gap(item,4);
                TextView more=button("⋯",()->{sh.dialog.dismiss();chatActions(c);});more.setContentDescription("Opciones de "+c.optString("title"));more.setPadding(0,0,0,0);item.addView(more,new LinearLayout.LayoutParams(dp(44),dp(48)));title.setOnLongClickListener(v->{sh.dialog.dismiss();chatActions(c);return true;});list.addView(item);gap(list,7);
            }}if(!any){TextView empty=text("No hay conversaciones que coincidan.",14,muted);empty.setPadding(dp(8),dp(16),dp(8),dp(16));list.addView(empty);}};
        search.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}public void onTextChanged(CharSequence s,int a,int b,int c){fill.run();}public void afterTextChanged(android.text.Editable e){}});fill.run();sh.body.setLayoutParams(new LinearLayout.LayoutParams(-1,0,1));sh.show();Window w=sh.dialog.getWindow();if(w!=null){w.setGravity(Gravity.START|Gravity.TOP);w.setLayout(Math.min(dp(360),getResources().getDisplayMetrics().widthPixels-dp(32)),-1);sh.outer.setLayoutParams(new FrameLayout.LayoutParams(-1,-1));} 
    }
    private boolean matchesChat(JSONObject c,String q){if(q.isEmpty()||c.optString("title").toLowerCase(Locale.ROOT).contains(q))return true;JSONArray ms=c.optJSONArray("messages");if(ms!=null)for(int i=0;i<ms.length();i++){JSONObject m=ms.optJSONObject(i);if(m!=null&&m.optString("text").toLowerCase(Locale.ROOT).contains(q))return true;}return false;}
    private void chatActions(JSONObject c){
        Sheet actions=new Sheet(c.optString("title"),"Administrar conversación");
        actions.body.addView(option(c.optBoolean("favorite")?"Quitar de favoritos":"Añadir a favoritos","",false,()->{put(c,"favorite",!c.optBoolean("favorite"));save();actions.dialog.dismiss();history();}));gap(actions.body,8);
        actions.body.addView(option("Renombrar","",false,()->{actions.dialog.dismiss();Sheet rename=new Sheet("Renombrar","");EditText n=field("Título",c.optString("title"),true);rename.body.addView(n);gap(rename.body,10);rename.body.addView(button("Guardar",()->{String title=n.getText().toString().trim();if(!title.isEmpty())put(c,"title",title);save();rename.dialog.dismiss();render();history();}));rename.show();}));gap(actions.body,8);
        actions.body.addView(option("Compartir conversación","Comparte el texto, sin incluir datos binarios de adjuntos.",false,()->{actions.dialog.dismiss();StringBuilder out=new StringBuilder(c.optString("title"));JSONArray ms=c.optJSONArray("messages");if(ms!=null)for(int i=0;i<ms.length();i++){JSONObject m=ms.optJSONObject(i);if(m!=null)out.append("\n\n").append("user".equals(m.optString("role"))?"Vos":"NexoAI").append(":\n").append(m.optString("text"));}shareText(out.toString());}));gap(actions.body,8);
        actions.body.addView(option("Exportar Markdown","Guardá una copia de texto en un archivo.",false,()->{actions.dialog.dismiss();exportChat(c);}));gap(actions.body,8);
        actions.body.addView(option("Eliminar","Esta acción no se puede deshacer.",false,()->{actions.dialog.dismiss();Sheet confirm=new Sheet("¿Eliminar conversación?","Se borrará su historial local.");confirm.body.addView(button("Eliminar definitivamente",()->{persistDraft();for(int j=0;j<chats.length();j++)if(chats.optJSONObject(j)==c){chats.remove(j);break;}getSharedPreferences("drafts",0).edit().remove(c.optString("id")).apply();confirm.dialog.dismiss();if(chat==c){draftId=null;input=null;newChat();}else{save();render();}}));confirm.show();}));actions.show();
    }
    private void findInChat(){
        if(busy){toast("Esperá a que termine la respuesta para buscar.");return;}
        Sheet sh=new Sheet("Buscar en el chat","Encontrá mensajes sin recorrer toda la conversación.");EditText query=field("Palabra o frase","",true);sh.body.addView(query);gap(sh.body,10);ScrollView sc=new ScrollView(this);LinearLayout hits=col();sc.addView(hits);sh.body.addView(sc,new LinearLayout.LayoutParams(-1,Math.min(dp(300),getResources().getDisplayMetrics().heightPixels/3)));
        Runnable fill=()->{hits.removeAllViews();String q=query.getText().toString().trim().toLowerCase(Locale.ROOT);if(q.isEmpty()){hits.addView(text("Escribí algo para buscar.",13,muted));return;}int count=0;for(int i=0;i<messages().length();i++){JSONObject m=messages().optJSONObject(i);if(m==null)continue;String v=m.optString("text");int at=0;while(at<=v.length()-q.length()&&!v.regionMatches(true,at,q,0,q.length()))at++;if(at>v.length()-q.length())at=-1;if(at<0)continue;final int n=i;String snippet=(at>40?"…":"")+v.substring(Math.max(0,at-40),Math.min(v.length(),at+q.length()+90)).replace('\n',' ');TextView match=option("user".equals(m.optString("role"))?"Vos":"NexoAI",snippet,false,()->{sh.dialog.dismiss();focusMessage(n);});hits.addView(match);gap(hits,7);count++;}if(count==0)hits.addView(text("No encontramos coincidencias.",13,muted));};
        query.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}public void onTextChanged(CharSequence s,int a,int b,int c){fill.run();}public void afterTextChanged(android.text.Editable e){}});fill.run();sh.show();
    }
    private void dictate(){
        if(busy||loadingAttachments)return;voiceChatId=chat.optString("id");Intent i=new Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH);i.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL,android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);i.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE,"es-UY");i.putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT,"Dictá tu mensaje para NexoAI");i.putExtra(android.speech.RecognizerIntent.EXTRA_MAX_RESULTS,1);try{startActivityForResult(i,15);}catch(ActivityNotFoundException e){toast("No hay un servicio de dictado instalado. Podés usar el micrófono del teclado.");}
    }
    private void stopSpeech(){speakingId=null;if(tts!=null)tts.stop();}
    private void speak(JSONObject m,int index){
        String id=chat.optString("id")+":"+index;if(id.equals(speakingId)){stopSpeech();toast("Lectura detenida");return;}String content=m.optString("text");if(content.trim().isEmpty())return;
        if(tts!=null&&!ttsReady){toast("El motor de voz se está preparando");return;}stopSpeech();speakingId=id;if(ttsReady){speakNow(id,content);return;}
        tts=new android.speech.tts.TextToSpeech(this,result->ui.post(()->{if(destroyed||tts==null)return;if(result!=android.speech.tts.TextToSpeech.SUCCESS){stopSpeech();tts.shutdown();tts=null;toast("No se pudo iniciar el motor de voz");return;}ttsReady=true;tts.setLanguage(new Locale("es","UY"));if(tts.getVoice()==null||tts.getVoice().isNetworkConnectionRequired()||!"es".equals(tts.getVoice().getLocale().getLanguage())){java.util.Set<android.speech.tts.Voice> voices=tts.getVoices();if(voices!=null)for(android.speech.tts.Voice v:voices)if(!v.isNetworkConnectionRequired()&&"es".equals(v.getLocale().getLanguage())){tts.setVoice(v);break;}}tts.setOnUtteranceProgressListener(new android.speech.tts.UtteranceProgressListener(){public void onStart(String u){}public void onDone(String u){ui.post(()->{if(u.equals(speakingId))speakingId=null;});}public void onError(String u){ui.post(()->{if(speakingId!=null&&(u.equals(speakingId)||u.startsWith(speakingId+":"))){stopSpeech();toast("No se pudo completar la lectura");}});}});if(id.equals(speakingId))speakNow(id,content);else speakingId=null;}));
    }
    private void speakNow(String id,String value){
        if(tts==null||!ttsReady)return;
        android.speech.tts.Voice voice=tts.getVoice();if(voice==null||voice.isNetworkConnectionRequired()||!"es".equals(voice.getLocale().getLanguage())){stopSpeech();toast("Instalá una voz en español sin conexión en los ajustes de Android.");return;}
        String plain=markdown.toMarkdown(value).toString();int limit=Math.min(3500,android.speech.tts.TextToSpeech.getMaxSpeechInputLength());int n=0;for(int at=0;at<plain.length();){int end=Math.min(plain.length(),at+limit);if(end<plain.length()){int space=plain.lastIndexOf(' ',end);if(space>at+limit/2)end=space+1;if(Character.isHighSurrogate(plain.charAt(end-1)))end--;}String chunk=plain.substring(at,end);int result=tts.speak(chunk,n==0?android.speech.tts.TextToSpeech.QUEUE_FLUSH:android.speech.tts.TextToSpeech.QUEUE_ADD,null,end==plain.length()?id:id+":"+n);if(result==android.speech.tts.TextToSpeech.ERROR){stopSpeech();toast("No se pudo leer la respuesta");return;}n++;at=end;}if(n==0)stopSpeech();else toast("Leyendo respuesta · tocá de nuevo para detener");
    }
    private void backupOptions(){
        if(busy||loadingAttachments||importingBackup)return;Sheet sh=new Sheet("Copia de seguridad","Guardá o recuperá tus conversaciones en un archivo JSON.");
        sh.body.addView(text("Incluye mensajes de texto, títulos, modos, favoritos y borradores. Los archivos adjuntos, la clave API, los ajustes y las estadísticas no se incluyen. La copia no está cifrada: guardala en un lugar privado.",13,muted));gap(sh.body,14);
        sh.body.addView(option("Crear copia de seguridad","Exportar las conversaciones guardadas.",false,()->{sh.dialog.dismiss();backupChats();}));gap(sh.body,8);
        sh.body.addView(option("Importar copia de seguridad","Agrega los chats recuperados sin sobrescribir los actuales.",false,()->{sh.dialog.dismiss();Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("*/*");i.addCategory(Intent.CATEGORY_OPENABLE);try{startActivityForResult(i,17);}catch(ActivityNotFoundException e){toast("No hay un selector de archivos disponible");}}));sh.show();
    }
    private void backupChats(){
        persistDraft();JSONArray exported=new JSONArray();android.content.SharedPreferences drafts=getSharedPreferences("drafts",0);
        for(int i=0;i<chats.length();i++){JSONObject c=chats.optJSONObject(i);if(c==null)continue;JSONArray records=new JSONArray(),ms=c.optJSONArray("messages");
            if(ms!=null)for(int j=0;j<ms.length();j++){JSONObject m=ms.optJSONObject(j);if(m==null)continue;String role=m.optString("role");if(!role.equals("user")&&!role.equals("model"))continue;String content=m.optString("text");JSONArray files=m.optJSONArray("files");if(files!=null)for(int k=0;k<files.length();k++)content+="\n[Adjunto original no incluido: "+files.optString(k)+"]";records.put(obj("role",role,"text",content,"interrupted",m.optBoolean("interrupted")));}
            exported.put(obj("title",c.optString("title","Conversación"),"mode",Modes.safe(c.optInt("mode")),"favorite",c.optBoolean("favorite"),"draft",drafts.getString(c.optString("id"),""),"messages",records));}
        String payload=obj("format","NexoAI-text-backup","version",1,"chats",exported).toString();if(payload.getBytes(StandardCharsets.UTF_8).length>8*1024*1024){toast("La copia supera 8 MiB. Exportá las conversaciones individualmente desde el historial.");return;}
        saveTextFile(payload,"NexoAI-copia-"+new java.text.SimpleDateFormat("yyyy-MM-dd",Locale.ROOT).format(new Date())+".json","application/json","Copia de seguridad guardada");
    }
    private JSONArray readBackup(Uri uri)throws Exception{
        byte[] bytes;try(InputStream in=getContentResolver().openInputStream(uri);ByteArrayOutputStream out=new ByteArrayOutputStream()){if(in==null)throw new IOException("Archivo inaccesible");byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1){if(out.size()+n>8*1024*1024)throw new IOException("La copia supera 8 MiB.");out.write(buf,0,n);}bytes=out.toByteArray();}
        JSONObject root=new JSONObject(new String(bytes,StandardCharsets.UTF_8));if(!"NexoAI-text-backup".equals(root.optString("format"))||root.optInt("version")!=1)throw new IOException("El archivo no es una copia compatible de NexoAI.");
        JSONArray source=root.getJSONArray("chats"),clean=new JSONArray();if(source.length()>1000)throw new IOException("La copia contiene demasiados chats.");
        int count=0;for(int i=0;i<source.length();i++){JSONObject c=source.getJSONObject(i);JSONArray original=c.getJSONArray("messages"),messages=new JSONArray();count+=original.length();if(count>30000)throw new IOException("La copia contiene demasiados mensajes.");
            for(int j=0;j<original.length();j++){JSONObject m=original.getJSONObject(j);String role=m.getString("role"),value=m.getString("text");if(!"user".equals(role)&&!"model".equals(role))throw new IOException("Rol de mensaje inválido.");messages.put(obj("role",role,"text",value,"parts",new JSONArray().put(obj("text",value)),"interrupted",m.optBoolean("interrupted")));}
            String title=c.optString("title","Conversación importada");if(title.length()>180)title=title.substring(0,180);
            clean.put(obj("id",UUID.randomUUID().toString(),"title",title,"mode",Modes.safe(c.optInt("mode")),"favorite",c.optBoolean("favorite"),"messages",messages,"importDraft",c.optString("draft")));
        }return clean;
    }
    private void importBackup(Uri uri){
        if(busy||loadingAttachments||importingBackup)return;importingBackup=true;status.setText("Leyendo copia…");updateSendAvailability();
        filesIo.execute(()->{try{JSONArray incoming=readBackup(uri);ui.post(()->{if(destroyed)return;importingBackup=false;updateSendAvailability();status.setText(key.isEmpty()?"Configurá tu clave API para comenzar":"NexoAI · clave guardada");if(incoming.length()==0){toast("La copia no tiene conversaciones.");return;}
            Sheet confirm=new Sheet("Importar conversaciones","Se agregarán "+incoming.length()+" conversaciones nuevas. Las existentes se conservarán. Volver a importar la misma copia creará duplicados.");
            confirm.body.addView(button("Importar",()->{if(busy||loadingAttachments)return;persistDraft();android.content.SharedPreferences.Editor drafts=getSharedPreferences("drafts",0).edit();
                for(int i=0;i<incoming.length();i++){JSONObject c=incoming.optJSONObject(i);drafts.putString(c.optString("id"),c.optString("importDraft"));c.remove("importDraft");chats.put(c);}drafts.apply();save();confirm.dialog.dismiss();toast("Conversaciones importadas");history();}));confirm.show();});}
            catch(Exception ex){ui.post(()->{if(destroyed)return;importingBackup=false;updateSendAvailability();status.setText("No se pudo importar la copia");toast(ex.getMessage()==null?"Copia inválida":ex.getMessage());});}});
    }
    private void exportChat(JSONObject c){
        StringBuilder out=new StringBuilder("# ").append(c.optString("title")).append("\n");JSONArray ms=c.optJSONArray("messages");if(ms!=null)for(int j=0;j<ms.length();j++){JSONObject m=ms.optJSONObject(j);if(m==null)continue;out.append("\n## ").append("user".equals(m.optString("role"))?"Vos":"NexoAI").append("\n\n").append(m.optString("text")).append("\n");JSONArray f=m.optJSONArray("files");if(f!=null)for(int k=0;k<f.length();k++)out.append("\n- Adjunto: ").append(f.optString(k)).append("\n");}
        saveTextFile(out.toString(),"NexoAI-"+c.optString("title","chat").replaceAll("[^\\p{L}\\p{N} _-]","_")+".md","text/markdown","Conversación exportada");
    }
    private void pick(){if(busy||loadingAttachments||importingBackup)return;Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("*/*");i.addCategory(Intent.CATEGORY_OPENABLE);i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true);i.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"image/*","application/pdf","text/*","application/json"});try{startActivityForResult(i,14);}catch(ActivityNotFoundException e){toast("No hay selector de archivos disponible");}}
    private JSONObject readAttachment(Uri uri,int remaining)throws IOException{
        String mime=getContentResolver().getType(uri),name="Adjunto";try(Cursor c=getContentResolver().query(uri,null,null,null,null)){if(c!=null&&c.moveToFirst()){int idx=c.getColumnIndex(OpenableColumns.DISPLAY_NAME);if(idx>=0)name=c.getString(idx);}}
        if(mime==null)mime="";if(!mime.startsWith("image/")&&!mime.equals("application/pdf")&&!mime.startsWith("text/")&&!mime.equals("application/json"))throw new IOException("Formato no compatible: "+name);
        byte[] bytes;try(InputStream in=getContentResolver().openInputStream(uri);ByteArrayOutputStream out=new ByteArrayOutputStream()){if(in==null)throw new IOException("Archivo inaccesible");byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1){if(out.size()+n>Math.min(remaining,12*1024*1024))throw new IOException("Se superó el límite de adjuntos (12 MiB en total).");out.write(b,0,n);}bytes=out.toByteArray();}
        JSONObject part=mime.startsWith("text/")||mime.equals("application/json")?obj("text","Archivo: "+name+"\n"+new String(bytes,StandardCharsets.UTF_8)):obj("inlineData",obj("mimeType",mime,"data",android.util.Base64.encodeToString(bytes,android.util.Base64.NO_WRAP)));
        JSONObject attachment=obj("name",name,"part",part,"bytes",bytes.length,"mime",mime);
        if(mime.startsWith("image/")){try{BitmapFactory.Options options=new BitmapFactory.Options();options.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(bytes,0,bytes.length,options);int sample=1;while(Math.max(options.outWidth,options.outHeight)/sample>384&&sample<32768)sample*=2;options.inJustDecodeBounds=false;options.inSampleSize=sample;Bitmap thumb=BitmapFactory.decodeByteArray(bytes,0,bytes.length,options);if(thumb!=null){ByteArrayOutputStream preview=new ByteArrayOutputStream();thumb.compress(Bitmap.CompressFormat.JPEG,85,preview);put(attachment,"thumbnail",android.util.Base64.encodeToString(preview.toByteArray(),android.util.Base64.NO_WRAP));thumb.recycle();}}catch(RuntimeException ignored){}}
        return attachment;
    }
    @Override protected void onActivityResult(int r,int result,Intent data){
        super.onActivityResult(r,result,data);
        if(r==17){if(result==RESULT_OK&&data!=null&&data.getData()!=null)importBackup(data.getData());return;}
        if(r==15){if(result==RESULT_OK&&data!=null&&!busy&&chat.optString("id").equals(voiceChatId)){ArrayList<String> words=data.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS);if(words!=null&&!words.isEmpty()){int pos=Math.max(0,input.getSelectionStart());input.getText().insert(pos,(pos>0?" ":"")+words.get(0));input.setSelection(input.length());}}voiceChatId=null;return;}
        if(r==16){String content=exportText;String success=exportSuccess;exportText=null;if(result==RESULT_OK&&data!=null&&data.getData()!=null&&content!=null){Uri target=data.getData();filesIo.execute(()->{try(OutputStream out=getContentResolver().openOutputStream(target,"w")){if(out==null)throw new IOException();out.write(content.getBytes(StandardCharsets.UTF_8));ui.post(()->{if(!destroyed)toast(success);});}catch(Exception e){ui.post(()->{if(!destroyed)toast("No se pudo guardar el archivo");});}});}return;}
        if(r!=14||result!=RESULT_OK||data==null||busy||loadingAttachments)return;
        ArrayList<Uri> uris=new ArrayList<>();if(data.getClipData()!=null){for(int i=0;i<data.getClipData().getItemCount()&&uris.size()<8;i++){Uri u=data.getClipData().getItemAt(i).getUri();if(u!=null&&!uris.contains(u))uris.add(u);}}else if(data.getData()!=null)uris.add(data.getData());if(uris.isEmpty())return;
        final String owner=chat.optString("id");int used=0;for(int i=0;i<attachments.length();i++)used+=attachments.optJSONObject(i).optInt("bytes");final int available=12*1024*1024-used;loadingAttachments=true;status.setText("Preparando archivos…");updateSendAvailability();
        filesIo.execute(()->{ArrayList<JSONObject> loaded=new ArrayList<>();String error=null;int left=available;try{for(Uri uri:uris){JSONObject file=readAttachment(uri,left);left-=file.optInt("bytes");loaded.add(file);}}catch(Exception e){error=e.getMessage()==null?"No se pudo leer un archivo":e.getMessage();}final String failure=error;ui.post(()->{if(destroyed)return;loadingAttachments=false;if(owner.equals(chat.optString("id"))){for(JSONObject f:loaded)attachments.put(f);persistAttachments();refreshAttachments();status.setText(loaded.isEmpty()?"No se agregaron archivos":loaded.size()+" archivo(s) listo(s)");}else updateSendAvailability();if(failure!=null)toast(failure);});});
    }
    private Bitmap thumbnail(JSONObject a){try{String data=a.optString("thumbnail");if(data.isEmpty())return null;byte[] b=android.util.Base64.decode(data,android.util.Base64.NO_WRAP);return BitmapFactory.decodeByteArray(b,0,b.length);}catch(RuntimeException e){return null;}}
    private String fileSize(int bytes){return bytes>=1048576?String.format(Locale.ROOT,"%.1f MiB",bytes/1048576.0):Math.max(1,(bytes+1023)/1024)+" KiB";}
    private void previewAttachment(JSONObject a){if(busy||loadingAttachments)return;Sheet sh=new Sheet(a.optString("name"),fileSize(a.optInt("bytes"))+" · "+a.optString("mime","Archivo"));Bitmap bitmap=thumbnail(a);if(bitmap!=null){ImageView preview=new ImageView(this);preview.setImageBitmap(bitmap);preview.setScaleType(ImageView.ScaleType.FIT_CENTER);sh.body.addView(preview,new LinearLayout.LayoutParams(-1,dp(240)));}else{JSONObject part=a.optJSONObject("part");String txt=part==null?"":part.optString("text");if(!txt.isEmpty()){ScrollView sc=new ScrollView(this);TextView preview=text(txt.length()>4000?txt.substring(0,4000)+"…":txt,14,fg);preview.setTextIsSelectable(true);sc.addView(preview);sh.body.addView(sc,new LinearLayout.LayoutParams(-1,dp(220)));}else sh.body.addView(text("El archivo está listo para adjuntar. No hay vista previa disponible para este formato.",14,muted));}sh.show();}
    private void refreshAttachments(){
        attachedRow.removeAllViews();attachmentStrip.setVisibility(attachments.length()==0?View.GONE:View.VISIBLE);
        for(int i=0;i<attachments.length();i++){final int n=i;JSONObject a=attachments.optJSONObject(i);LinearLayout chip=row();chip.setPadding(dp(9),dp(3),dp(4),dp(3));chip.setBackground(shape(soft,border,16));Bitmap thumb=thumbnail(a);if(thumb!=null){ImageView image=new ImageView(this);image.setImageBitmap(thumb);image.setScaleType(ImageView.ScaleType.CENTER_CROP);image.setBackground(shape(bg,0,10));image.setClipToOutline(true);image.setContentDescription("Vista previa de "+a.optString("name"));image.setOnClickListener(v->previewAttachment(a));chip.addView(image,new LinearLayout.LayoutParams(dp(44),dp(44)));}else chip.addView(icon("attach",accent,20));gap(chip,6);LinearLayout details=col();TextView title=text(a.optString("name"),12,fg);title.setMaxWidth(dp(160));title.setSingleLine(true);title.setEllipsize(android.text.TextUtils.TruncateAt.END);details.addView(title);gap(details,4);details.addView(text(fileSize(a.optInt("bytes")),10,muted));details.setOnClickListener(v->previewAttachment(a));chip.addView(details);chip.addView(iconButton("close","Quitar adjunto",Color.TRANSPARENT,muted,()->{if(!busy&&!loadingAttachments){attachments.remove(n);persistAttachments();refreshAttachments();}}));attachedRow.addView(chip);gap(attachedRow,7);}updateSendAvailability();
    }
    private void sendOrStop(){if(busy){if(job!=null){Gemini active=job;new Thread(active::cancel,"nexo-cancel").start();}sendIcon.setEnabled(false);status.setText("Deteniendo…");return;}if(loadingAttachments||importingBackup)return;if(key.isEmpty()){settings();return;}stopSpeech();String s=input.getText().toString().trim();if(s.isEmpty()&&attachments.length()==0)return;JSONArray parts=new JSONArray(),names=new JSONArray();if(!s.isEmpty())parts.put(obj("text",s));for(int i=0;i<attachments.length();i++){JSONObject a=attachments.optJSONObject(i);parts.put(a.optJSONObject("part"));names.put(a.optString("name"));}if(messages().length()==0)put(chat,"title",s.isEmpty()?"Adjunto":s.substring(0,Math.min(45,s.length())));messages().put(obj("role","user","text",s,"parts",parts,"files",names));attachments=new JSONArray();chat.remove("pendingAttachments");input.setText("");persistDraft();save();boolean first=messages().length()==1;if(first){transcript.removeAllViews();transcript.setGravity(Gravity.TOP);conversationTitle.setText(chat.optString("title"));conversationBar.setVisibility(View.VISIBLE);}View oldRetry=transcript.findViewWithTag("last-retry");if(oldRetry!=null)oldRetry.setVisibility(View.GONE);addMessage(messages().optJSONObject(messages().length()-1),messages().length()-1);View last=transcript.getChildAt(transcript.getChildCount()-1);appear(last,10,200);refreshAttachments();generate();}
    private void regenerate(){if(busy||loadingAttachments||messages().length()==0)return;if(key.isEmpty()){settings();return;}int n=messages().length()-1;if(!messages().optJSONObject(n).optString("role").equals("model"))return;messages().remove(n);save();render();generate();}
    private void generate(){if(busy||loadingAttachments||importingBackup)return;stopSpeech();JSONArray hist=new JSONArray();for(int i=0;i<messages().length();i++){JSONObject m=messages().optJSONObject(i);JSONArray p=m.optJSONArray("parts");if(p!=null&&p.length()>0)hist.put(obj("role",m.optString("role"),"parts",p));}final String requestKey=key,requestModel=model,requestEffort=effort,instruction=Personality.compose(systemPrompt,chat.optInt("mode"),custom);busy=true;retryStatus.setVisibility(View.GONE);continueStatus.setVisibility(View.GONE);follow=true;started=SystemClock.elapsedRealtime();answer.setLength(0);synchronized(pending){pending.setLength(0);latestUsage=null;}job=new Gemini();final Gemini g=job;setSendState(true);sendIcon.setAlpha(1f);status.setText("Generando respuesta…");streamText=addMessage(obj("role","model","text",""),-1);scrollBottom();ui.post(flush);new Thread(()->{String error=null;try{g.run(requestKey,requestModel,requestEffort,instruction,hist,(delta,usage)->{synchronized(pending){pending.append(delta);if(usage!=null)latestUsage=usage;}});if(g.cancelled)error="Generación detenida";else if(g.incomplete)error="La respuesta quedó incompleta."; }catch(Exception e){error=g.cancelled?"Generación detenida":(e.getMessage()==null?"Error de conexión":e.getMessage());}String err=error;ui.post(()->finish(g,err));},"nexo-stream").start();}
    private void flushNow(){String s;synchronized(pending){s=pending.toString();pending.setLength(0);}if(!s.isEmpty()&&streamText!=null){answer.append(s);stopThinking();if(thinking!=null)thinking.setVisibility(View.GONE);showMarkdown(streamText,answer.toString());if(follow)scrollBottom();}}
    private void finish(Gemini g,String err){if(destroyed||g!=job)return;flushNow();stopThinking();busy=false;ui.removeCallbacks(flush);String response=answer.toString();JSONObject usage; synchronized(pending){usage=latestUsage;}if(!response.isEmpty()){JSONArray p=err==null&&g.parts.length()>0?g.parts:new JSONArray().put(obj("text",response));messages().put(obj("role","model","text",response,"parts",p,"interrupted",err!=null));}job=null;boolean wasFollowing=follow;int oldY=scroll.getScrollY();save();
        // Finalize only the streaming card; preserve the composer, keyboard and scroll.
        if(streamText!=null&&streamText.getParent() instanceof View){View card=(View)streamText.getParent();if(card.getParent()==transcript)transcript.removeView(card);}streamText=null;
        if(!response.isEmpty())addMessage(messages().optJSONObject(messages().length()-1),messages().length()-1);
        setSendState(false);updateSendAvailability();updateRecovery();
        if(wasFollowing)scrollBottom();else scroll.post(()->{scroll.scrollTo(0,oldY);follow=false;updateJump();});
        String info=err==null?(response.isEmpty()?"No se recibió texto. Podés reintentar.":"Respuesta finalizada"):friendlyError(err);if(usage!=null){recordUsage(usage);info+=" · "+usage.optInt("totalTokenCount")+" tokens";}info+=" · "+(SystemClock.elapsedRealtime()-started)/1000.0+" s";status.setText(info);}
    private void recordUsage(JSONObject usage){
        android.content.SharedPreferences p=getSharedPreferences("usage",0);
        String date=new java.text.SimpleDateFormat("yyyy-MM-dd",Locale.ROOT).format(new Date());
        long total=Math.max(0,usage.optLong("totalTokenCount",0)),input=Math.max(0,usage.optLong("promptTokenCount",0)),output=Math.max(0,usage.optLong("candidatesTokenCount",0)),thought=Math.max(0,usage.optLong("thoughtsTokenCount",0));
        boolean today=date.equals(p.getString("date",""));
        p.edit().putString("date",date).putLong("requests",p.getLong("requests",0)+1).putLong("total",p.getLong("total",0)+total).putLong("input",p.getLong("input",0)+input).putLong("output",p.getLong("output",0)+output).putLong("thought",p.getLong("thought",0)+thought).putLong("todayTotal",(today?p.getLong("todayTotal",0):0)+total).putLong("todayRequests",(today?p.getLong("todayRequests",0):0)+1).apply();
    }
    private void usageStats(){
        android.content.SharedPreferences p=getSharedPreferences("usage",0);String date=new java.text.SimpleDateFormat("yyyy-MM-dd",Locale.ROOT).format(new Date());boolean today=date.equals(p.getString("date",""));java.text.NumberFormat fmt=java.text.NumberFormat.getIntegerInstance(new Locale("es","UY"));
        Sheet sh=new Sheet("Consumo de tokens","Estadísticas locales desde NexoAI 4.0. No representan la cuota completa de Google.");String[] titles={"Tokens de hoy","Solicitudes con datos hoy","Tokens acumulados","Entrada acumulada","Salida acumulada","Razonamiento acumulado","Solicitudes con datos"};long[] counts={today?p.getLong("todayTotal",0):0,today?p.getLong("todayRequests",0):0,p.getLong("total",0),p.getLong("input",0),p.getLong("output",0),p.getLong("thought",0),p.getLong("requests",0)};
        ScrollView sc=new ScrollView(this);LinearLayout list=col();sc.addView(list);for(int i=0;i<titles.length;i++){LinearLayout r=row();TextView label=text(titles[i],13,muted);r.addView(label,new LinearLayout.LayoutParams(0,-2,1));TextView count=text(fmt.format(counts[i]),16,fg);weight(count,650);r.addView(count);r.setPadding(dp(6),dp(13),dp(6),dp(13));list.addView(r);divider(list);}gap(list,10);list.addView(text("Solo se contabilizan las respuestas para las que Gemini devolvió datos de uso. No incluye otras aplicaciones, dispositivos ni solicitudes sin metadatos.",12,muted));sh.body.addView(sc,new LinearLayout.LayoutParams(-1,Math.min(dp(430),getResources().getDisplayMetrics().heightPixels/2)));sh.show();
    }
    private String friendlyError(String error){if(error.contains("HTTP 429"))return "Límite de Gemini alcanzado. Probá más tarde.";if(error.contains("HTTP 401")||error.contains("HTTP 403"))return "Revisá la clave API y sus permisos.";if(error.contains("HTTP 400"))return "Solicitud no compatible con el modelo.";if(error.contains("HTTP 5"))return "El servicio no está disponible temporalmente.";return error;}
    private void toast(String s){Toast.makeText(this,s==null?"Error":s,Toast.LENGTH_SHORT).show();}
}
