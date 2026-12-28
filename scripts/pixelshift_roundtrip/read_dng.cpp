#include<libraw/libraw.h>
#include<cstdio>
int main(int argc,char**argv){LibRaw r;int e=r.open_file(argv[1]);fprintf(stderr,"DNG reopen: %s, %u x %u, ver=%x\n",libraw_strerror(e),r.imgdata.sizes.raw_width,r.imgdata.sizes.raw_height,r.imgdata.idata.dng_version);if(e||r.imgdata.sizes.raw_width!=8256||r.imgdata.sizes.raw_height!=5504||!r.imgdata.idata.dng_version)return 1;e=r.unpack();fprintf(stderr,"DNG unpack: %s, colors=%u\n",libraw_strerror(e),r.imgdata.idata.colors);return e!=0||r.imgdata.idata.colors!=3;}
