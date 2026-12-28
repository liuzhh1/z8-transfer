import com.liuzh.z8transfer.pixelshift.*;
import java.util.*;
import java.io.*;
public class Round {
  public static void main(String[] args) throws Exception {
    List<ShiftMeta> sequence=new ArrayList<>(); for(int i:new int[]{3,1,4,2})sequence.add(ShiftMeta.Companion.read(new File("tests-out/phase"+i+".test-tiff")));
    List<Integer> ord=ShiftMeta.Companion.verify(sequence); if(!ord.equals(List.of(1,3,0,2)))throw new AssertionError();
    System.out.println("PASS MakerNote header fixture shuffled -> 4 sorted frames, ISO/exposure/CFA, crop, offsets");
    double[] raw=ShiftNative.INSTANCE.unpack("downloads/Z8-ordinary-lossless.NEF","tests-out/ordinary.raw");
    ShiftMeta first=sequence.get(ord.get(0));int[] dx=new int[4],dy=new int[4],black=first.getBlack().stream().mapToInt(i->i).toArray(),crop=first.getCrop().stream().mapToInt(i->i).toArray();
    for(int i=0;i<ord.size();i++){dx[i]=sequence.get(ord.get(i)).getDx();dy[i]=sequence.get(ord.get(i)).getDy();}
    byte[] header=LinearDngKt.dngHeader(crop[2],crop[3],first.getOrientation(),raw);
    var f=new File("tests-out/fixture-linear.dng");
    try (var dest=new FileOutputStream(f)){var p=FileDescriptor.class.getDeclaredField("fd");p.setAccessible(true);
       ShiftNative.INSTANCE.raster(Collections.nCopies(4,"tests-out/ordinary.raw").toArray(new String[0]),raw,dx,dy,black,crop,p.getInt(dest.getFD()),header,pct->true);}
    if(f.length()!=header.length+6L*8256*5504)throw new AssertionError("size");
    System.out.println("PASS real Z8 NEF decode + synthetic phase set -> linear DNG "+f.length()+" bytes (not a real pixel-shift set)");
  }
}
