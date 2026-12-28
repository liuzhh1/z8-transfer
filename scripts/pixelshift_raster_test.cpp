// Host test for the exact same reconstruction code linked into the Android JNI library.
#include "../app/src/main/cpp/pixelshift.cpp"
#include <cstdlib>
static int truth(int y,int x,int c){return ((x*19+y*13+x*y*3+c*139)%3500)+17;}
int main(int argc,char**argv){
 try{
  if(argc==4&&!strcmp(argv[1],"decode")){auto r=decodeRaw(argv[2],argv[3]);printf("decoded %.0fx%.0f white %.0f CFA %.0f%.0f%.0f%.0f matrix %.4f WB %.3f\n",r[0],r[1],r[2],r[3],r[4],r[5],r[6],r[11],r[8]);return 0;}
  const std::string root=argc>1?argv[1]:".";const int W=34,H=32;const int cfa[]={0,1,1,2};int tests=0;
  for(int n:{4,8,16,32}){
   int s=n>=16?2:1;std::vector<int> dx,dy,black={512,514,516,518},crop={5,6,17,15};double meta[20]={W,H,4095,0,1,1,2};
   std::vector<std::string>paths;
   for(int i=0;i<n;i++){
    const int place=i%(s==2?16:4);
    const int xshift=place%(2*s),yshift=(place/(2*s))+(i>=4*s*s?2*s:0);
    dx.push_back(xshift);dy.push_back(yshift);
    paths.push_back(root+"/test"+std::to_string(i)+".raw");auto f=file(paths.back().c_str(),"wb");
    for(int y=0;y<H;y++)for(int x=0;x<W;x++){
      int phase=(y%2)*2+x%2,c=cfa[phase],v=truth(y*s+yshift,x*s+xshift,c);
      uint16_t z=uint16_t(black[phase]+v*(4095-black[phase])/4095.);
      fwrite(&z,2,1,f.get());}
   }
   auto output=file((root+"/result").c_str(),"w+b");render(paths,meta,dx,dy,black,crop,output.get(),[](int){return true;});
   rewind(output.get());for(int y=0;y<crop[3]*s;y++)for(int x=0;x<crop[2]*s;x++)for(int c=0;c<3;c++){
    uint16_t actual=0;must(fread(&actual,2,1,output.get())==1,"missing output samples");
    int ref=std::lround(truth(crop[1]*s+y,crop[0]*s+x,c)*65535./4095);
    must(std::abs(int(actual)-ref)<=20,"reconstruction disagrees with sensor target");
   }
   ++tests;bool refused=false;try{std::vector<int>z(n,0);render(paths,meta,z,z,black,crop,output.get(),[](int){return true;});}catch(...){refused=true;}must(refused,"invalid lattice accepted");++tests;
   refused=false;try{render(paths,meta,dx,dy,black,crop,output.get(),[](int){return false;});}catch(...){refused=true;}must(refused,"cancellation ignored");++tests;
  }printf("PASS %d native cases: 4/8/16/32 independent sensor targets, invalid lattices and cancellation.\n",tests);return 0;
 }catch(const std::exception&e){fprintf(stderr,"FAIL: %s\n",e.what());return 1;}
}

