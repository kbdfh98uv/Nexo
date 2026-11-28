#include "core.h"
#include <curl/curl.h>
#include <string.h>
#include <stdlib.h>

void keys_clear(Keys *k){g_free(k->gemini);g_free(k->cloud);g_free(k->account);memset(k,0,sizeof *k);}
static gboolean token(const char *s){return s && strlen(s)>=10 && strlen(s)<=1024 && strspn(s,"abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789_.~-")==strlen(s);}
gboolean model_valid(const char *s){return s && *s && strlen(s)<=100 && strspn(s,"abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789._-")==strlen(s);}
gboolean keys_parse(const char *s, Keys *out){
    if(!s||strlen(s)>16384)return FALSE;
    if(g_str_has_prefix(s,"\xef\xbb\xbf"))s+=3;
    Keys k={0};guint section=0,seen=0;gboolean ok=TRUE;
    char **lines=g_strsplit(s,"\n",-1);
    for(guint i=0;lines[i]&&ok;i++){
        char *l=g_strstrip(lines[i]);if(!*l)continue;
        if(!g_ascii_strcasecmp(l,"Gemini")||!g_ascii_strcasecmp(l,"Gemini:")||!g_ascii_strcasecmp(l,"[Gemini]"))section=1;
        else if(!g_ascii_strcasecmp(l,"Cloudflare")||!g_ascii_strcasecmp(l,"Cloudflare:")||!g_ascii_strcasecmp(l,"[Cloudflare]"))section=2;
        else{
            char *c=strchr(l,':');if(!c||!section){ok=FALSE;break;}*c++=0;c=g_strstrip(c);l=g_strstrip(l);
            char **dest=NULL;if(!g_ascii_strcasecmp(l,"API")&&token(c))dest=section==1?&k.gemini:&k.cloud;
            else if(section==2&&!g_ascii_strcasecmp(l,"ID")&&strlen(c)==32&&strspn(c,"abcdefABCDEF0123456789")==32)dest=&k.account;
            if(!dest||*dest)ok=FALSE;else *dest=g_strdup(c);continue;
        }
        if(seen&section)ok=FALSE;seen|=section;
    }
    g_strfreev(lines);if(!ok||!k.gemini||!k.cloud||!k.account){keys_clear(&k);return FALSE;}keys_clear(out);*out=k;return TRUE;
}
const char *image_mime(const unsigned char *s,gsize n){
    if(n>=8&&!memcmp(s,"\x89PNG\r\n\x1a\n",8))return "image/png";
    if(n>=3&&s[0]==255&&s[1]==216&&s[2]==255)return "image/jpeg";
    if(n>=12&&!memcmp(s,"RIFF",4)&&!memcmp(s+8,"WEBP",4))return "image/webp";
    return NULL;
}
Job *job_new(void){Job *j=g_new0(Job,1);g_mutex_init(&j->lock);j->text=g_string_new(NULL);j->wire=g_string_new(NULL);j->event=g_string_new(NULL);return j;}
void job_free(Job *j){if(!j)return;g_mutex_clear(&j->lock);g_string_free(j->text,TRUE);g_string_free(j->wire,TRUE);g_string_free(j->event,TRUE);g_free(j->error);g_free(j->prompt);g_free(j->caption);g_free(j->image_mime);g_free(j->image_data);g_free(j->url);g_free(j->key);g_free(j->ca);json_decref(j->payload);g_free(j);}
static void fail(Job *j,const char *s){if(!j->error)j->error=g_strdup(s);}
static const char *str(json_t *v,const char *key){return json_string_value(json_object_get(v,key));}
static void set_image(Job *j,const char *data){
    if(!data||strlen(data)>24*1024*1024){fail(j,"Imagen inválida o demasiado grande.");return;}
    gsize n=0;guchar *raw=g_base64_decode(data,&n);const char *m=image_mime(raw,n);g_free(raw);
    if(!m){fail(j,"Formato de imagen no compatible.");return;}g_free(j->image_data);g_free(j->image_mime);j->image_data=g_strdup(data);j->image_mime=g_strdup(m);
}
static void parse_candidate(Job *j,json_t *root){
    if(json_object_get(root,"error")||json_object_get(json_object_get(root,"promptFeedback"),"blockReason")){fail(j,"Gemini rechazó la solicitud.");return;}
    json_t *c=json_array_get(json_object_get(root,"candidates"),0),*parts=json_object_get(json_object_get(c,"content"),"parts"),*part;size_t i;
    json_array_foreach(parts,i,part){
        if(json_is_true(json_object_get(part,"thought")))continue;
        json_t *call=json_object_get(part,"functionCall"),*blob=json_object_get(part,"inlineData");
        const char *t=str(part,"text");if(t){if(j->text->len+strlen(t)>4*1024*1024){fail(j,"Respuesta demasiado grande.");return;}g_string_append(j->text,t);}
        if(blob&&!j->stream)set_image(j,str(blob,"data"));
        if(call){
            json_t *a=json_object_get(call,"args"),*p=json_object_get(a,"use_previous_image");
            const char *name=str(call,"name"),*prompt=str(a,"prompt");
            if(!j->allow_image||j->prompt||g_strcmp0(name,"create_image")||!prompt||!*prompt||strlen(prompt)>8192||!json_is_boolean(p)){fail(j,"Herramienta visual inválida.");return;}
            j->prompt=g_strdup(prompt);j->caption=g_strdup(str(a,"caption"));j->previous=json_is_true(p);
        }
    }
    const char *finish=str(c,"finishReason");if(finish){j->finished=TRUE;if(strcmp(finish,"STOP")&&strcmp(finish,"MAX_TOKENS"))fail(j,"Generación interrumpida por el proveedor.");}
}
static void dispatch(Job *j){
    if(j->event->len&&strcmp(j->event->str,"[DONE]")){
        json_t *v=json_loadb(j->event->str,j->event->len,0,NULL);
        if(!v)fail(j,"Evento SSE inválido.");else{parse_candidate(j,v);json_decref(v);}
    }
    g_string_truncate(j->event,0);
}
void job_feed(Job *j,const char *data,gsize n){
    g_mutex_lock(&j->lock);
    if(j->wire->len+n>8*1024*1024){fail(j,"Evento SSE demasiado grande.");g_mutex_unlock(&j->lock);return;}
    g_string_append_len(j->wire,data,n);
    char *nl;
    while((nl=memchr(j->wire->str,'\n',j->wire->len))){
        gsize len=nl-j->wire->str;char *line=g_strndup(j->wire->str,len);g_string_erase(j->wire,0,len+1);
        if(len&&line[len-1]=='\r')line[len-1]=0;
        if(!*line)dispatch(j);
        else if(g_str_has_prefix(line,"data:")){char *p=line+5;if(*p==' ')p++;if(j->event->len)g_string_append_c(j->event,'\n');if(j->event->len+strlen(p)>8*1024*1024)fail(j,"Evento demasiado grande.");else g_string_append(j->event,p);}
        g_free(line);if(j->error)break;
    }
    g_mutex_unlock(&j->lock);
}
static size_t receive(char *p,size_t a,size_t b,void *ctx){
    Job *j=ctx;gsize n=a*b;if(g_atomic_int_get(&j->cancel))return 0;
    if(j->stream)job_feed(j,p,n);else{if(j->wire->len+n>32*1024*1024)return 0;g_string_append_len(j->wire,p,n);}
    return j->error?0:n;
}
static int progress(void *p,curl_off_t a,curl_off_t b,curl_off_t c,curl_off_t d){(void)a;(void)b;(void)c;(void)d;return g_atomic_int_get(&((Job*)p)->cancel);}
gpointer job_run(gpointer p){
    Job *j=p;CURL *c=curl_easy_init();struct curl_slist *h=NULL;char *body=NULL,*auth=NULL;curl_mime *form=NULL;long status=0;CURLcode rc=CURLE_FAILED_INIT;
    if(!c){fail(j,"No se pudo iniciar HTTPS.");goto end;}
    auth=g_strdup_printf(j->cloud?"Authorization: Bearer %s":"x-goog-api-key: %s",j->key);h=curl_slist_append(h,auth);
    if(j->cloud&&!g_str_has_suffix(j->url,"flux-1-schnell")){
        form=curl_mime_init(c);const char *key;json_t *v;json_object_foreach(j->payload,key,v){
            curl_mimepart *part=curl_mime_addpart(form);curl_mime_name(part,key);
            if(g_str_has_prefix(key,"input_image_")&&json_is_string(v)){
                gsize n;guchar *raw=g_base64_decode(json_string_value(v),&n);
                curl_mime_filename(part,"reference.jpg");curl_mime_type(part,"image/jpeg");
                curl_mime_data(part,(const char*)raw,n);g_free(raw);
            }else if(json_is_string(v))curl_mime_data(part,json_string_value(v),CURL_ZERO_TERMINATED);
            else {char *number=json_dumps(v,JSON_ENCODE_ANY);curl_mime_data(part,number,CURL_ZERO_TERMINATED);free(number);}
        }curl_easy_setopt(c,CURLOPT_MIMEPOST,form);
    }else{body=json_dumps(j->payload,JSON_COMPACT);if(!body||strlen(body)>19*1024*1024){fail(j,"Solicitud demasiado grande.");goto end;}h=curl_slist_append(h,"Content-Type: application/json");curl_easy_setopt(c,CURLOPT_POSTFIELDS,body);}
    curl_easy_setopt(c,CURLOPT_URL,j->url);curl_easy_setopt(c,CURLOPT_HTTPHEADER,h);curl_easy_setopt(c,CURLOPT_FOLLOWLOCATION,0L);
    curl_easy_setopt(c,CURLOPT_CONNECTTIMEOUT,15L);curl_easy_setopt(c,CURLOPT_TIMEOUT,180L);curl_easy_setopt(c,CURLOPT_NOSIGNAL,1L);
    curl_easy_setopt(c,CURLOPT_WRITEFUNCTION,receive);curl_easy_setopt(c,CURLOPT_WRITEDATA,j);curl_easy_setopt(c,CURLOPT_NOPROGRESS,0L);curl_easy_setopt(c,CURLOPT_XFERINFOFUNCTION,progress);curl_easy_setopt(c,CURLOPT_XFERINFODATA,j);
    if(j->ca)curl_easy_setopt(c,CURLOPT_CAINFO,j->ca);
    rc=curl_easy_perform(c);curl_easy_getinfo(c,CURLINFO_RESPONSE_CODE,&status);
    g_mutex_lock(&j->lock);
    if(g_atomic_int_get(&j->cancel))fail(j,"Detenido.");
    else if(status>=400){g_clear_pointer(&j->error,g_free);j->error=g_strdup_printf("HTTP %ld — revisá las credenciales, el modelo o la cuota.",status);}
    else if(rc!=CURLE_OK)fail(j,curl_easy_strerror(rc));
    else if(status!=200)fail(j,"Respuesta HTTP inesperada.");
    else if(j->stream){if(j->wire->len){char *line=g_strdup(j->wire->str);if(g_str_has_prefix(line,"data:"))g_string_append(j->event,line+5);g_free(line);}dispatch(j);if(!j->finished)fail(j,"Respuesta incompleta.");}
    else if(j->cloud){
        const char *mime=image_mime((unsigned char*)j->wire->str,j->wire->len);
        if(mime){j->image_mime=g_strdup(mime);j->image_data=g_base64_encode((guchar*)j->wire->str,j->wire->len);}
        else{json_t *v=json_loadb(j->wire->str,j->wire->len,0,NULL);set_image(j,str(json_object_get(v,"result"),"image"));json_decref(v);}
    }else{json_t *v=json_loadb(j->wire->str,j->wire->len,0,NULL);if(v)parse_candidate(j,v);else fail(j,"Respuesta JSON inválida.");json_decref(v);if(!j->image_data)fail(j,"Gemini no devolvió imagen.");}
    g_mutex_unlock(&j->lock);
end:
    if(form)curl_mime_free(form);if(c)curl_easy_cleanup(c);curl_slist_free_all(h);g_free(auth);free(body);g_atomic_int_set(&j->done,1);return NULL;
}
