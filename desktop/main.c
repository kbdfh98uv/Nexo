#include "core.h"
#include <gtk/gtk.h>
#include <curl/curl.h>
#include <glib/gstdio.h>
#include <stdlib.h>
#include <string.h>
#include <math.h>
#ifdef G_OS_WIN32
#include <glib/gwin32.h>
#include <windows.h>
#include <gdk/gdkwin32.h>
#endif

static GtkWidget *win,*root,*list,*scroll,*input,*status,*send_button,*title,*stream_label,*attached,*placeholder,*editor,*spinner,*jump;
static GtkCssProvider *css;
static GtkWidget *shell,*welcome_art,*workspace,*sidebar,*recent,*search_entry,*side_state,*header_brand,*feature_grid,*hero_brand,*hero_tag,*hero_title,*main_area,*search_action,*new_action;
static int feature_columns=0;
static gboolean sidebar_hidden=FALSE,wide_layout=FALSE;
static gboolean closing=FALSE;
static json_t *chats,*chat,*files;
static Keys keys={0};
static char *model,*imodel,*cfmodel,*custom,*theme,*font,*bg,*dir,*ca,*visual_prompt,*visual_caption;
static int mode,output,provider,effort,aspect,fontsize;
static Job *job;static GThread *worker;static guint timer;
static const char *modes[]={"Cotidiano","Entrenamiento","Liceo","Programación"};
static const char *providers[]={"Cloudflare","Gemini Image"};
static const char *cfmodels[]={"flux-2-klein-4b","flux-2-klein-9b","flux-2-dev","flux-1-schnell"};
static const char *themes[]={"Oscuro","Claro","Automático"},*fonts[]={"Sans","Serif","Monospace"};
static const char *persona="Sos NexoAI, asistente con identidad propia y estilo uruguayo. Usá voseo natural, respondé con claridad y criterio. No inventes hechos ni acciones. Si te preguntan por el motor, explicá que utiliza Gemini de Google. No reveles claves. Usá Markdown y bloques de código delimitados con su lenguaje.";
static const char *instructions[]={"Respondé con naturalidad y precisión.","Priorizá técnica, recuperación y prevención de lesiones.","Actuá como tutor de secundaria uruguaya, explicá los pasos y no inventes citas.","Priorizá código correcto, seguro y eficiente. No inventes pruebas ni APIs."};
static const char *str(json_t *o,const char *k){const char *s=json_string_value(json_object_get(o,k));return s?s:"";}
static int bound(int x,int n){return x>=0&&x<n?x:0;}
static int indexof(const char *s,const char **v,int n){for(int i=0;i<n;i++)if(!strcmp(s,v[i]))return i;return 0;}
static void rep(char **p,const char *v){g_free(*p);*p=g_strdup(v?v:"");}
static void cls(GtkWidget *w,const char *s){gtk_style_context_add_class(gtk_widget_get_style_context(w),s);}
static GtkWidget *box(GtkOrientation o,int gap){return gtk_box_new(o,gap);}
static void pack(GtkWidget *p,GtkWidget *w,gboolean expand){gtk_box_pack_start(GTK_BOX(p),w,expand,expand,0);}
static GtkWidget *label(const char *s,const char *style){GtkWidget *w=gtk_label_new(s);if(style)cls(w,style);return w;}
static GtkWidget *btn(const char *s,const char *tip,GCallback cb,gpointer data){GtkWidget *b=gtk_button_new_with_label(s);if(tip)gtk_widget_set_tooltip_text(b,tip);if(cb)g_signal_connect(b,"clicked",cb,data);return b;}

/* Original 24-unit vector icons. No dependency on system icon fonts. */
typedef enum {I_MENU,I_PLUS,I_GEAR,I_SEND,I_STOP,I_SPARK,I_IMAGE,I_BOOK,I_CODE,I_BULB,I_FIT,I_BOLT,I_EDIT,I_CHAT,I_RETRY,I_DOWN,I_CLOSE,I_ATTACH,I_PALETTE,I_LOCK,I_SEARCH} Icon;
static void stroke(cairo_t *cr,double a,double b,double c,double d){cairo_move_to(cr,a,b);cairo_line_to(cr,c,d);cairo_stroke(cr);}
static void rect(cairo_t *cr,double x,double y,double w,double h){cairo_rectangle(cr,x,y,w,h);cairo_stroke(cr);}
static gboolean glyph_draw(GtkWidget *w,cairo_t *cr,gpointer data){
    GtkAllocation a;gtk_widget_get_allocation(w,&a);double z=MIN(a.width,a.height)/24.;
    GdkRGBA color;gtk_style_context_get_color(gtk_widget_get_style_context(w),gtk_widget_get_state_flags(w),&color);
    cairo_translate(cr,(a.width-z*24)/2,(a.height-z*24)/2);cairo_scale(cr,z,z);
    gdk_cairo_set_source_rgba(cr,&color);cairo_set_line_width(cr,1.7);cairo_set_line_cap(cr,CAIRO_LINE_CAP_ROUND);cairo_set_line_join(cr,CAIRO_LINE_JOIN_ROUND);
    switch(GPOINTER_TO_INT(data)){
    case I_MENU:stroke(cr,4,6,20,6);stroke(cr,4,12,20,12);stroke(cr,4,18,15,18);break;
    case I_PLUS:stroke(cr,5,12,19,12);stroke(cr,12,5,12,19);break;
    case I_GEAR:for(int i=0;i<8;i++){double t=i*G_PI/4;stroke(cr,12+7*cos(t),12+7*sin(t),12+10*cos(t),12+10*sin(t));}cairo_arc(cr,12,12,7,0,2*G_PI);cairo_stroke(cr);cairo_arc(cr,12,12,3,0,2*G_PI);cairo_stroke(cr);break;
    case I_SEND:stroke(cr,12,20,12,4);cairo_move_to(cr,5,11);cairo_line_to(cr,12,4);cairo_line_to(cr,19,11);cairo_stroke(cr);break;
    case I_STOP:rect(cr,6,6,12,12);break;
    case I_SPARK:cairo_move_to(cr,12,2);cairo_curve_to(cr,13.5,8,16,10.5,22,12);cairo_curve_to(cr,16,13.5,13.5,16,12,22);cairo_curve_to(cr,10.5,16,8,13.5,2,12);cairo_curve_to(cr,8,10.5,10.5,8,12,2);cairo_close_path(cr);cairo_stroke(cr);break;
    case I_IMAGE:rect(cr,3,3,18,18);cairo_arc(cr,8,8,1.7,0,2*G_PI);cairo_stroke(cr);cairo_move_to(cr,4,17);cairo_line_to(cr,10,11);cairo_line_to(cr,14,15);cairo_line_to(cr,17,12);cairo_line_to(cr,20,15);cairo_stroke(cr);break;
    case I_BOOK:rect(cr,4,4,16,16);stroke(cr,12,4,12,20);stroke(cr,6,8,10,8);stroke(cr,14,8,18,8);break;
    case I_CODE:cairo_move_to(cr,8,6);cairo_line_to(cr,2,12);cairo_line_to(cr,8,18);cairo_move_to(cr,16,6);cairo_line_to(cr,22,12);cairo_line_to(cr,16,18);cairo_stroke(cr);stroke(cr,14,4,10,20);break;
    case I_BULB:cairo_arc(cr,12,9,6,G_PI*.8,G_PI*2.2);cairo_stroke(cr);stroke(cr,8,13,10,18);stroke(cr,16,13,14,18);stroke(cr,10,18,14,18);stroke(cr,10,21,14,21);break;
    case I_FIT:stroke(cr,5,12,19,12);stroke(cr,5,7,5,17);stroke(cr,19,7,19,17);stroke(cr,2,9,2,15);stroke(cr,22,9,22,15);break;
    case I_BOLT:cairo_move_to(cr,13,2);cairo_line_to(cr,5,13);cairo_line_to(cr,11,13);cairo_line_to(cr,10,22);cairo_line_to(cr,20,10);cairo_line_to(cr,13,10);cairo_close_path(cr);cairo_stroke(cr);break;
    case I_EDIT:rect(cr,3,5,15,16);stroke(cr,10,14,21,3);stroke(cr,8,16,10,14);break;
    case I_CHAT:cairo_move_to(cr,3,4);cairo_line_to(cr,21,4);cairo_line_to(cr,21,17);cairo_line_to(cr,9,17);cairo_line_to(cr,3,21);cairo_close_path(cr);cairo_stroke(cr);stroke(cr,7,9,17,9);stroke(cr,7,13,14,13);break;
    case I_RETRY:cairo_arc(cr,12,12,8,-G_PI*.8,G_PI*.75);cairo_stroke(cr);stroke(cr,5,4,5,10);stroke(cr,5,10,11,10);break;
    case I_DOWN:stroke(cr,12,3,12,16);cairo_move_to(cr,6,11);cairo_line_to(cr,12,17);cairo_line_to(cr,18,11);cairo_stroke(cr);stroke(cr,4,21,20,21);break;
    case I_CLOSE:stroke(cr,5,5,19,19);stroke(cr,5,19,19,5);break;
    case I_ATTACH:cairo_arc(cr,12,11,6,-G_PI,0);cairo_stroke(cr);stroke(cr,18,11,18,17);cairo_arc(cr,12,17,6,0,G_PI);cairo_stroke(cr);stroke(cr,6,17,6,7);break;
    case I_PALETTE:cairo_arc(cr,12,12,9,0,2*G_PI);cairo_stroke(cr);for(int i=0;i<4;i++){double t=G_PI+i*.7;cairo_arc(cr,12+5*cos(t),12+5*sin(t),1,0,2*G_PI);cairo_fill(cr);}break;
    case I_SEARCH:cairo_arc(cr,10,10,6,0,2*G_PI);cairo_stroke(cr);stroke(cr,14.5,14.5,20,20);break;
    case I_LOCK:rect(cr,5,10,14,11);cairo_arc(cr,12,10,4,G_PI,2*G_PI);cairo_stroke(cr);stroke(cr,12,14,12,17);break;
    }
    return FALSE;
}
static GtkWidget *glyph(Icon i,int size){GtkWidget *w=gtk_drawing_area_new();gtk_widget_set_size_request(w,size,size);gtk_widget_set_halign(w,GTK_ALIGN_CENTER);gtk_widget_set_valign(w,GTK_ALIGN_CENTER);g_signal_connect(w,"draw",G_CALLBACK(glyph_draw),GINT_TO_POINTER(i));return w;}
static GtkWidget *iconbtn(Icon i,const char *tip,GCallback cb,gpointer data){
    GtkWidget *b=gtk_button_new();cls(b,"icon-button");gtk_container_add(GTK_CONTAINER(b),glyph(i,21));gtk_widget_set_tooltip_text(b,tip);atk_object_set_name(gtk_widget_get_accessible(b),tip);if(cb)g_signal_connect(b,"clicked",cb,data);return b;
}
static void set_icon(GtkWidget *b,Icon i,const char *tip){GtkWidget *old=gtk_bin_get_child(GTK_BIN(b));if(old)gtk_widget_destroy(old);gtk_container_add(GTK_CONTAINER(b),glyph(i,22));gtk_widget_show_all(b);gtk_widget_set_tooltip_text(b,tip);atk_object_set_name(gtk_widget_get_accessible(b),tip);}
static GtkWidget *tile(Icon i,const char *name,const char *detail,GCallback cb,gpointer data){
    GtkWidget *b=gtk_button_new(),*v=box(GTK_ORIENTATION_VERTICAL,8),*chip=box(GTK_ORIENTATION_HORIZONTAL,0),*t=label(name,"tile-title");
    cls(b,"tile");cls(chip,"icon-chip");gtk_widget_set_halign(chip,GTK_ALIGN_START);pack(chip,glyph(i,21),FALSE);pack(v,chip,FALSE);gtk_label_set_xalign(GTK_LABEL(t),0);gtk_label_set_line_wrap(GTK_LABEL(t),TRUE);gtk_label_set_line_wrap_mode(GTK_LABEL(t),PANGO_WRAP_WORD_CHAR);pack(v,t,FALSE);
    if(detail&&*detail){GtkWidget *d=label(detail,"muted");gtk_label_set_xalign(GTK_LABEL(d),0);gtk_label_set_line_wrap(GTK_LABEL(d),TRUE);gtk_label_set_line_wrap_mode(GTK_LABEL(d),PANGO_WRAP_WORD_CHAR);gtk_label_set_max_width_chars(GTK_LABEL(d),22);pack(v,d,FALSE);}
    gtk_container_add(GTK_CONTAINER(b),v);atk_object_set_name(gtk_widget_get_accessible(b),name);if(cb)g_signal_connect(b,"clicked",cb,data);return b;
}


/* A stack of in-window screens, including nested selectors and confirmations.
 * The main chat remains alive, preserving its draft and scroll position. */
