// Z8Transfer offline processing. Sensor coordinates come from Nikon MakerNotes,
// not a guessed file order. Formats: lossless FX NEF -> scene-linear RGB DNG.
#include <jni.h>
#include <libraw/libraw.h>
#include <algorithm>
#include <array>
#include <cmath>
#include <cstdio>
#include <cstring>
#include <cstdint>
#include <memory>
#include <stdexcept>
#include <string>
#include <vector>
#include <unistd.h>
#include <sys/stat.h>

namespace {
void must(bool ok,const char* message){if(!ok)throw std::runtime_error(message);}
using File=std::unique_ptr<FILE,decltype(&fclose)>;
File file(const char*p,const char*m){File f(fopen(p,m),fclose);must(f!=nullptr,"打开工作文件失败");return f;}
std::string str(JNIEnv*e,jstring s){must(s,"路径为空");const char*p=e->GetStringUTFChars(s,nullptr);must(p,"无法读取路径");std::string r(p);e->ReleaseStringUTFChars(s,p);return r;}
void err(JNIEnv*e,const char*m){if(!e->ExceptionCheck())e->ThrowNew(e->FindClass("java/io/IOException"),m);}
std::vector<int> ints(JNIEnv*e,jintArray a,int n){must(a&&e->GetArrayLength(a)==n,"输入维度有误");std::vector<int>x(n);e->GetIntArrayRegion(a,0,n,x.data());return x;}
constexpr int MS=20;
// [0..2] raw width,height,white; [3..6] CFA at raw-file phases (RGB=0..2);
// [7] bit depth; [8..10] white balance; [11..19] D65 XYZ -> camera.
std::array<double,MS> decodeRaw(const char*path,const char*spool){
    LibRaw r; r.imgdata.rawparams.max_raw_memory_mb=300;
    must(r.open_file(path)==LIBRAW_SUCCESS,"无法读取该 NEF；请使用 FX 大尺寸无损压缩 RAW");
    auto &d=r.imgdata; auto &s=d.sizes;
    must(!strcmp(d.idata.make,"Nikon")||!strncmp(d.idata.make,"NIKON",5),"不是 Nikon NEF");
    must(strstr(d.idata.model,"Z 8")!=nullptr && s.raw_width==8280 && s.raw_height==5520 &&
         d.idata.filters>1000 && d.idata.colors==3,"仅支持 Z8 FX 全画幅大尺寸 Bayer 原片");
    must(r.unpack()==LIBRAW_SUCCESS && d.rawdata.raw_image && !r.error_count(),"解码原始像素失败：HE/HE★、受损或不支持的 NEF");
    const int stride=s.raw_pitch?s.raw_pitch/2:s.raw_width;
    must(stride>=s.raw_width && stride<s.raw_width+1024,"RAW 行跨度无效");
    std::array<double,MS> a{};a[0]=s.raw_width;a[1]=s.raw_height;a[2]=d.color.maximum;
    must(a[2]>1024 && a[2]<=65535,"缺少可信的 RAW 白电平");
    for(int p=0;p<4;p++){
        int k=r.COLOR((p/2+2-(s.top_margin&1))%2,(p%2+2-(s.left_margin&1))%2);
        char c=d.idata.cdesc[k];a[3+p]=c=='R'?0:c=='G'?1:c=='B'?2:-1;
        must(a[3+p]>=0,"未知 CFA 采样排列");
    }
    a[7]=d.color.raw_bps;
    for(int i=0;i<3;i++){a[8+i]=d.color.cam_mul[i];must(a[8+i]>0,"缺少相机白平衡");
        for(int j=0;j<3;j++)a[11+3*i+j]=d.color.cam_xyz[i][j];}
    must(std::abs(a[11])+std::abs(a[15])+std::abs(a[19])>.1,"缺少相机颜色矩阵");
    auto out=file(spool,"wb");
    for(int y=0;y<s.raw_height;y++)must(fwrite(d.rawdata.raw_image+size_t(y)*stride,2,s.raw_width,out.get())==s.raw_width,"写入 RAW 缓存失败，请检查可用空间");
    must(fflush(out.get())==0,"RAW 缓存写入未完成");return a;
}
struct Term{int frame,channel,sourceOffset,black;};
template<class Progress>
void render(const std::vector<std::string>&paths,const double*a,const std::vector<int>&dx,const std::vector<int>&dy,const std::vector<int>&black,const std::vector<int>&crop,FILE*out,Progress progress){
    const int n=paths.size(),scale=n>=16?2:1,period=2*scale;
    must(n==4||n==8||n==16||n==32,"不支持的序列张数");
    const int sw=int(a[0]),sh=int(a[1]),white=int(a[2]),x0=crop[0]*scale,y0=crop[1]*scale,w=crop[2]*scale,h=crop[3]*scale;
    must(sw>0&&sh>0&&sw<=10000&&sh<=8000&&w>0&&h>0&&w<=2*sw&&h<=2*sh,"图像尺寸无效");
    std::array<std::vector<Term>,16> pattern;
    for(int py=0;py<period;py++)for(int px=0;px<period;px++){
        int counts[3]={}; auto &terms=pattern[py*period+px];
        for(int i=0;i<n;i++){
            must(dx[i]>=0 && dx[i]<=64 && dy[i]>=0 && dy[i]<=64,"帧位移超出范围");
            const int x=x0+px-dx[i],y=y0+py-dy[i];
            must(x0>=dx[i] && y0>=dy[i] && (x0+w-1-dx[i])/scale<sw && (y0+h-1-dy[i])/scale<sh,"位移后的裁剪区超出传感器范围");
            if(x%scale || y%scale)continue;
            const int p=((y/scale)&1)*2+((x/scale)&1),channel=int(a[3+p]);
            must(channel>=0&&channel<3 && black[p]>=0 && black[p]<white,"CFA 或电平异常");
            terms.push_back({i,channel,x/scale,black[p]});counts[channel]++;
        }
        int repeats=(n==8||n==32)?2:1;
        must(counts[0]==repeats&&counts[1]==2*repeats&&counts[2]==repeats,"像素位移组覆盖不完整；未生成插值结果");
    }
    std::vector<File>files;std::vector<std::vector<uint16_t>>row(n,std::vector<uint16_t>(sw));
    std::vector<int>last(n,-1);
    for(auto &p:paths){files.push_back(file(p.c_str(),"rb"));struct stat st{};must(!fstat(fileno(files.back().get()),&st)&&st.st_size==off_t(sw)*sh*2,"RAW 缓存不完整");}
    std::vector<uint16_t>rgb(size_t(w)*3);
    // Per-phase white/black normalization, integer lookup tables keep inner loop cheap.
    std::array<std::vector<uint16_t>,4>lut;
    for(int p=0;p<4;p++){lut[p].resize(65536);for(int i=0;i<65536;i++)
        lut[p][i]=uint16_t(std::clamp((double(i)-black[p])/(white-black[p]),0.,1.)*65535.+.5);}
    for(int y=0;y<h;y++){
        if((y&31)==0)must(progress(y*100/h),"已取消合成");
        for(int i=0;i<n;i++){
            const int yy=y0+y-dy[i];if(yy%scale)continue;const int sy=yy/scale;
            if(last[i]!=sy){must(fseeko(files[i].get(),off_t(sy)*sw*2,SEEK_SET)==0&&fread(row[i].data(),2,sw,files[i].get())==size_t(sw),"RAW 缓存读取失败");last[i]=sy;}
        }
        for(int px=0;px<period;px++){
            const auto &t=pattern[(y%period)*period+px];const int reps=n==8||n==32?2:1;
            for(int x=px,base=0;x<w;x+=period,base+=2){int sums[3]={};
                for(auto &v:t){int sx=base+v.sourceOffset;int ph=(last[v.frame]&1)*2+(sx&1);sums[v.channel]+=lut[ph][row[v.frame][sx]];}
                rgb[x*3]=(sums[0]+reps/2)/reps;rgb[x*3+1]=(sums[1]+reps)/(2*reps);rgb[x*3+2]=(sums[2]+reps/2)/reps;
            }
        }
        must(fwrite(rgb.data(),2,rgb.size(),out)==rgb.size(),"结果写入失败，可能是空间不足");
    }
    must(fflush(out)==0 && fsync(fileno(out))==0,"无法完整保存结果");
}
}
extern "C" JNIEXPORT jdoubleArray JNICALL Java_com_liuzh_z8transfer_pixelshift_ShiftNative_unpack(JNIEnv*e,jobject,jstring a,jstring b){
    try{auto r=decodeRaw(str(e,a).c_str(),str(e,b).c_str());auto result=e->NewDoubleArray(MS);if(result)e->SetDoubleArrayRegion(result,0,MS,r.data());return result;}
    catch(const std::exception&x){err(e,x.what());return nullptr;}
}
extern "C" JNIEXPORT void JNICALL Java_com_liuzh_z8transfer_pixelshift_ShiftNative_raster(JNIEnv*e,jobject,jobjectArray files,jdoubleArray meta,jintArray dx,jintArray dy,jintArray black,jintArray crop,jint fd,jbyteArray header,jobject cb){
    try{
        int n=e->GetArrayLength(files);must(n==4||n==8||n==16||n==32,"输入张数不正确");
        std::vector<std::string>paths;for(int i=0;i<n;i++){auto s=(jstring)e->GetObjectArrayElement(files,i);paths.push_back(str(e,s));e->DeleteLocalRef(s);}
        double a[MS];must(e->GetArrayLength(meta)==MS,"缺少颜色数据");e->GetDoubleArrayRegion(meta,0,MS,a);
        int hlen=e->GetArrayLength(header);must(hlen>=8&&hlen<=8192,"DNG 文件头无效");
        std::vector<jbyte>h(hlen);e->GetByteArrayRegion(header,0,hlen,h.data());
        auto outfd=dup(fd);must(outfd>=0,"无法创建输出");File out(fdopen(outfd,"wb"),fclose);
        if(!out){close(outfd);throw std::runtime_error("无法打开输出");}
        must(fwrite(h.data(),1,hlen,out.get())==size_t(hlen),"无法写入 DNG 文件头");
        auto cls=e->GetObjectClass(cb);auto method=e->GetMethodID(cls,"keepGoing","(I)Z");must(method,"进度回调无效");
        render(paths,a,ints(e,dx,n),ints(e,dy,n),ints(e,black,4),ints(e,crop,4),out.get(),[&](int p){return bool(e->CallBooleanMethod(cb,method,p))&&!e->ExceptionCheck();});
    }catch(const std::exception&x){err(e,x.what());}
}

