// Sample stacks (render thread) whose frames contain a given class prefix: top leaf methods, top "first frame of prefix" and whether incoming is inside.
import jdk.jfr.consumer.*; import java.nio.file.*; import java.util.*;
public class Stk { public static void main(String[] a) throws Exception {
  long from=Long.parseLong(a[1]), to=Long.parseLong(a[2]); String pre=a[3]; int n=0, withInc=0; Map<String,Integer> leaf=new HashMap<>(), entry=new HashMap<>(), path=new HashMap<>();
  try(RecordingFile rf=new RecordingFile(Path.of(a[0]))){ while(rf.hasMoreEvents()){ RecordedEvent e=rf.readEvent(); if(!e.getEventType().getName().equals("jdk.ExecutionSample")) continue;
    long ms=e.getStartTime().toEpochMilli(); if(ms<from||ms>to) continue; RecordedThread th=e.getThread("sampledThread"); if(th==null||!"Render thread".equals(th.getJavaName())) continue;
    List<RecordedFrame> fs=e.getStackTrace().getFrames(); int idx=-1; for(int i=fs.size()-1;i>=0;i--) if(fs.get(i).getMethod().getType().getName().startsWith(pre)){idx=i;break;}
    if(idx<0) continue; n++; boolean inc=false; for(int i=0;i<idx;i++) if(fs.get(i).getMethod().getType().getName().startsWith("ua.zentix.incoming")) inc=true; if(inc) withInc++;
    String f=fs.get(0).getMethod().getType().getName()+"."+fs.get(0).getMethod().getName(); leaf.merge(f,1,Integer::sum);
    entry.merge(fs.get(idx).getMethod().getType().getName()+"."+fs.get(idx).getMethod().getName()+" <- "+(idx+1<fs.size()?fs.get(idx+1).getMethod().getType().getName()+"."+fs.get(idx+1).getMethod().getName():""),1,Integer::sum);
    StringBuilder b=new StringBuilder(); for(int i=Math.min(idx,fs.size()-1);i>=Math.max(0,idx-8);i--){ String t=fs.get(i).getMethod().getType().getName(); b.append(t.substring(t.lastIndexOf('.')+1)).append('.').append(fs.get(i).getMethod().getName()).append(" > "); } path.merge(b.toString(),1,Integer::sum);
  }}
  System.out.printf("%s: %d samples, %d with incoming frames below it%n",pre,n,withInc);
  for(Map<String,Integer> m:List.of(entry,leaf,path)){ System.out.println("--"); m.entrySet().stream().sorted((x,y)->y.getValue()-x.getValue()).limit(12).forEach(x->System.out.printf("  %6d  %s%n",x.getValue(),x.getKey())); }
}}