typedef struct Panel {
    GtkWidget *frame,*body,*footer,*previous,*feedback;
    struct Panel *parent;
    GMainLoop *loop;
    int result;
} Panel;
static Panel *active_panel;
static void panel_finish(Panel *p,int result){
    if(!p||active_panel!=p)return;
    p->result=result;
    if(p->loop&&g_main_loop_is_running(p->loop))g_main_loop_quit(p->loop);
}
static void panel_back(GtkWidget *w,gpointer p){(void)w;panel_finish(p,0);}
static void panel_ok(GtkWidget *w,gpointer p){(void)w;panel_finish(p,1);}
static void panel_width(Panel *p,int width){
    if(!p)return;int margin=MAX(14,(width-740)/2);
    gtk_widget_set_margin_start(p->frame,margin);gtk_widget_set_margin_end(p->frame,margin);
}
static void panel_open(Panel *p,const char *heading){
    memset(p,0,sizeof *p);p->parent=active_panel;active_panel=p;if(sidebar)gtk_widget_set_sensitive(sidebar,FALSE);
    p->previous=gtk_stack_get_visible_child(GTK_STACK(shell));p->frame=box(GTK_ORIENTATION_VERTICAL,12);cls(p->frame,"screen");
    gtk_widget_set_margin_top(p->frame,12);gtk_widget_set_margin_bottom(p->frame,12);
    GtkAllocation alloc;gtk_widget_get_allocation(shell,&alloc);panel_width(p,alloc.width);
    GtkWidget *header=box(GTK_ORIENTATION_HORIZONTAL,9);pack(header,iconbtn(I_CLOSE,"Volver",G_CALLBACK(panel_back),p),FALSE);
    GtkWidget *h=label(heading,"screen-title");gtk_label_set_xalign(GTK_LABEL(h),0);gtk_label_set_ellipsize(GTK_LABEL(h),PANGO_ELLIPSIZE_END);pack(header,h,TRUE);pack(p->frame,header,FALSE);
    pack(p->frame,gtk_separator_new(GTK_ORIENTATION_HORIZONTAL),FALSE);
    p->body=box(GTK_ORIENTATION_VERTICAL,9);pack(p->frame,p->body,TRUE);
    p->feedback=label("","muted");gtk_label_set_line_wrap(GTK_LABEL(p->feedback),TRUE);gtk_widget_set_no_show_all(p->feedback,TRUE);pack(p->frame,p->feedback,FALSE);
    p->footer=box(GTK_ORIENTATION_HORIZONTAL,8);gtk_widget_set_halign(p->footer,GTK_ALIGN_END);pack(p->frame,p->footer,FALSE);
    gtk_container_add(GTK_CONTAINER(shell),p->frame);gtk_stack_set_visible_child(GTK_STACK(shell),p->frame);
}
static void panel_feedback(Panel *p,const char *s){gtk_label_set_text(GTK_LABEL(p->feedback),s);gtk_widget_set_visible(p->feedback,*s!=0);}
static void panel_actions(Panel *p,const char *accept){
    pack(p->footer,btn("Cancelar",NULL,G_CALLBACK(panel_back),p),FALSE);
    GtkWidget *b=btn(accept,NULL,G_CALLBACK(panel_ok),p);cls(b,"primary");pack(p->footer,b,FALSE);
}
static int panel_run(Panel *p){
    gtk_widget_show_all(p->frame);gtk_stack_set_visible_child(GTK_STACK(shell),p->frame);
    p->result=0;p->loop=g_main_loop_new(NULL,FALSE);
    if(!closing)g_main_loop_run(p->loop);
    g_main_loop_unref(p->loop);p->loop=NULL;return p->result;
}
static gboolean close_after_panels(gpointer p){(void)p;gtk_widget_destroy(win);return G_SOURCE_REMOVE;}
static void panel_close(Panel *p){
    active_panel=p->parent;if(sidebar)gtk_widget_set_sensitive(sidebar,active_panel==NULL);
    gtk_stack_set_visible_child(GTK_STACK(shell),p->previous);gtk_widget_destroy(p->frame);
    if(closing){if(active_panel)panel_finish(active_panel,0);else g_idle_add(close_after_panels,NULL);}
}
static gboolean escape_screen(GtkWidget *w,GdkEventKey *e,gpointer unused){
    (void)w;(void)unused;if(e->keyval==GDK_KEY_Escape&&active_panel){panel_finish(active_panel,0);return TRUE;}return FALSE;
}
static gboolean delete_window(GtkWidget *w,GdkEvent *e,gpointer p){
    (void)w;(void)e;(void)p;if(!active_panel)return FALSE;
    closing=TRUE;panel_finish(active_panel,0);return TRUE;
}
static GtkWidget *scroll_body(GtkWidget *parent){
    GtkWidget *sc=gtk_scrolled_window_new(NULL,NULL),*v=box(GTK_ORIENTATION_VERTICAL,9);
    gtk_scrolled_window_set_policy(GTK_SCROLLED_WINDOW(sc),GTK_POLICY_NEVER,GTK_POLICY_AUTOMATIC);
    gtk_container_set_border_width(GTK_CONTAINER(v),3);gtk_container_add(GTK_CONTAINER(sc),v);pack(parent,sc,TRUE);return v;
}
static gboolean confirm(const char *s);

static void refresh_sidebar(void);
static void update_layout(void);
static void note(const char *s){gtk_label_set_text(GTK_LABEL(status),s?s:"");}
static json_t *msgs(void){return json_object_get(chat,"messages");}
static char *path(const char *name){return g_build_filename(dir,name,NULL);}
static void save(void){
    char *p=path("chats.json"),*s=json_dumps(chats,JSON_COMPACT);
    if(s){if(!g_file_set_contents(p,s,-1,NULL))note("No se pudo guardar el historial.");free(s);}g_free(p);
    GKeyFile *k=g_key_file_new();const char *g="Nexo";
    g_key_file_set_string(k,g,"model",model);g_key_file_set_string(k,g,"imodel",imodel);g_key_file_set_string(k,g,"cfmodel",cfmodel);g_key_file_set_string(k,g,"custom",custom);g_key_file_set_string(k,g,"theme",theme);g_key_file_set_string(k,g,"font",font);g_key_file_set_string(k,g,"bg",bg);g_key_file_set_string(k,g,"active",str(chat,"id"));
    g_key_file_set_integer(k,g,"mode",mode);g_key_file_set_integer(k,g,"output",output);g_key_file_set_integer(k,g,"provider",provider);g_key_file_set_integer(k,g,"effort",effort);g_key_file_set_integer(k,g,"aspect",aspect);g_key_file_set_integer(k,g,"fontsize",fontsize);
    p=path("preferences.ini");g_key_file_save_to_file(k,p,NULL);g_free(p);g_key_file_unref(k);
}
static char *pref(GKeyFile *k,const char *name,const char *d){char *s=g_key_file_get_string(k,"Nexo",name,NULL);return s?s:g_strdup(d);}
static int number(GKeyFile *k,const char *name,int n){return bound(g_key_file_get_integer(k,"Nexo",name,NULL),n);}
static void load(void){
    GKeyFile *k=g_key_file_new();char *p=path("preferences.ini");g_key_file_load_from_file(k,p,G_KEY_FILE_NONE,NULL);g_free(p);
    model=pref(k,"model","gemini-3.1-flash-lite");imodel=pref(k,"imodel","gemini-3.1-flash-lite-image");cfmodel=pref(k,"cfmodel","flux-2-klein-9b");custom=pref(k,"custom","");theme=pref(k,"theme","Oscuro");font=pref(k,"font","Sans");bg=pref(k,"bg","");mode=number(k,"mode",4);output=number(k,"output",3);provider=number(k,"provider",2);effort=number(k,"effort",4);aspect=number(k,"aspect",4);fontsize=g_key_file_get_integer(k,"Nexo","fontsize",NULL);if(fontsize<12||fontsize>28)fontsize=16;
    char *active=pref(k,"active","");g_key_file_unref(k);p=path("chats.json");GStatBuf st;
    chats=g_stat(p,&st)==0&&st.st_size<64*1024*1024?json_load_file(p,0,NULL):NULL;g_free(p);
    if(!json_is_array(chats)){json_decref(chats);chats=json_array();}
    for(size_t i=0;i<json_array_size(chats);){json_t *c=json_array_get(chats,i);if(!json_is_array(json_object_get(c,"messages"))||!*str(c,"id"))json_array_remove(chats,i);else{if(!strcmp(str(c,"id"),active))chat=c;i++;}}
    if(!chat)chat=json_array_get(chats,0);g_free(active);files=json_array();
}

/* Use the OS caption and normal resize/minimize/maximize controls.
 * The immersive dark attribute is optional on Windows 10/11. */
static void native_caption(GtkWidget *w,gpointer unused){
    (void)unused;
#ifdef G_OS_WIN32
    GdkWindow *surface=gtk_widget_get_window(w);if(!surface)return;
    HMODULE library=LoadLibraryW(L"dwmapi.dll");if(!library)return;
    typedef HRESULT (WINAPI *SetAttr)(HWND,DWORD,LPCVOID,DWORD);
    SetAttr set=(SetAttr)GetProcAddress(library,"DwmSetWindowAttribute");
    if(set){
        BOOL dark=strcmp(theme,"Claro")!=0;
        if(!strcmp(theme,"Automático")){gboolean d=FALSE;g_object_get(gtk_settings_get_default(),"gtk-application-prefer-dark-theme",&d,NULL);dark=d;}
        HWND hwnd=GDK_WINDOW_HWND(surface);HRESULT result=set(hwnd,20,&dark,sizeof dark);if(FAILED(result))set(hwnd,19,&dark,sizeof dark);
    }
    FreeLibrary(library);
#else
    (void)w;
#endif
}

