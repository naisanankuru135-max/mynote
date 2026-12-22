import com.mynote.app.ui.editor.*;
import java.util.*;
public class MyNoteSoak {
  public static void main(String[] args) throws Exception {
    var metrics = new ArrayList<PageStripMetric>();
    for (int i=0;i<10000;i++) metrics.add(new PageStripMetric(i,Integer.toString(i),i*1024f,768,1000,0f,false));
    long start = System.nanoTime(), count=0;
    var old = new ArrayDeque<List<Integer>>();
    long[] editNs=new long[10000], lookupNs=new long[10000];
    long seconds = Long.parseLong(args[0]);
    do {
      List<Integer> data = Collections.emptyList();
      old.clear();
      for (int i=0;i<10000;i++) {
        long a=System.nanoTime();
        data = InkChunks.Companion.append(data, Collections.singletonList(i));
        editNs[i]=System.nanoTime()-a;
        old.addLast(data);
        if (old.size()>25) old.removeFirst();
        if (old.getFirst().get(old.getFirst().size()-1)!=Math.max(0,i-24)) throw new AssertionError("snapshot");
        int page=(int)((count*31L)%10000L);
        float y=page*1024f;
        a=System.nanoTime();
        var range=VerticalStripLayout.INSTANCE.visiblePageIndices(metrics,y,y+1800f,1);
        lookupNs[i]=System.nanoTime()-a;
        if (!range.contains(page)) throw new AssertionError("page");
        count++;
      }
      if(data.size()!=10000 || data.get(9999)!=9999 || data.get(127)!=127) throw new AssertionError("size");
      Thread.sleep(45);
    } while(System.nanoTime()-start < seconds*1000000000L);
    Arrays.sort(editNs);
    Arrays.sort(lookupNs);
    System.out.println("last round append_p95_ns="+editNs[9499]+" viewport_p95_ns="+lookupNs[9499]);
    System.out.println("PASS edits="+count+" viewportUpdates="+count+" liveSnapshots="+old.size()+" elapsedMs="+((System.nanoTime()-start)/1000000)+" maxHeap="+Runtime.getRuntime().maxMemory());
  }
}
