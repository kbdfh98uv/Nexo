#ifndef NEXO_CORE_H
#define NEXO_CORE_H
#include <glib.h>
#include <jansson.h>

typedef struct { char *gemini,*cloud,*account; } Keys;
void keys_clear(Keys *k);
gboolean keys_parse(const char *s, Keys *out);
gboolean model_valid(const char *s);
const char *image_mime(const unsigned char *s,gsize n);
typedef struct {
    GMutex lock;
    gint cancel,done;
    GString *text,*wire,*event;
    char *error,*prompt,*caption,*image_mime,*image_data;
    gboolean previous,finished,allow_image,stream;
    json_t *payload;
    char *url,*key,*ca;
    gboolean cloud;
} Job;
Job *job_new(void);
void job_free(Job *j);
gpointer job_run(gpointer p);
void job_feed(Job *j,const char *data,gsize n);
#endif