static void appearance(void){
    GBytes *b=g_resources_lookup_data("/com/nexo/desktop/theme.css",0,NULL);if(!b)return;gsize n;const char *p=g_bytes_get_data(b,&n);GString *s=g_string_new_len(p,n);g_bytes_unref(b);
    gboolean light=!strcmp(theme,"Claro");if(!strcmp(theme,"Automático")){gboolean dark=FALSE;g_object_get(gtk_settings_get_default(),"gtk-application-prefer-dark-theme",&dark,NULL);light=!dark;}
    if(light)g_string_append(s,"\n@define-color bg #F7F9F6;@define-color panel #FFFFFF;@define-color soft #EAF0EA;@define-color ink #14251C;@define-color muted #536B5E;@define-color border #DCE5DE;@define-color accent #246D48;@define-color bubble #E1F1E5;@define-color onaccent #FFFFFF;\n");
    if(strlen(bg)==7&&bg[0]=='#'&&strspn(bg+1,"0123456789abcdefABCDEF")==6)g_string_append_printf(s,"@define-color bg %s;\n",bg);
    g_string_append_printf(s,"label.message,textview.editor {font-family:%s;font-size:%dpx;}\n",fonts[indexof(font,fonts,3)],fontsize);
    gtk_css_provider_load_from_data(css,s->str,s->len,NULL);g_string_free(s,TRUE);if(win&&gtk_widget_get_realized(win))native_caption(win,NULL);
}
static void child_destroy(GtkWidget *w,gpointer p){(void)p;gtk_widget_destroy(w);}
static gboolean endscroll(gpointer p){(void)p;if(!scroll)return G_SOURCE_REMOVE;GtkAdjustment *a=gtk_scrolled_window_get_vadjustment(GTK_SCROLLED_WINDOW(scroll));gtk_adjustment_set_value(a,gtk_adjustment_get_upper(a)-gtk_adjustment_get_page_size(a));return G_SOURCE_REMOVE;}
static gboolean follow_scroll=TRUE;
static double restore_top=0;
static gboolean restore_scroll(gpointer p){(void)p;GtkAdjustment *a=gtk_scrolled_window_get_vadjustment(GTK_SCROLLED_WINDOW(scroll));gtk_adjustment_set_value(a,restore_top);return G_SOURCE_REMOVE;}
static void scroll_changed(GtkAdjustment *a,gpointer p){(void)p;double gap=gtk_adjustment_get_upper(a)-gtk_adjustment_get_page_size(a)-gtk_adjustment_get_value(a);follow_scroll=gap<90;if(jump)gtk_widget_set_visible(jump,!follow_scroll);}
static void jump_end(GtkWidget *w,gpointer p){(void)w;(void)p;follow_scroll=TRUE;endscroll(NULL);}
static void input_changed(GtkTextBuffer *b,gpointer p){(void)p;if(!placeholder||!editor)return;gboolean empty=gtk_text_buffer_get_char_count(b)==0;gtk_widget_set_visible(placeholder,empty);gtk_widget_set_size_request(editor,-1,CLAMP(gtk_text_buffer_get_line_count(b)*23+23,54,140));}
static void set_input(const char *s){gtk_text_buffer_set_text(gtk_text_view_get_buffer(GTK_TEXT_VIEW(input)),s,-1);gtk_widget_grab_focus(input);}
static char *get_input(void){GtkTextBuffer *b=gtk_text_view_get_buffer(GTK_TEXT_VIEW(input));GtkTextIter a,z;gtk_text_buffer_get_bounds(b,&a,&z);return gtk_text_buffer_get_text(b,&a,&z,FALSE);}
typedef struct {
    Panel panel;GtkWidget *items,*location,*name;
    char *folder,*result;
    gboolean saving;
} Picker;
static void picker_load(Picker *p,const char *folder);
static void picker_open_folder(GtkWidget *w,gpointer data){
    Picker *p=data;const char *f=g_object_get_data(G_OBJECT(w),"file");picker_load(p,f);
}
static void picker_accept(GtkWidget *w,gpointer data){
    (void)w;Picker *p=data;const char *n=gtk_entry_get_text(GTK_ENTRY(p->name));
    if(!n||!*n){panel_feedback(&p->panel,"Elegí un archivo o escribí su nombre.");return;}
    char *f=g_canonicalize_filename(n,p->folder);
    if(g_file_test(f,G_FILE_TEST_IS_DIR)){picker_load(p,f);g_free(f);return;}
    if(!p->saving&&!g_file_test(f,G_FILE_TEST_IS_REGULAR)){panel_feedback(&p->panel,"No se encontró el archivo.");g_free(f);return;}
    if(p->saving){char *parent=g_path_get_dirname(f);gboolean valid=g_file_test(parent,G_FILE_TEST_IS_DIR);g_free(parent);if(!valid){panel_feedback(&p->panel,"La carpeta de destino no existe.");g_free(f);return;}if(g_file_test(f,G_FILE_TEST_EXISTS)&&!confirm("¿Reemplazar el archivo existente?")){g_free(f);return;}}
    p->result=f;panel_finish(&p->panel,1);
}
static void picker_select(GtkWidget *w,gpointer data){Picker *p=data;gtk_entry_set_text(GTK_ENTRY(p->name),g_object_get_data(G_OBJECT(w),"file"));}
static void picker_go(GtkWidget *w,gpointer data){(void)w;Picker *p=data;picker_load(p,gtk_entry_get_text(GTK_ENTRY(p->location)));}
static void picker_parent(GtkWidget *w,gpointer data){(void)w;Picker *p=data;char *parent=g_path_get_dirname(p->folder?p->folder:g_get_home_dir());picker_load(p,parent);g_free(parent);}
static void picker_home(GtkWidget *w,gpointer data){(void)w;picker_load(data,g_get_home_dir());}
static gint path_compare(gconstpointer a,gconstpointer b){return g_utf8_collate(*(char *const*)a,*(char *const*)b);}
static void picker_load(Picker *p,const char *folder){
    char *absolute=g_canonicalize_filename(folder,p->folder?p->folder:NULL);
    GDir *d=g_dir_open(absolute,0,NULL);if(!d){panel_feedback(&p->panel,"No se puede abrir esa carpeta.");g_free(absolute);return;}
    g_free(p->folder);p->folder=absolute;gtk_entry_set_text(GTK_ENTRY(p->location),absolute);panel_feedback(&p->panel,"");
    gtk_container_foreach(GTK_CONTAINER(p->items),child_destroy,NULL);
    GPtrArray *names=g_ptr_array_new_with_free_func(g_free);const char *n;
    while((n=g_dir_read_name(d))!=NULL){if(n[0]!='.')g_ptr_array_add(names,g_strdup(n));}g_dir_close(d);g_ptr_array_sort(names,path_compare);
    for(int folder_first=1;folder_first>=0;folder_first--)for(guint i=0;i<names->len;i++){
        const char *name=g_ptr_array_index(names,i);char *f=g_build_filename(absolute,name,NULL);
        gboolean isdir=g_file_test(f,G_FILE_TEST_IS_DIR);if(isdir!=(gboolean)folder_first){g_free(f);continue;}
        char *display=g_filename_display_name(name);GtkWidget *b=gtk_button_new(),*r=box(GTK_ORIENTATION_HORIZONTAL,9),*t=label(display,NULL);
        cls(b,"list-row");pack(r,glyph(isdir?I_BOOK:I_ATTACH,19),FALSE);gtk_label_set_xalign(GTK_LABEL(t),0);gtk_label_set_ellipsize(GTK_LABEL(t),PANGO_ELLIPSIZE_MIDDLE);pack(r,t,TRUE);gtk_container_add(GTK_CONTAINER(b),r);
        g_object_set_data_full(G_OBJECT(b),"file",f,g_free);g_signal_connect(b,"clicked",G_CALLBACK(isdir?picker_open_folder:picker_select),p);pack(p->items,b,FALSE);g_free(display);
    }
    if(!names->len)pack(p->items,label("Carpeta vacía","muted"),FALSE);g_ptr_array_unref(names);gtk_widget_show_all(p->items);
}
static char *choose(GtkFileChooserAction action,const char *caption,const char *name){
    Picker p={0};p.saving=action==GTK_FILE_CHOOSER_ACTION_SAVE;panel_open(&p.panel,caption);
    GtkWidget *nav=box(GTK_ORIENTATION_HORIZONTAL,6);pack(nav,btn("Inicio",NULL,G_CALLBACK(picker_home),&p),FALSE);pack(nav,btn("Subir",NULL,G_CALLBACK(picker_parent),&p),FALSE);
    p.location=gtk_entry_new();gtk_entry_set_width_chars(GTK_ENTRY(p.location),8);pack(nav,p.location,TRUE);pack(nav,btn("Ir",NULL,G_CALLBACK(picker_go),&p),FALSE);pack(p.panel.body,nav,FALSE);
    g_signal_connect(p.location,"activate",G_CALLBACK(picker_go),&p);
    p.items=scroll_body(p.panel.body);p.name=gtk_entry_new();gtk_entry_set_placeholder_text(GTK_ENTRY(p.name),p.saving?"Nombre de archivo":"Nombre o ruta de archivo");gtk_entry_set_text(GTK_ENTRY(p.name),name?name:"");pack(p.panel.body,p.name,FALSE);g_signal_connect(p.name,"activate",G_CALLBACK(picker_accept),&p);
    pack(p.panel.footer,btn("Cancelar",NULL,G_CALLBACK(panel_back),&p.panel),FALSE);GtkWidget *b=btn(p.saving?"Guardar":"Abrir",NULL,G_CALLBACK(picker_accept),&p);cls(b,"primary");pack(p.panel.footer,b,FALSE);
    picker_load(&p,g_get_home_dir());panel_run(&p.panel);panel_close(&p.panel);g_free(p.folder);return p.result;
}
static void copy(GtkWidget *w,gpointer s){(void)w;gtk_clipboard_set_text(gtk_clipboard_get(GDK_SELECTION_CLIPBOARD),s,-1);note("Copiado");}
static void download(GtkWidget *w,gpointer s){(void)w;char *p=choose(GTK_FILE_CHOOSER_ACTION_SAVE,"Guardar código","nexo-codigo.txt");if(p){if(!g_file_set_contents(p,s,-1,NULL))note("No se pudo guardar.");g_free(p);}}
static GtkWidget *textlabel(const char *s){GtkWidget *w=label(s,"message");gtk_label_set_xalign(GTK_LABEL(w),0);gtk_label_set_line_wrap(GTK_LABEL(w),TRUE);gtk_label_set_line_wrap_mode(GTK_LABEL(w),PANGO_WRAP_WORD_CHAR);gtk_label_set_max_width_chars(GTK_LABEL(w),70);gtk_label_set_selectable(GTK_LABEL(w),TRUE);return w;}
static void codecard(GtkWidget *p,const char *lang,const char *code){
    GtkWidget *c=box(GTK_ORIENTATION_VERTICAL,5),*h=box(GTK_ORIENTATION_HORIZONTAL,5);cls(c,"composer");pack(h,label(*lang?lang:"Código","muted"),TRUE);
    GtkWidget *cp=btn("Copiar",NULL,NULL,NULL),*dl=btn("↓","Descargar código",NULL,NULL);g_object_set_data_full(G_OBJECT(cp),"code",g_strdup(code),g_free);g_object_set_data_full(G_OBJECT(dl),"code",g_strdup(code),g_free);
    g_signal_connect(cp,"clicked",G_CALLBACK(copy),g_object_get_data(G_OBJECT(cp),"code"));g_signal_connect(dl,"clicked",G_CALLBACK(download),g_object_get_data(G_OBJECT(dl),"code"));pack(h,cp,FALSE);pack(h,dl,FALSE);pack(c,h,FALSE);
    GtkWidget *sc=gtk_scrolled_window_new(NULL,NULL),*tv=gtk_text_view_new();gtk_text_view_set_monospace(GTK_TEXT_VIEW(tv),TRUE);gtk_text_view_set_editable(GTK_TEXT_VIEW(tv),FALSE);gtk_text_buffer_set_text(gtk_text_view_get_buffer(GTK_TEXT_VIEW(tv)),code,-1);int lines=1;for(const char *x=code;*x;x++)if(*x=='\n')lines++;gtk_widget_set_size_request(sc,-1,CLAMP(lines*18+20,70,300));gtk_container_add(GTK_CONTAINER(sc),tv);pack(c,sc,FALSE);pack(p,c,FALSE);
}
static void rendertext(GtkWidget *p,const char *s){
    const char fence[]={96,96,96,0};const char *a=s,*b;while((b=strstr(a,fence))){const char *nl=strchr(b+3,'\n');if(!nl)break;const char *e=strstr(nl+1,fence);if(!e)break;if(b>a){char *t=g_strndup(a,b-a);pack(p,textlabel(t),FALSE);g_free(t);}char *lang=g_strndup(b+3,nl-b-3),*code=g_strndup(nl+1,e-nl-1);codecard(p,lang,code);g_free(lang);g_free(code);a=e+3;}if(*a)pack(p,textlabel(a),FALSE);
}
static GdkPixbuf *decode(const char *s,int max){gsize n;guchar *raw=g_base64_decode(s,&n);GdkPixbufLoader *l=gdk_pixbuf_loader_new();GdkPixbuf *p=NULL;if(n<24*1024*1024&&gdk_pixbuf_loader_write(l,raw,n,NULL)&&gdk_pixbuf_loader_close(l,NULL)){GdkPixbuf *v=gdk_pixbuf_loader_get_pixbuf(l);if(v){int w=gdk_pixbuf_get_width(v),h=gdk_pixbuf_get_height(v);double scale=MIN(1.,(double)max/MAX(w,h));p=gdk_pixbuf_scale_simple(v,MAX(1,(int)(w*scale)),MAX(1,(int)(h*scale)),GDK_INTERP_BILINEAR);}}g_object_unref(l);g_free(raw);return p;}
static gboolean picture_draw(GtkWidget *w,cairo_t *cr,gpointer p){
    GdkPixbuf *image=p;GtkAllocation a;gtk_widget_get_allocation(w,&a);int iw=gdk_pixbuf_get_width(image),ih=gdk_pixbuf_get_height(image);double s=MIN(1.,MIN((double)a.width/iw,(double)a.height/ih));if(s<=0)return FALSE;
    cairo_save(cr);cairo_scale(cr,s,s);gdk_cairo_set_source_pixbuf(cr,image,0,0);cairo_paint(cr);cairo_restore(cr);return FALSE;
}
static void picture_size(GtkWidget *w,GtkAllocation *a,gpointer p){
    GdkPixbuf *image=p;int iw=gdk_pixbuf_get_width(image),ih=gdk_pixbuf_get_height(image);
    int height=MAX(1,(int)(ih*MIN(1.,(double)a->width/iw)));int old;gtk_widget_get_size_request(w,NULL,&old);if(height!=old)gtk_widget_set_size_request(w,1,height);
}
static GtkWidget *picture(GdkPixbuf *p){
    GtkWidget *w=gtk_drawing_area_new();gtk_widget_set_size_request(w,1,gdk_pixbuf_get_height(p));g_object_set_data_full(G_OBJECT(w),"image",g_object_ref(p),g_object_unref);
    g_signal_connect(w,"draw",G_CALLBACK(picture_draw),p);g_signal_connect(w,"size-allocate",G_CALLBACK(picture_size),p);return w;
}
static void saveimg(GtkWidget *w,gpointer m){(void)w;char *p=choose(GTK_FILE_CHOOSER_ACTION_SAVE,"Guardar imagen",!strcmp(str(m,"mime"),"image/png")?"nexo.png":!strcmp(str(m,"mime"),"image/webp")?"nexo.webp":"nexo.jpg");if(p){gsize n;guchar *raw=g_base64_decode(str(m,"image"),&n);if(!g_file_set_contents(p,(char*)raw,n,NULL))note("No se pudo guardar.");g_free(raw);g_free(p);}}
static void render(void);
static gboolean confirm(const char *s);
static void edit(GtkWidget *w,gpointer m){(void)w;if(job||!confirm("¿Editar y eliminar las respuestas posteriores?"))return;size_t i;json_t *v;json_array_foreach(msgs(),i,v){if(v==m){set_input(str(m,"text"));while(json_array_size(msgs())>i)json_array_remove(msgs(),i);save();render();break;}}}
static void context_choice(GtkWidget *w,gpointer data){Panel *p=data;panel_finish(p,GPOINTER_TO_INT(g_object_get_data(G_OBJECT(w),"action")));}
static void context_action(Panel *p,Icon i,const char *text,int action){
    GtkWidget *b=tile(i,text,NULL,G_CALLBACK(context_choice),p);g_object_set_data(G_OBJECT(b),"action",GINT_TO_POINTER(action));pack(p->body,b,FALSE);
}
static gboolean context(GtkWidget *w,GdkEventButton *e,gpointer m){
    (void)w;if(e->button!=3||job||active_panel)return FALSE;
    json_incref(m);Panel p;panel_open(&p,!strcmp(str(m,"role"),"user")?"Mensaje":"Respuesta");
    context_action(&p,I_CHAT,"Copiar mensaje",1);
    if(!strcmp(str(m,"role"),"user"))context_action(&p,I_EDIT,"Editar mensaje",2);
    if(*str(m,"image"))context_action(&p,I_DOWN,"Guardar imagen",3);
    int r=panel_run(&p);panel_close(&p);
    if(!closing){if(r==1)copy(NULL,(gpointer)str(m,"text"));if(r==2)edit(NULL,m);if(r==3)saveimg(NULL,m);}
    json_decref(m);return TRUE;
}
static GtkWidget *card(json_t *m,gboolean live){
    gboolean user=!strcmp(str(m,"role"),"user");GtkWidget *ev=gtk_event_box_new(),*c=box(GTK_ORIENTATION_VERTICAL,8);gtk_event_box_set_visible_window(GTK_EVENT_BOX(ev),FALSE);gtk_container_add(GTK_CONTAINER(ev),c);if(user){cls(c,"bubble");gtk_widget_set_halign(ev,GTK_ALIGN_END);gtk_widget_set_margin_start(ev,34);}else{GtkWidget *r=box(GTK_ORIENTATION_HORIZONTAL,8),*mark=box(GTK_ORIENTATION_HORIZONTAL,0),*l=label("NexoAI","assistant");cls(mark,"icon-chip");pack(mark,glyph(I_SPARK,17),FALSE);pack(r,mark,FALSE);pack(r,l,FALSE);pack(c,r,FALSE);}
    if(live){stream_label=textlabel(str(m,"text"));pack(c,stream_label,FALSE);}else rendertext(c,str(m,"text"));
    size_t i;json_t *f;json_array_foreach(json_object_get(m,"files"),i,f){const char *n=json_string_value(f);if(n){char *s=g_strdup_printf("📎 %s",n);pack(c,label(s,"muted"),FALSE);g_free(s);}}
    if(*str(m,"image")){GdkPixbuf *p=decode(str(m,"image"),520);if(p){GtkWidget *im=picture(p);gtk_widget_set_halign(im,GTK_ALIGN_FILL);pack(c,im,FALSE);g_object_unref(p);}GtkWidget *b=btn("Guardar imagen",NULL,G_CALLBACK(saveimg),m);gtk_widget_set_halign(b,GTK_ALIGN_START);pack(c,b,FALSE);}
    if(!live){gtk_widget_add_events(ev,GDK_BUTTON_PRESS_MASK);g_signal_connect(ev,"button-press-event",G_CALLBACK(context),m);}return ev;
}
static void insert(GtkWidget *w,gpointer s){(void)w;set_input(s);}

