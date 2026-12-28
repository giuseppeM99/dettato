#include "tinyasr.h"
#include <stdio.h>
extern int dettato_speech(const tinyasr_session *);
int main(int argc, char **argv) {
    if (argc != 3) return 2;
    char err[512] = {0};
    tinyasr_models *m = tinyasr_load_file(argv[1], argv[2], err, sizeof err);
    tinyasr_session *f = tinyasr_session_new(m,"it",NULL,4,0,err,sizeof err);
    if (!f) { fprintf(stderr,"%s\n",err); return 1; }
    float pcm[640];
    size_t n;
    while ((n=fread(pcm,sizeof(float),640,stdin))) {
        const char *events=tinyasr_session_push(f,pcm,n);
        printf("%d %s\n",dettato_speech(f),events);
    }
    printf("0 %s\n",tinyasr_session_finish(f));
    tinyasr_session_free(f);
    tinyasr_free(m);
}
