import jdk.jfr.consumer.*; import java.nio.file.*; import java.util.*;
public class Win { public static void main(String[] a) throws Exception { long from=Long.parseLong(a[1]), to=Long.parseLong(a[2]); Map<String,Integer> p=new HashMap<>(); int n=0; Map<String,Integer> ev=new TreeMap<>();
  try(RecordingFile rf=new RecordingFile(Path.of(a[0]))){ while(rf.hasMoreEvents()){ RecordedEvent e=rf.readEvent(); long ms=e.getStartTime().toEpochMilli(); if(ms<from||ms>to) continue; String nm=e.getEventType().getName();
    if(nm.startsWith("jdk.GC")||nm.equals("jdk.GarbageCollection")||nm.equals("jdk.SafepointBegin")||nm.equals("jdk.Deoptimization")) ev.merge(nm,1,Integer::sum);
    if(nm.equals("jdk.GarbageCollection")) System.out.println("GC "+e.getString("name")+" pause "+e.getDuration("longestPause").toMillis()+" ms sum "+e.getDuration("sumOfPauses").toMillis());
    if(!nm.equals("jdk.ExecutionSample")&&!nm.equals("jdk.NativeMethodSample")) continue; RecordedThread th=e.getThread("sampledThread"); if(th==null||!"Render thread".equals(th.getJavaName())) continue; n++;
    List<RecordedFrame> fs=e.getStackTrace().getFrames(); StringBuilder b=new StringBuilder(); for(int i=Math.min(fs.size()-1,30);i>=0;i--){ String t=fs.get(i).getMethod().getType().getName(); if(t.startsWith("net.minecraft.client.main")||t.startsWith("java.")) continue; b.append(t.substring(t.lastIndexOf('.')+1)).append('.').append(fs.get(i).getMethod().getName()).append(" > ");}
    String s=b.toString(); p.merge(s.length()>600?s.substring(s.length()-600):s,1,Integer::sum); }}
  System.out.println(n+" samples "+ev); p.entrySet().stream().sorted((x,y)->y.getValue()-x.getValue()).limit(6).forEach(x->System.out.println(x.getValue()+"  "+x.getKey()));
}}