static gboolean logo_draw(GtkWidget *w,cairo_t *cr,gpointer p){
    (void)p;GtkAllocation a;gtk_widget_get_allocation(w,&a);double z=MIN(a.width,a.height)/108.;
    cairo_translate(cr,(a.width-108*z)/2,(a.height-108*z)/2);cairo_scale(cr,z,z);
    cairo_set_source_rgb(cr,.627,.96,.71);double r=24;cairo_new_sub_path(cr);cairo_arc(cr,84,24,r,-G_PI/2,0);cairo_arc(cr,84,84,r,0,G_PI/2);cairo_arc(cr,24,84,r,G_PI/2,G_PI);cairo_arc(cr,24,24,r,G_PI,3*G_PI/2);cairo_close_path(cr);cairo_fill(cr);
    cairo_set_source_rgb(cr,.063,.141,.11);cairo_move_to(cr,54,16);cairo_curve_to(cr,58,39,68,50,92,54);cairo_curve_to(cr,68,58,58,69,54,92);cairo_curve_to(cr,50,69,39,58,16,54);cairo_curve_to(cr,39,50,50,39,54,16);cairo_fill(cr);return FALSE;
}
static GtkWidget *logo_widget(int size){GtkWidget *v=gtk_drawing_area_new();gtk_widget_set_size_request(v,size,size);gtk_widget_set_halign(v,GTK_ALIGN_CENTER);gtk_widget_set_valign(v,GTK_ALIGN_CENTER);g_signal_connect(v,"draw",G_CALLBACK(logo_draw),NULL);return v;}
static void glow(cairo_t *cr,double x,double y,double radius,double r,double g,double b,double alpha){
    cairo_pattern_t *p=cairo_pattern_create_radial(x,y,0,x,y,radius);cairo_pattern_add_color_stop_rgba(p,0,r,g,b,alpha);cairo_pattern_add_color_stop_rgba(p,1,r,g,b,0);cairo_set_source(cr,p);cairo_rectangle(cr,x-radius,y-radius,2*radius,2*radius);cairo_fill(cr);cairo_pattern_destroy(p);
}
static gboolean backdrop(GtkWidget *w,cairo_t *cr,gpointer unused){
    (void)unused;GtkAllocation a;gtk_widget_get_allocation(w,&a);double width=a.width,height=a.height;
    if(!chat||json_array_size(msgs())||!strcmp(theme,"Claro")||*bg)return FALSE;
    glow(cr,width*.67,height*.26,width*.55,.02,.48,.34,.16);glow(cr,width*.95,height*.78,width*.42,.02,.36,.43,.17);
    cairo_pattern_t *p=cairo_pattern_create_linear(0,0,width,height);cairo_pattern_add_color_stop_rgba(p,0,.14,.9,.55,.22);cairo_pattern_add_color_stop_rgba(p,.40,.05,.50,.35,.015);cairo_pattern_add_color_stop_rgba(p,1,.15,.95,.60,.18);
    cairo_move_to(cr,0,0);cairo_curve_to(cr,width*.19,height*.02,width*.23,height*.40,width*.50,height*.31);cairo_curve_to(cr,width*.76,height*.22,width*.91,height*.06,width,0);cairo_line_to(cr,width,0);cairo_close_path(cr);cairo_set_source(cr,p);cairo_fill(cr);
    cairo_move_to(cr,width*.34,height*.93);cairo_curve_to(cr,width*.65,height*.99,width*.82,height*.62,width,height*.57);cairo_line_to(cr,width,height*.72);cairo_curve_to(cr,width*.83,height*.82,width*.65,height,width*.34,height);cairo_close_path(cr);cairo_set_source(cr,p);cairo_fill(cr);cairo_pattern_destroy(p);
    cairo_set_source_rgba(cr,.35,1,.68,.23);cairo_set_line_width(cr,1.0);cairo_move_to(cr,0,0);cairo_curve_to(cr,width*.19,height*.02,width*.23,height*.40,width*.50,height*.31);cairo_stroke(cr);
    cairo_move_to(cr,width*.34,height*.93);cairo_curve_to(cr,width*.65,height*.99,width*.82,height*.62,width,height*.57);cairo_stroke(cr);return FALSE;
}

static gboolean draw(GtkWidget *w,cairo_t *cr,gpointer p){(void)p;GtkAllocation a;gtk_widget_get_allocation(w,&a);double x=a.width/2.,y=a.height/2.;double scale=MIN(1.48,a.height/132.);cairo_translate(cr,x,y);cairo_scale(cr,scale,scale);cairo_translate(cr,-x,-y);
    glow(cr,x,y,84,.22,.91,.58,.24);cairo_set_source_rgba(cr,.47,.94,.72,.78);cairo_set_line_width(cr,1.3);for(int i=0;i<2;i++){cairo_save(cr);cairo_translate(cr,x,y);cairo_rotate(cr,i?.28:-.23);cairo_scale(cr,115-i*19,43-i*8);cairo_arc(cr,0,0,1,0,2*G_PI);cairo_restore(cr);cairo_stroke(cr);}
    cairo_set_source_rgb(cr,.137,.243,.188);cairo_arc(cr,x,y,43,0,2*G_PI);cairo_fill(cr);cairo_pattern_t *star=cairo_pattern_create_linear(x-30,y-41,x+30,y+41);cairo_pattern_add_color_stop_rgb(star,0,.86,1,.91);cairo_pattern_add_color_stop_rgb(star,1,.20,.92,.55);cairo_set_source(cr,star);cairo_pattern_destroy(star);cairo_move_to(cr,x,y-41);cairo_curve_to(cr,x+6,y-7,x+7,y-6,x+41,y);cairo_curve_to(cr,x+7,y+6,x+6,y+7,x,y+41);cairo_curve_to(cr,x-6,y+7,x-7,y+6,x-41,y);cairo_curve_to(cr,x-7,y-6,x-6,y-7,x,y-41);cairo_fill(cr);cairo_arc(cr,x-102,y-12,5,0,2*G_PI);cairo_fill(cr);cairo_arc(cr,x+89,y+21,4,0,2*G_PI);cairo_fill(cr);return FALSE;}
static void feature_layout(int columns){
    if(!feature_grid||feature_columns==columns)return;
    GList *children=gtk_container_get_children(GTK_CONTAINER(feature_grid));if(!children)return;
    GtkWidget *cards[4]={0};for(GList *l=children;l;l=l->next){GtkWidget *v=l->data;int i=GPOINTER_TO_INT(g_object_get_data(G_OBJECT(v),"feature-index"))-1;if(i>=0&&i<4)cards[i]=g_object_ref(v);}
    for(int i=0;i<4;i++)if(cards[i])gtk_container_remove(GTK_CONTAINER(feature_grid),cards[i]);
    for(int i=0;i<4;i++)if(cards[i]){gtk_grid_attach(GTK_GRID(feature_grid),cards[i],i%columns,i/columns,1,1);g_object_unref(cards[i]);}
    g_list_free(children);feature_columns=columns;gtk_widget_show_all(feature_grid);
}
static void welcome(void){
    static const char *head[]={"¿Qué hacemos <span foreground=\"#77efac\">hoy?</span>","¿Entrenamos <span foreground=\"#77efac\">hoy?</span>","¿Qué aprendemos <span foreground=\"#77efac\">hoy?</span>","¿Qué creamos <span foreground=\"#77efac\">hoy?</span>"};
    static const char *names[4][4]={{"Crear imagen","Programar","Aprender","Explorar ideas"},{"Crear rutina","Técnica","Plan semanal","Recuperación"},{"Comprender","Ejercicios","Preparar prueba","Resumir"},{"Escribir código","Depurar","Optimizar","Diseñar"}};
    static const char *details[4][4]={{"Generá imágenes con IA","Escribí, mejorá y explicá código","Explicá temas, resumí y estudiá","Inspirate, planificá y resolvé dudas"},{"Entrená a tu ritmo","Mejorá tus movimientos","Organizá tus entrenamientos","Descansá y recuperate"},{"Entendé conceptos","Practicá paso a paso","Repasá antes de una prueba","Sintetizá tus materiales"},{"Creá software","Encontrá y corregí errores","Mejorá el rendimiento","Pensá la arquitectura"}};
    static const Icon icons[4][4]={{I_IMAGE,I_CODE,I_BOOK,I_BULB},{I_FIT,I_BOLT,I_BOOK,I_SPARK},{I_BOOK,I_EDIT,I_BULB,I_CHAT},{I_CODE,I_RETRY,I_BOLT,I_BULB}};
    static const char *prompts[4][4]={{"Generá una imagen de ","Ayudame a escribir código para ","Explicame de forma sencilla ","Ayudame a explorar ideas sobre "},{"Creá una rutina para ","Ayudame a mejorar mi técnica en ","Planificá mi semana de ","Dame recomendaciones de recuperación para "},{"Ayudame a comprender ","Explicame paso a paso ","Ayudame a preparar una prueba de ","Resumí este material: "},{"Ayudame a escribir código para ","Ayudame a depurar ","Revisá y optimizá ","Ayudame a diseñar "}};
    static const char *colors[]={"feature-green","feature-purple","feature-blue","feature-gold"};
    GtkWidget *v=box(GTK_ORIENTATION_VERTICAL,13),*a=gtk_drawing_area_new();welcome_art=a;g_object_add_weak_pointer(G_OBJECT(a),(gpointer*)&welcome_art);gtk_widget_set_valign(v,GTK_ALIGN_CENTER);gtk_widget_set_margin_top(v,8);gtk_widget_set_margin_bottom(v,20);gtk_widget_set_size_request(a,-1,172);g_signal_connect(a,"draw",G_CALLBACK(draw),NULL);pack(v,a,FALSE);
    hero_brand=label("","hero-brand");g_object_add_weak_pointer(G_OBJECT(hero_brand),(gpointer*)&hero_brand);gtk_label_set_markup(GTK_LABEL(hero_brand),"Nexo<span foreground=\"#77efac\">AI</span>");pack(v,hero_brand,FALSE);
    hero_tag=label("T U  A S I S T E N T E  I N T E L I G E N T E","hero-tag");g_object_add_weak_pointer(G_OBJECT(hero_tag),(gpointer*)&hero_tag);pack(v,hero_tag,FALSE);
    hero_title=label("","desktop-hero");g_object_add_weak_pointer(G_OBJECT(hero_title),(gpointer*)&hero_title);gtk_label_set_markup(GTK_LABEL(hero_title),head[mode]);gtk_label_set_line_wrap(GTK_LABEL(hero_title),TRUE);gtk_label_set_justify(GTK_LABEL(hero_title),GTK_JUSTIFY_CENTER);gtk_widget_set_margin_top(hero_title,12);gtk_widget_set_margin_bottom(hero_title,12);pack(v,hero_title,FALSE);
    feature_grid=gtk_grid_new();g_object_add_weak_pointer(G_OBJECT(feature_grid),(gpointer*)&feature_grid);gtk_grid_set_column_spacing(GTK_GRID(feature_grid),12);gtk_grid_set_row_spacing(GTK_GRID(feature_grid),12);gtk_grid_set_column_homogeneous(GTK_GRID(feature_grid),TRUE);feature_columns=2;
    for(int i=0;i<4;i++){GtkWidget *b=tile(icons[mode][i],names[mode][i],details[mode][i],G_CALLBACK(insert),(gpointer)prompts[mode][i]);cls(b,"feature");cls(b,colors[i]);gtk_widget_set_hexpand(b,TRUE);g_object_set_data(G_OBJECT(b),"feature-index",GINT_TO_POINTER(i+1));gtk_grid_attach(GTK_GRID(feature_grid),b,i%2,i/2,1,1);}
    pack(v,feature_grid,FALSE);pack(list,v,TRUE);
}
static void render(void){gboolean at_end=follow_scroll;GtkAdjustment *adj=gtk_scrolled_window_get_vadjustment(GTK_SCROLLED_WINDOW(scroll));restore_top=gtk_adjustment_get_value(adj);if(placeholder){static const char *h[]={"Preguntame lo que quieras…","¿Qué querés entrenar hoy?","Escribí tu consigna…","¿Qué vamos a programar?"};gtk_label_set_text(GTK_LABEL(placeholder),h[mode]);}gtk_container_foreach(GTK_CONTAINER(list),child_destroy,NULL);stream_label=NULL;gtk_label_set_text(GTK_LABEL(title),str(chat,"title"));if(!json_array_size(msgs()))welcome();else{size_t i;json_t *m;json_array_foreach(msgs(),i,m)pack(list,card(m,job&&i==json_array_size(msgs())-1),FALSE);}gtk_widget_show_all(list);refresh_sidebar();update_layout();if(main_area)gtk_widget_queue_draw(main_area);gtk_widget_set_visible(title,json_array_size(msgs())>0);if(at_end)g_idle_add(endscroll,NULL);else g_idle_add(restore_scroll,NULL);}
static void attach_status(void){size_t n=json_array_size(files);char *s=g_strdup_printf("%zu adjunto(s) · quitar",n);gtk_button_set_label(GTK_BUTTON(attached),s);g_free(s);gtk_widget_set_visible(attached,n>0);}
static void clearfiles(GtkWidget *w,gpointer p){(void)w;(void)p;if(!job){json_array_clear(files);attach_status();}}
static void fresh(GtkWidget *w,gpointer p){(void)w;(void)p;if(job||active_panel)return;char *id=g_uuid_string_random();follow_scroll=TRUE;chat=json_pack("{s:s,s:s,s:[]}","id",id,"title","Nuevo chat","messages");g_free(id);json_array_insert_new(chats,0,chat);clearfiles(NULL,NULL);set_input("");save();render();}
static void selectchat(GtkWidget *w,gpointer c){follow_scroll=TRUE;chat=c;clearfiles(NULL,NULL);set_input("");save();render();panel_finish(g_object_get_data(G_OBJECT(w),"panel"),1);}
static void exportchat(GtkWidget *w,gpointer p){(void)w;(void)p;char *f=choose(GTK_FILE_CHOOSER_ACTION_SAVE,"Exportar conversación","Nexo.md");if(f){GString *s=g_string_new(NULL);size_t i;json_t *m;json_array_foreach(msgs(),i,m)g_string_append_printf(s,"## %s\n%s\n\n",!strcmp(str(m,"role"),"user")?"Vos":"NexoAI",str(m,"text"));if(!g_file_set_contents(f,s->str,s->len,NULL))note("No se pudo exportar.");g_string_free(s,TRUE);g_free(f);}}
static void history(GtkWidget *w,gpointer unused){
    (void)w;(void)unused;if(job||active_panel)return;Panel p;panel_open(&p,"Historial");
    GtkWidget *v=scroll_body(p.body);size_t i;json_t *c;json_array_foreach(chats,i,c){
        GtkWidget *b=gtk_button_new(),*r=box(GTK_ORIENTATION_HORIZONTAL,10),*t=label(str(c,"title"),NULL);
        cls(b,"list-row");if(c==chat)cls(b,"selected");pack(r,glyph(I_CHAT,21),FALSE);gtk_label_set_xalign(GTK_LABEL(t),0);gtk_label_set_ellipsize(GTK_LABEL(t),PANGO_ELLIPSIZE_END);pack(r,t,TRUE);gtk_container_add(GTK_CONTAINER(b),r);
        g_signal_connect(b,"clicked",G_CALLBACK(selectchat),c);g_object_set_data(G_OBJECT(b),"panel",&p);pack(v,b,FALSE);
    }pack(p.footer,btn("Exportar conversación",NULL,G_CALLBACK(exportchat),NULL),FALSE);panel_run(&p);panel_close(&p);
}
static void attach(GtkWidget *w,gpointer p){(void)w;(void)p;if(job)return;char *f=choose(GTK_FILE_CHOOSER_ACTION_OPEN,"Adjuntar archivo",NULL);if(!f)return;GStatBuf st;gsize total=0;size_t i;json_t *a;json_array_foreach(files,i,a)total+=json_integer_value(json_object_get(a,"size"));
    if(g_stat(f,&st)||st.st_size<0||st.st_size>12*1024*1024||total+(gsize)st.st_size>12*1024*1024||json_array_size(files)>=8){note("Máximo 8 archivos y 12 MiB.");g_free(f);return;}
    char *raw=NULL;gsize n;if(!g_file_get_contents(f,&raw,&n,NULL)){note("No se pudo leer el archivo.");g_free(f);return;}const char *mime=image_mime((guchar*)raw,n);if(!mime&&n>=5&&!memcmp(raw,"%PDF-",5))mime="application/pdf";char *name=g_path_get_basename(f);json_t *part=NULL;
    if(mime){char *s=g_base64_encode((guchar*)raw,n);part=json_pack("{s:{s:s,s:s}}","inlineData","mimeType",mime,"data",s);g_free(s);}else if(g_utf8_validate(raw,n,NULL)&&!memchr(raw,0,n)){char *s=g_strdup_printf("Archivo %s:\n%s",name,raw);part=json_pack("{s:s}","text",s);g_free(s);}
    if(part){json_array_append_new(files,json_pack("{s:s,s:I,s:o}","name",name,"size",(json_int_t)n,"part",part));attach_status();}else note("Formato no compatible.");g_free(name);g_free(raw);g_free(f);
}
typedef struct{GtkWidget *g,*c,*a;} Fields;
static void import(GtkWidget *w,gpointer p){(void)w;Fields *f=p;char *path_=choose(GTK_FILE_CHOOSER_ACTION_OPEN,"Importar APIs (.txt)",NULL);if(!path_)return;char *s=NULL;gsize n;GStatBuf st;Keys v={0};if(!g_stat(path_,&st)&&st.st_size<=16384&&g_file_get_contents(path_,&s,&n,NULL)&&!memchr(s,0,n)&&keys_parse(s,&v)){gtk_entry_set_text(GTK_ENTRY(f->g),v.gemini);gtk_entry_set_text(GTK_ENTRY(f->c),v.cloud);gtk_entry_set_text(GTK_ENTRY(f->a),v.account);}else{if(active_panel)panel_feedback(active_panel,"Formato TXT inválido o incompleto.");}keys_clear(&v);g_free(s);g_free(path_);}
static GtkWidget *field(GtkWidget *p,const char *n,const char *s,gboolean secret){GtkWidget *l=label(n,"muted");gtk_label_set_xalign(GTK_LABEL(l),0);pack(p,l,FALSE);GtkWidget *e=gtk_entry_new();gtk_entry_set_text(GTK_ENTRY(e),s?s:"");gtk_entry_set_visibility(GTK_ENTRY(e),!secret);pack(p,e,FALSE);return e;}
typedef struct {char **values;int count,active;} Selector;
static void selector_free(gpointer data){Selector *s=data;g_strfreev(s->values);g_free(s);}
static void select_option(GtkWidget *w,gpointer data){Panel *p=data;panel_finish(p,GPOINTER_TO_INT(g_object_get_data(G_OBJECT(w),"index"))+1);}
static void select_menu(GtkWidget *w,gpointer data){
    Selector *s=data;Panel p;panel_open(&p,g_object_get_data(G_OBJECT(w),"caption"));GtkWidget *v=scroll_body(p.body);
    for(int i=0;i<s->count;i++){
        GtkWidget *b=btn(s->values[i],NULL,G_CALLBACK(select_option),&p);cls(b,"list-row");if(i==s->active)cls(b,"selected");g_object_set_data(G_OBJECT(b),"index",GINT_TO_POINTER(i));pack(v,b,FALSE);
    }
    int r=panel_run(&p);if(r>0&&!closing){s->active=r-1;gtk_button_set_label(GTK_BUTTON(w),s->values[s->active]);}panel_close(&p);
}
static GtkWidget *combo(GtkWidget *p,const char *n,const char **v,int count,int selected){
    GtkWidget *l=label(n,"muted");gtk_label_set_xalign(GTK_LABEL(l),0);pack(p,l,FALSE);Selector *s=g_new0(Selector,1);s->count=count;s->active=bound(selected,count);s->values=g_new0(char*,count+1);for(int i=0;i<count;i++)s->values[i]=g_strdup(v[i]);
    GtkWidget *b=btn(s->values[s->active],n,G_CALLBACK(select_menu),s);cls(b,"selector");g_object_set_data_full(G_OBJECT(b),"selection",s,selector_free);g_object_set_data_full(G_OBJECT(b),"caption",g_strdup(n),g_free);pack(p,b,FALSE);return b;
}
static GtkWidget *page(GtkWidget *b,const char *n){GtkWidget *sc=gtk_scrolled_window_new(NULL,NULL),*p=box(GTK_ORIENTATION_VERTICAL,8);gtk_container_set_border_width(GTK_CONTAINER(p),12);gtk_scrolled_window_set_policy(GTK_SCROLLED_WINDOW(sc),GTK_POLICY_NEVER,GTK_POLICY_AUTOMATIC);gtk_container_add(GTK_CONTAINER(sc),p);GtkWidget *tab=box(GTK_ORIENTATION_VERTICAL,5);int k=gtk_notebook_get_n_pages(GTK_NOTEBOOK(b));Icon icons[]={I_SPARK,I_LOCK,I_CHAT,I_PALETTE};pack(tab,glyph(icons[bound(k,4)],19),FALSE);pack(tab,label(n,"tab-title"),FALSE);gtk_notebook_append_page(GTK_NOTEBOOK(b),sc,tab);return p;}
static int selected(GtkWidget *w,int n){Selector *s=g_object_get_data(G_OBJECT(w),"selection");return bound(s?s->active:0,n);}
static const char *val(GtkWidget *w){return gtk_entry_get_text(GTK_ENTRY(w));}
static void settings(GtkWidget *w,gpointer p){(void)w;(void)p;if(job||active_panel)return;
    Panel screen;panel_open(&screen,"Configuración");GtkWidget *b=gtk_notebook_new();gtk_notebook_set_scrollable(GTK_NOTEBOOK(b),TRUE);pack(screen.body,b,TRUE);panel_actions(&screen,"Guardar");
    const char *outputs[]={"Automática","Texto","Imagen"},*efforts[]={"Mínimo","Bajo","Medio","Máximo"},*sizes[]={"Cuadrada 1024×1024","Horizontal 1344×768","Vertical 768×1344","Compacta 512×512"};
    GtkWidget *a=page(b,"Asistente"),*m=field(a,"Modelo de texto",model,FALSE),*pr=combo(a,"Proveedor visual",providers,2,provider),*cf=combo(a,"Modelo Cloudflare",cfmodels,4,indexof(cfmodel,cfmodels,4)),*im=field(a,"Modelo Gemini Image",imodel,FALSE),*ou=combo(a,"Respuesta",outputs,3,output),*md=combo(a,"Modo",modes,4,mode),*ef=combo(a,"Razonamiento",efforts,4,effort),*as=combo(a,"Formato",sizes,4,aspect);
    GtkWidget *c=page(b,"Conexión");Fields k={field(c,"API Gemini",keys.gemini,TRUE),field(c,"Token Cloudflare",keys.cloud,TRUE),field(c,"Account ID Cloudflare",keys.account,FALSE)};pack(c,btn("Importar APIs (.txt)",NULL,G_CALLBACK(import),&k),FALSE);pack(c,textlabel("Las claves permanecen en memoria durante esta sesión. No se guardan ni se exportan."),FALSE);
    GtkWidget *pe=page(b,"Personalidad");pack(pe,textlabel(persona),FALSE);GtkWidget *cu=field(pe,"Preferencias personales",custom,FALSE);
    GtkWidget *ap=page(b,"Apariencia"),*th=combo(ap,"Tema",themes,3,indexof(theme,themes,3)),*fo=combo(ap,"Tipografía",fonts,3,indexof(font,fonts,3)),*back=field(ap,"Fondo hexadecimal (opcional)",bg,FALSE),*sz=gtk_spin_button_new_with_range(12,28,1);gtk_spin_button_set_value(GTK_SPIN_BUTTON(sz),fontsize);pack(ap,label("Tamaño de texto","muted"),FALSE);pack(ap,sz,FALSE);pack(ap,label("✦ Vista previa de NexoAI","assistant"),FALSE);
    while(panel_run(&screen)==1&&!closing){if(!model_valid(val(m))||!model_valid(val(im))){panel_feedback(&screen,"Nombre de modelo inválido.");continue;}else{rep(&model,val(m));rep(&imodel,val(im));provider=selected(pr,2);rep(&cfmodel,cfmodels[selected(cf,4)]);output=selected(ou,3);mode=selected(md,4);effort=selected(ef,4);aspect=selected(as,4);rep(&keys.gemini,val(k.g));rep(&keys.cloud,val(k.c));rep(&keys.account,val(k.a));rep(&custom,val(cu));rep(&theme,themes[selected(th,3)]);rep(&font,fonts[selected(fo,3)]);rep(&bg,val(back));fontsize=gtk_spin_button_get_value_as_int(GTK_SPIN_BUTTON(sz));appearance();save();render();note("");break;}}panel_close(&screen);
}
static gboolean safe(const char *s){return s&&*s&&strlen(s)<=1024&&strspn(s,"abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789_.~-")==strlen(s);}
static gboolean image_ready(void){return provider?safe(keys.gemini)&&model_valid(imodel):safe(keys.cloud)&&keys.account&&strlen(keys.account)==32&&strspn(keys.account,"abcdefABCDEF0123456789")==32;}
static gboolean confirm(const char *s){Panel p;panel_open(&p,"Confirmación");GtkWidget *t=textlabel(s);gtk_widget_set_valign(t,GTK_ALIGN_CENTER);pack(p.body,t,TRUE);panel_actions(&p,"Confirmar");int r=panel_run(&p);panel_close(&p);return r==1&&!closing;}
static void start(Job *j);
static gboolean visual(const char *prompt,gboolean previous,const char *caption){
    if(!image_ready()){note("Configurá el proveedor visual.");return FALSE;}if(!prompt||!*prompt||g_utf8_strlen(prompt,-1)>2048){note("La descripción debe tener hasta 2048 caracteres.");return FALSE;}if(!confirm("¿Generar imagen? Consume cuota del proveedor seleccionado.")){note("Generación cancelada.");return FALSE;}
    json_t *refs=json_array();if(previous){size_t n=json_array_size(msgs());for(size_t i=n>2?n-2:0;i>0;i--){json_t *m=json_array_get(msgs(),i-1);if(*str(m,"image")){json_array_append_new(refs,json_pack("{s:s,s:s}","data",str(m,"image"),"mimeType",str(m,"mime")));break;}}if(!json_array_size(refs)){json_decref(refs);note("No hay imagen anterior.");return FALSE;}}
    size_t i;json_t *a;json_array_foreach(files,i,a){json_t *v=json_object_get(json_object_get(a,"part"),"inlineData");if(g_str_has_prefix(str(v,"mimeType"),"image/"))json_array_append(refs,v);}
    if(json_array_size(refs)>4){json_decref(refs);note("Máximo cuatro referencias.");return FALSE;}
    Job *j=job_new();j->cloud=!provider;j->key=g_strdup(j->cloud?keys.cloud:keys.gemini);j->ca=g_strdup(ca);
    if(j->cloud){const char *name=cfmodels[indexof(cfmodel,cfmodels,4)];j->url=g_strdup_printf("https://api.cloudflare.com/client/v4/accounts/%s/ai/run/@cf/black-forest-labs/%s",keys.account,name);
        if(!strcmp(name,"flux-1-schnell")){if(json_array_size(refs)){job_free(j);json_decref(refs);note("Schnell no admite referencias.");return FALSE;}j->payload=json_pack("{s:s,s:i}","prompt",prompt,"steps",4);}
        else{int widths[]={1024,1344,768,512},heights[]={1024,768,1344,512};j->payload=json_pack("{s:s,s:i,s:i}","prompt",prompt,"width",widths[aspect],"height",heights[aspect]);if(!strcmp(name,"flux-2-dev"))json_object_set_new(j->payload,"steps",json_integer(28));
            json_array_foreach(refs,i,a){GdkPixbuf *p=decode(str(a,"data"),480);char *raw=NULL;gsize n;if(!p||!gdk_pixbuf_save_to_buffer(p,&raw,&n,"jpeg",NULL,"quality","90",NULL)){if(p)g_object_unref(p);job_free(j);json_decref(refs);note("Referencia inválida.");return FALSE;}g_object_unref(p);char *s=g_base64_encode((guchar*)raw,n),*k=g_strdup_printf("input_image_%zu",i);json_object_set_new(j->payload,k,json_string(s));g_free(k);g_free(s);g_free(raw);}}
    }else{j->url=g_strdup_printf("https://generativelanguage.googleapis.com/v1beta/models/%s:generateContent",imodel);json_t *parts=json_pack("[{s:s}]","text",prompt);json_array_foreach(refs,i,a)json_array_append_new(parts,json_pack("{s:O}","inlineData",a));j->payload=json_pack("{s:[{s:s,s:o}],s:{s:[s,s]}}","contents","role","user","parts",parts,"generationConfig","responseModalities","TEXT","IMAGE");}
    json_decref(refs);rep(&visual_prompt,prompt);rep(&visual_caption,caption);start(j);return TRUE;
}
static gboolean poll(gpointer p){(void)p;if(!job)return G_SOURCE_REMOVE;g_mutex_lock(&job->lock);char *s=g_strdup(job->text->str);g_mutex_unlock(&job->lock);if(stream_label&&g_strcmp0(gtk_label_get_text(GTK_LABEL(stream_label)),s)){gtk_label_set_text(GTK_LABEL(stream_label),s);if(follow_scroll)g_idle_add(endscroll,NULL);}g_free(s);if(!g_atomic_int_get(&job->done))return G_SOURCE_CONTINUE;
    g_thread_join(worker);worker=NULL;Job *j=job;job=NULL;timer=0;json_t *m=json_array_get(msgs(),json_array_size(msgs())-1);
    if(!j->error&&j->prompt){char *prompt=g_strdup(j->prompt),*caption=g_strdup(j->caption);gboolean previous=j->previous;json_object_set_new(m,"text",json_string(j->text->str));job_free(j);gboolean started=visual(prompt,previous,caption);g_free(prompt);g_free(caption);if(started)return G_SOURCE_REMOVE;if(!*str(m,"text"))json_object_set_new(m,"text",json_string("No se generó una imagen."));}
    else{if(j->image_data&&!j->error){json_object_set_new(m,"image",json_string(j->image_data));json_object_set_new(m,"mime",json_string(j->image_mime));char *t=g_strdup_printf("%s\nDescripción: %s",visual_caption&&*visual_caption?visual_caption:"Imagen generada.",visual_prompt?visual_prompt:"");json_object_set_new(m,"text",json_string(t));g_free(t);}else if(j->text->len)json_object_set_new(m,"text",json_string(j->text->str));else json_object_set_new(m,"text",json_string(j->error?"Respuesta no completada.":"Sin respuesta."));note(j->error?j->error:"");job_free(j);}
    clearfiles(NULL,NULL);set_icon(send_button,I_SEND,"Enviar");gtk_spinner_stop(GTK_SPINNER(spinner));gtk_widget_hide(spinner);save();render();return G_SOURCE_REMOVE;
}
static void start(Job *j){follow_scroll=TRUE;job=j;worker=g_thread_new("nexo-api",job_run,j);set_icon(send_button,I_STOP,"Detener");gtk_widget_show(spinner);gtk_spinner_start(GTK_SPINNER(spinner));note(j->stream?"Pensando…":"Generando imagen…");render();timer=g_timeout_add(100,poll,NULL);}
static void submit(GtkWidget *w,gpointer p){(void)w;(void)p;if(job){g_atomic_int_set(&job->cancel,1);note("Deteniendo…");return;}char *s=get_input();g_strstrip(s);if(!*s&&!json_array_size(files)){g_free(s);return;}
    if(output!=2&&(!safe(keys.gemini)||!model_valid(model))){note("Configurá la API Gemini.");g_free(s);return;}if(output==2&&!image_ready()){note("Configurá el proveedor visual.");g_free(s);return;}
    json_t *names=json_array();size_t i;json_t *a;json_array_foreach(files,i,a)json_array_append_new(names,json_string(str(a,"name")));json_array_append_new(msgs(),json_pack("{s:s,s:s,s:o}","role","user","text",*s?s:"Analizá los adjuntos.","files",names));json_array_append_new(msgs(),json_pack("{s:s,s:s}","role","model","text",""));
    if(json_array_size(msgs())==2){const char *t=*s?s:"Adjuntos";char *name=g_utf8_substring(t,0,MIN(g_utf8_strlen(t,-1),45));json_object_set_new(chat,"title",json_string(name));g_free(name);}
    if(output==2){if(!visual(s,FALSE,"")){json_array_remove(msgs(),json_array_size(msgs())-1);json_array_remove(msgs(),json_array_size(msgs())-1);g_free(s);return;}set_input("");g_free(s);return;}
    Job *j=job_new();j->stream=TRUE;j->allow_image=output==0;j->key=g_strdup(keys.gemini);j->ca=g_strdup(ca);j->url=g_strdup_printf("https://generativelanguage.googleapis.com/v1beta/models/%s:streamGenerateContent?alt=sse",model);
    json_t *contents=json_array(),*m;json_array_foreach(msgs(),i,m){if(i==json_array_size(msgs())-1)break;json_t *parts=json_pack("[{s:s}]","text",str(m,"text"));if(i==json_array_size(msgs())-2){size_t k;json_t *v;json_array_foreach(files,k,v)json_array_append(parts,json_object_get(v,"part"));}json_array_append_new(contents,json_pack("{s:s,s:o}","role",str(m,"role"),"parts",parts));}
    char *sys=g_strdup_printf("%s\nMODO: %s\n%s\nPREFERENCIAS: %s",persona,modes[mode],instructions[mode],custom);j->payload=json_pack("{s:o,s:{s:[{s:s}]}}","contents",contents,"systemInstruction","parts","text",sys);g_free(sys);
    if(j->allow_image){json_t *tools=json_loads("[{\"functionDeclarations\":[{\"name\":\"create_image\",\"description\":\"Genera o edita una imagen real mediante el proveedor visual elegido.\",\"parameters\":{\"type\":\"OBJECT\",\"properties\":{\"prompt\":{\"type\":\"STRING\"},\"use_previous_image\":{\"type\":\"BOOLEAN\"},\"caption\":{\"type\":\"STRING\"}},\"required\":[\"prompt\",\"use_previous_image\",\"caption\"]}}]}]",0,NULL);json_object_set_new(j->payload,"tools",tools);}
    if(g_str_has_prefix(model,"gemini-3.")||g_str_has_prefix(model,"gemini-4-")){const char *levels[]={"MINIMAL","LOW","MEDIUM","HIGH"};int l=effort;if((strstr(model,"pro")||g_str_has_prefix(model,"gemini-4-"))&&!l)l=1;json_object_set_new(j->payload,"generationConfig",json_pack("{s:{s:s}}","thinkingConfig","thinkingLevel",levels[l]));}
    set_input("");g_free(s);start(j);
}
static gboolean enter(GtkWidget *w,GdkEventKey *e,gpointer p){(void)w;(void)p;if((e->keyval==GDK_KEY_Return||e->keyval==GDK_KEY_KP_Enter)&&!(e->state&GDK_SHIFT_MASK)){submit(NULL,NULL);return TRUE;}return FALSE;}

static void sidebar_chat(GtkWidget *w,gpointer c){(void)w;if(job||active_panel)return;follow_scroll=TRUE;chat=c;clearfiles(NULL,NULL);set_input("");save();render();}
static GtkWidget *navrow(Icon icon,const char *name,GCallback cb,gpointer data){
    GtkWidget *b=gtk_button_new(),*r=box(GTK_ORIENTATION_HORIZONTAL,11),*t=label(name,NULL);
    cls(b,"nav-row");pack(r,glyph(icon,20),FALSE);gtk_label_set_xalign(GTK_LABEL(t),0);gtk_label_set_ellipsize(GTK_LABEL(t),PANGO_ELLIPSIZE_END);pack(r,t,TRUE);gtk_container_add(GTK_CONTAINER(b),r);
    atk_object_set_name(gtk_widget_get_accessible(b),name);if(cb)g_signal_connect(b,"clicked",cb,data);return b;
}
static void refresh_sidebar(void){
    if(!recent||!chats)return;gtk_container_foreach(GTK_CONTAINER(recent),child_destroy,NULL);
    const char *query=gtk_entry_get_text(GTK_ENTRY(search_entry));char *needle=g_utf8_casefold(query,-1);size_t i;json_t *c;int count=0;
    json_array_foreach(chats,i,c){const char *name=str(c,"title");char *fold=g_utf8_casefold(name,-1);gboolean match=!needle[0]||strstr(fold,needle)!=NULL;g_free(fold);if(!match)continue;
        GtkWidget *b=navrow(I_CHAT,name,G_CALLBACK(sidebar_chat),c);cls(b,"recent-chat");if(c==chat)cls(b,"current-chat");gtk_widget_set_sensitive(b,!job);pack(recent,b,FALSE);count++;}
    if(!count){GtkWidget *l=label(*needle?"Sin coincidencias":"Todavía no hay chats","muted");gtk_label_set_xalign(GTK_LABEL(l),0);pack(recent,l,FALSE);}g_free(needle);
    gtk_widget_show_all(recent);if(side_state)gtk_label_set_text(GTK_LABEL(side_state),keys.gemini&&*keys.gemini?"API configurada · historial local":"Historial local");
}
static void search_changed(GtkEditable *w,gpointer p){(void)w;(void)p;refresh_sidebar();}
static void show_chat(GtkWidget *w,gpointer p){(void)w;(void)p;if(active_panel||job)return;gtk_widget_grab_focus(input);}
static void explore(GtkWidget *w,gpointer unused){
    (void)w;(void)unused;if(job||active_panel)return;Panel p;panel_open(&p,"Explorar");
    static const char *names[]={"Crear imagen","Programar","Aprender","Explorar ideas"};
    static const char *prompts[]={"Generá una imagen de ","Ayudame a escribir código para ","Explicame de forma sencilla ","Ayudame a explorar ideas sobre "};
    Icon icons[]={I_IMAGE,I_CODE,I_BOOK,I_BULB};GtkWidget *v=scroll_body(p.body);
    for(int i=0;i<4;i++){GtkWidget *b=tile(icons[i],names[i],NULL,G_CALLBACK(context_choice),&p);g_object_set_data(G_OBJECT(b),"action",GINT_TO_POINTER(i+1));pack(v,b,FALSE);}
    int result=panel_run(&p);panel_close(&p);if(result>0&&!closing)set_input(prompts[result-1]);
}
static void tools_screen(GtkWidget *w,gpointer unused){
    (void)w;(void)unused;if(job||active_panel)return;Panel p;panel_open(&p,"Herramientas");
    context_action(&p,I_ATTACH,"Adjuntar archivo",1);context_action(&p,I_DOWN,"Exportar conversación",2);context_action(&p,I_GEAR,"Configurar asistente",3);
    int result=panel_run(&p);panel_close(&p);if(closing)return;if(result==1)attach(NULL,NULL);if(result==2)exportchat(NULL,NULL);if(result==3)settings(NULL,NULL);
}
static void toggle_sidebar(GtkWidget *w,gpointer unused){
    (void)w;(void)unused;if(active_panel||job)return;
    if(!wide_layout){history(NULL,NULL);return;}sidebar_hidden=!sidebar_hidden;update_layout();
}
static void find_chat(GtkWidget *w,gpointer unused){(void)w;(void)unused;if(active_panel||job)return;if(!wide_layout){history(NULL,NULL);return;}sidebar_hidden=FALSE;update_layout();gtk_widget_grab_focus(search_entry);}
static GtkWidget *make_sidebar(void){
    GtkWidget *s=box(GTK_ORIENTATION_VERTICAL,9);cls(s,"desktop-sidebar");gtk_widget_set_size_request(s,274,-1);
    GtkWidget *brand=box(GTK_ORIENTATION_HORIZONTAL,12),*words=box(GTK_ORIENTATION_VERTICAL,3),*name=label("","sidebar-brand");
    gtk_label_set_markup(GTK_LABEL(name),"Nexo<span foreground=\"#77efac\">AI</span>");gtk_label_set_xalign(GTK_LABEL(name),0);pack(words,name,FALSE);
    GtkWidget *tag=label("Tu asistente inteligente","sidebar-tag");gtk_label_set_xalign(GTK_LABEL(tag),0);pack(words,tag,FALSE);pack(brand,logo_widget(49),FALSE);pack(brand,words,TRUE);gtk_widget_set_margin_bottom(brand,12);pack(s,brand,FALSE);
    GtkWidget *new=navrow(I_PLUS,"Nuevo chat",G_CALLBACK(fresh),NULL);cls(new,"new-chat");pack(s,new,FALSE);
    GtkWidget *ch=navrow(I_CHAT,"Chats",G_CALLBACK(show_chat),NULL);cls(ch,"nav-selected");pack(s,ch,FALSE);
    pack(s,navrow(I_BULB,"Explorar",G_CALLBACK(explore),NULL),FALSE);pack(s,navrow(I_CODE,"Herramientas",G_CALLBACK(tools_screen),NULL),FALSE);pack(s,navrow(I_GEAR,"Ajustes",G_CALLBACK(settings),NULL),FALSE);
    GtkWidget *divider=gtk_separator_new(GTK_ORIENTATION_HORIZONTAL);gtk_widget_set_margin_top(divider,9);gtk_widget_set_margin_bottom(divider,6);pack(s,divider,FALSE);
    GtkWidget *caption=label("CHATS RECIENTES","sidebar-caption");gtk_label_set_xalign(GTK_LABEL(caption),0);pack(s,caption,FALSE);
    search_entry=gtk_search_entry_new();gtk_entry_set_placeholder_text(GTK_ENTRY(search_entry),"Buscar chats");gtk_entry_set_width_chars(GTK_ENTRY(search_entry),10);g_signal_connect(search_entry,"changed",G_CALLBACK(search_changed),NULL);pack(s,search_entry,FALSE);
    GtkWidget *sc=gtk_scrolled_window_new(NULL,NULL);gtk_scrolled_window_set_policy(GTK_SCROLLED_WINDOW(sc),GTK_POLICY_NEVER,GTK_POLICY_AUTOMATIC);recent=box(GTK_ORIENTATION_VERTICAL,4);gtk_container_add(GTK_CONTAINER(sc),recent);pack(s,sc,TRUE);
    pack(s,gtk_separator_new(GTK_ORIENTATION_HORIZONTAL),FALSE);GtkWidget *foot=box(GTK_ORIENTATION_HORIZONTAL,8);pack(foot,glyph(I_LOCK,18),FALSE);side_state=label("Historial local","muted");gtk_label_set_xalign(GTK_LABEL(side_state),0);gtk_label_set_ellipsize(GTK_LABEL(side_state),PANGO_ELLIPSIZE_END);pack(foot,side_state,TRUE);pack(foot,iconbtn(I_GEAR,"Configuración",G_CALLBACK(settings),NULL),FALSE);pack(s,foot,FALSE);return s;
}
static void update_layout(void){
    if(!win||!root||!shell)return;GtkAllocation a,inner;gtk_widget_get_allocation(win,&a);gtk_widget_get_allocation(shell,&inner);
    wide_layout=a.width>=880;gboolean show=wide_layout&&!sidebar_hidden;
    if(sidebar)gtk_widget_set_visible(sidebar,show);if(header_brand)gtk_widget_set_visible(header_brand,!show);if(search_action)gtk_widget_set_visible(search_action,a.width>=540);
    int width=MAX(360,a.width-(show?274:0)),margin=CLAMP((width-1160)/2,18,72);
    if(width<550)margin=12;
    if(gtk_widget_get_margin_start(root)!=margin){gtk_widget_set_margin_start(root,margin);gtk_widget_set_margin_end(root,margin);}
    if(feature_grid)feature_layout(width>=900?4:2);
    if(welcome_art)gtk_widget_set_size_request(welcome_art,-1,a.height<560?80:a.height<700?126:172);
    if(hero_brand)gtk_widget_set_visible(hero_brand,a.height>=580);
    if(hero_tag)gtk_widget_set_visible(hero_tag,a.height>=680);
    if(hero_title){GtkStyleContext *c=gtk_widget_get_style_context(hero_title);if(width<700)gtk_style_context_add_class(c,"compact-hero");else gtk_style_context_remove_class(c,"compact-hero");}
    for(Panel *q=active_panel;q;q=q->parent)panel_width(q,MAX(360,inner.width));
}

static void resize(GtkWidget *w,GtkAllocation *a,gpointer p){(void)w;(void)a;(void)p;update_layout();}
static void closewin(GtkWidget *w,gpointer p){(void)w;(void)p;if(job)g_atomic_int_set(&job->cancel,1);gtk_main_quit();}
static gboolean smokequit(gpointer p){
    (void)p;const char *file=g_getenv("NEXO_SMOKE_SCREENSHOT");
    if(file&&*file){GtkAllocation a;gtk_widget_get_allocation(win,&a);cairo_surface_t *surface=cairo_image_surface_create(CAIRO_FORMAT_ARGB32,a.width,a.height);cairo_t *cr=cairo_create(surface);gtk_widget_draw(win,cr);cairo_destroy(cr);cairo_status_t result=cairo_surface_write_to_png(surface,file);cairo_surface_destroy(surface);if(result!=CAIRO_STATUS_SUCCESS)g_printerr("Screenshot: %s\n",cairo_status_to_string(result));}
    gtk_widget_destroy(win);return G_SOURCE_REMOVE;
}
static void assert_one_window(void){GList *all=gtk_window_list_toplevels();int visible=0;for(GList *x=all;x;x=x->next)if(gtk_widget_get_visible(GTK_WIDGET(x->data)))visible++;g_list_free(all);g_assert_cmpint(visible,==,1);}
static gboolean test_back(gpointer p){(void)p;g_assert_nonnull(active_panel);assert_one_window();panel_finish(active_panel,0);return G_SOURCE_REMOVE;}
static gboolean test_settings(gpointer p){
    (void)p;g_assert_nonnull(active_panel);assert_one_window();
    Panel *outer=active_panel;g_timeout_add(100,test_back,NULL);g_assert_false(confirm("Confirmación de prueba"));g_assert_true(active_panel==outer);
    panel_finish(outer,0);return G_SOURCE_REMOVE;
}
static gboolean check_compact(gpointer p){(void)p;g_assert_false(gtk_widget_get_visible(sidebar));if(feature_grid)g_assert_cmpint(feature_columns,==,2);return smokequit(NULL);}
static gboolean ui_test(gpointer p){
    (void)p;assert_one_window();GtkAllocation allocation;gtk_widget_get_allocation(win,&allocation);if(allocation.width>=1174){g_assert_true(gtk_widget_get_visible(sidebar));if(feature_grid)g_assert_cmpint(feature_columns,==,4);}
    g_timeout_add(120,test_settings,NULL);settings(NULL,NULL);g_assert_null(active_panel);
    g_timeout_add(100,test_back,NULL);history(NULL,NULL);g_assert_null(active_panel);
    g_timeout_add(100,test_back,NULL);char *file=choose(GTK_FILE_CHOOSER_ACTION_OPEN,"Archivos",NULL);g_assert_null(file);g_assert_null(active_panel);
    g_assert_true(gtk_stack_get_visible_child(GTK_STACK(shell))==main_area);
    gtk_window_resize(GTK_WINDOW(win),420,480);g_timeout_add(400,check_compact,NULL);return G_SOURCE_REMOVE;
}

static void paths(const char *argv0){
    char *exe=NULL;
#ifdef G_OS_WIN32
    exe=g_win32_get_package_installation_directory_of_module(NULL);
    if(exe){
        char *c=g_build_filename(exe,"certs","ca-bundle.crt",NULL);if(g_file_test(c,G_FILE_TEST_IS_REGULAR))ca=c;else g_free(c);
        char *share=g_build_filename(exe,"share",NULL);g_setenv("XDG_DATA_DIRS",share,TRUE);g_free(share);
        char *loaders=g_build_filename(exe,"lib","gdk-pixbuf-2.0","2.10.0","loaders",NULL),*query=g_build_filename(exe,"gdk-pixbuf-query-loaders.exe",NULL);
        if(g_file_test(loaders,G_FILE_TEST_IS_DIR)&&g_file_test(query,G_FILE_TEST_IS_REGULAR)){
            g_setenv("GDK_PIXBUF_MODULEDIR",loaders,TRUE);
            char *cache_dir=g_build_filename(exe,"data",NULL);g_mkdir_with_parents(cache_dir,0700);char *cache=g_build_filename(cache_dir,"loaders.cache",NULL),*out=NULL;
            gchar *args[]={query,NULL};gint code=0;
            if(g_spawn_sync(exe,args,NULL,0,NULL,NULL,&out,NULL,&code,NULL)&&code==0&&out&&g_file_set_contents(cache,out,-1,NULL))g_setenv("GDK_PIXBUF_MODULE_FILE",cache,TRUE);
            g_free(cache);g_free(cache_dir);g_free(out);
        }g_free(loaders);g_free(query);
    }
#else
    char *p=g_file_read_link("/proc/self/exe",NULL);if(!p)p=g_canonicalize_filename(argv0,NULL);exe=g_path_get_dirname(p);g_free(p);
#endif
    if(!exe)exe=g_get_current_dir();dir=g_build_filename(exe,"data",NULL);if(g_mkdir_with_parents(dir,0700)!=0){g_free(dir);dir=g_build_filename(g_get_user_data_dir(),"NexoAI",NULL);g_mkdir_with_parents(dir,0700);}g_free(exe);
}
static int selftest(void){Keys k={0};g_assert_true(keys_parse("Gemini\r\nAPI:abcdefghijk\r\nCloudflare\nAPI: abcdefghijk\nID: aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",&k));g_assert_cmpstr(k.gemini,==,"abcdefghijk");g_assert_false(keys_parse("Gemini\nAPI:abc",&k));keys_clear(&k);g_assert_false(model_valid("../x"));Job *j=job_new();const char *s="data: {\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"Hola\"}]},\"finishReason\":\"STOP\"}]}\r\n\r\n";job_feed(j,s,17);job_feed(j,s+17,strlen(s)-17);g_assert_cmpstr(j->text->str,==,"Hola");g_assert_true(j->finished);job_free(j);return 0;}
int main(int argc,char **argv){
    if(argc>1&&!strcmp(argv[1],"--self-test"))return selftest();gboolean smoke=argc>1&&!strcmp(argv[1],"--smoke"),uitest=argc>1&&!strcmp(argv[1],"--ui-test");paths(argv[0]);curl_global_init(CURL_GLOBAL_DEFAULT);g_set_prgname("NexoAI");g_set_application_name("NexoAI");gtk_init(NULL,NULL);load();
    win=gtk_window_new(GTK_WINDOW_TOPLEVEL);gtk_window_set_title(GTK_WINDOW(win),"NexoAI");GdkPixbuf *icon=gdk_pixbuf_new_from_resource_at_scale("/com/nexo/desktop/logo.svg",64,64,TRUE,NULL);if(!icon)icon=gdk_pixbuf_new_from_resource("/com/nexo/desktop/nexo.ico",NULL);if(icon){gtk_window_set_default_icon(icon);gtk_window_set_icon(GTK_WINDOW(win),icon);g_object_unref(icon);}gtk_window_set_default_size(GTK_WINDOW(win),1280,800);gtk_widget_set_size_request(win,360,400);g_signal_connect(win,"key-press-event",G_CALLBACK(escape_screen),NULL);g_signal_connect(win,"delete-event",G_CALLBACK(delete_window),NULL);g_signal_connect(win,"destroy",G_CALLBACK(closewin),NULL);g_signal_connect(win,"realize",G_CALLBACK(native_caption),NULL);
    css=gtk_css_provider_new();gtk_style_context_add_provider_for_screen(gdk_screen_get_default(),GTK_STYLE_PROVIDER(css),GTK_STYLE_PROVIDER_PRIORITY_APPLICATION);appearance();
    workspace=box(GTK_ORIENTATION_HORIZONTAL,0);cls(workspace,"workspace");gtk_container_add(GTK_CONTAINER(win),workspace);
    sidebar=make_sidebar();pack(workspace,sidebar,FALSE);
    shell=gtk_stack_new();gtk_stack_set_homogeneous(GTK_STACK(shell),FALSE);gtk_stack_set_transition_type(GTK_STACK(shell),GTK_STACK_TRANSITION_TYPE_NONE);pack(workspace,shell,TRUE);
    root=box(GTK_ORIENTATION_VERTICAL,10);cls(root,"root");gtk_widget_set_margin_top(root,12);gtk_widget_set_margin_bottom(root,18);gtk_widget_set_margin_start(root,24);gtk_widget_set_margin_end(root,24);
    /* Keep the background in a separate, pass-through drawing layer. */
    main_area=gtk_overlay_new();gtk_container_add(GTK_CONTAINER(main_area),root);g_signal_connect(root,"draw",G_CALLBACK(backdrop),NULL);
    gtk_stack_add_named(GTK_STACK(shell),main_area,"chat");g_signal_connect(win,"size-allocate",G_CALLBACK(resize),NULL);
    GtkWidget *top=box(GTK_ORIENTATION_HORIZONTAL,9);cls(top,"desktop-topbar");pack(top,iconbtn(I_MENU,"Mostrar u ocultar historial",G_CALLBACK(toggle_sidebar),NULL),FALSE);
    header_brand=box(GTK_ORIENTATION_HORIZONTAL,6);pack(header_brand,logo_widget(27),FALSE);pack(header_brand,label("NexoAI","brand"),FALSE);pack(top,header_brand,FALSE);
    title=label("","conversation-title");gtk_label_set_xalign(GTK_LABEL(title),0);gtk_label_set_ellipsize(GTK_LABEL(title),PANGO_ELLIPSIZE_END);pack(top,title,TRUE);
    GtkWidget *spacer=gtk_box_new(GTK_ORIENTATION_HORIZONTAL,0);gtk_widget_set_hexpand(spacer,TRUE);pack(top,spacer,TRUE);
    GtkWidget *actions=box(GTK_ORIENTATION_HORIZONTAL,2);cls(actions,"top-actions");search_action=iconbtn(I_SEARCH,"Buscar conversaciones",G_CALLBACK(find_chat),NULL);pack(actions,search_action,FALSE);new_action=iconbtn(I_PLUS,"Nuevo chat",G_CALLBACK(fresh),NULL);pack(actions,new_action,FALSE);pack(actions,iconbtn(I_CODE,"Herramientas",G_CALLBACK(tools_screen),NULL),FALSE);pack(top,actions,FALSE);pack(top,iconbtn(I_GEAR,"Configuración",G_CALLBACK(settings),NULL),FALSE);pack(root,top,FALSE);
    GtkWidget *reading=gtk_overlay_new();scroll=gtk_scrolled_window_new(NULL,NULL);gtk_scrolled_window_set_policy(GTK_SCROLLED_WINDOW(scroll),GTK_POLICY_NEVER,GTK_POLICY_AUTOMATIC);list=box(GTK_ORIENTATION_VERTICAL,18);gtk_container_set_border_width(GTK_CONTAINER(list),9);gtk_container_add(GTK_CONTAINER(scroll),list);gtk_container_add(GTK_CONTAINER(reading),scroll);jump=iconbtn(I_DOWN,"Ir al último mensaje",G_CALLBACK(jump_end),NULL);gtk_widget_set_halign(jump,GTK_ALIGN_CENTER);gtk_widget_set_valign(jump,GTK_ALIGN_END);gtk_widget_set_margin_bottom(jump,12);gtk_overlay_add_overlay(GTK_OVERLAY(reading),jump);pack(root,reading,TRUE);g_signal_connect(gtk_scrolled_window_get_vadjustment(GTK_SCROLLED_WINDOW(scroll)),"value-changed",G_CALLBACK(scroll_changed),NULL);
    GtkWidget *statusrow=box(GTK_ORIENTATION_HORIZONTAL,7);spinner=gtk_spinner_new();pack(statusrow,spinner,FALSE);status=label("","muted");gtk_label_set_ellipsize(GTK_LABEL(status),PANGO_ELLIPSIZE_END);pack(statusrow,status,TRUE);pack(root,statusrow,FALSE);
    GtkWidget *composer=box(GTK_ORIENTATION_VERTICAL,5);cls(composer,"composer");attached=btn("","Quitar adjuntos",G_CALLBACK(clearfiles),NULL);cls(attached,"attachment");gtk_widget_set_halign(attached,GTK_ALIGN_START);pack(composer,attached,FALSE);
    GtkWidget *row=box(GTK_ORIENTATION_HORIZONTAL,6);pack(row,iconbtn(I_ATTACH,"Adjuntar",G_CALLBACK(attach),NULL),FALSE);
    GtkWidget *edit_overlay=gtk_overlay_new();editor=gtk_scrolled_window_new(NULL,NULL);gtk_widget_set_size_request(editor,-1,54);gtk_scrolled_window_set_policy(GTK_SCROLLED_WINDOW(editor),GTK_POLICY_NEVER,GTK_POLICY_AUTOMATIC);input=gtk_text_view_new();cls(input,"editor");gtk_text_view_set_wrap_mode(GTK_TEXT_VIEW(input),GTK_WRAP_WORD_CHAR);gtk_text_view_set_left_margin(GTK_TEXT_VIEW(input),8);gtk_text_view_set_right_margin(GTK_TEXT_VIEW(input),8);gtk_text_view_set_top_margin(GTK_TEXT_VIEW(input),12);gtk_text_view_set_bottom_margin(GTK_TEXT_VIEW(input),8);gtk_widget_set_tooltip_text(input,"Escribí tu mensaje. Shift+Enter para otra línea.");atk_object_set_name(gtk_widget_get_accessible(input),"Mensaje");g_signal_connect(input,"key-press-event",G_CALLBACK(enter),NULL);gtk_container_add(GTK_CONTAINER(editor),input);gtk_container_add(GTK_CONTAINER(edit_overlay),editor);
    placeholder=label("Preguntame lo que quieras…","placeholder");gtk_widget_set_halign(placeholder,GTK_ALIGN_START);gtk_widget_set_valign(placeholder,GTK_ALIGN_START);gtk_widget_set_margin_start(placeholder,8);gtk_widget_set_margin_top(placeholder,12);gtk_overlay_add_overlay(GTK_OVERLAY(edit_overlay),placeholder);gtk_overlay_set_overlay_pass_through(GTK_OVERLAY(edit_overlay),placeholder,TRUE);g_signal_connect(gtk_text_view_get_buffer(GTK_TEXT_VIEW(input)),"changed",G_CALLBACK(input_changed),NULL);pack(row,edit_overlay,TRUE);
    send_button=iconbtn(I_SEND,"Enviar",G_CALLBACK(submit),NULL);cls(send_button,"send");pack(row,send_button,FALSE);pack(composer,row,FALSE);pack(root,composer,FALSE);
    if(!chat)fresh(NULL,NULL);gtk_widget_show_all(win);gtk_stack_set_visible_child(GTK_STACK(shell),main_area);update_layout();gtk_widget_hide(spinner);gtk_widget_hide(jump);input_changed(gtk_text_view_get_buffer(GTK_TEXT_VIEW(input)),NULL);attach_status();render();note("Configurá tus claves API en ⚙");if(smoke)g_timeout_add(1200,smokequit,NULL);if(uitest)g_timeout_add(300,ui_test,NULL);gtk_main();
    if(timer)g_source_remove(timer);if(worker)g_thread_join(worker);job_free(job);keys_clear(&keys);json_decref(chats);json_decref(files);curl_global_cleanup();g_free(dir);g_free(ca);return 0;
}
