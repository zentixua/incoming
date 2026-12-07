// Per-minute (Warsaw) render-thread ms per frame by part, from JFR samples x ThreadCPULoad x frames.csv frame time.
import jdk.jfr.consumer.*; import java.nio.file.*; import java.util.*; import java.time.*;
public class Minute { public static void main(String[] a) throws Exception {
  long from=Long.parseLong(a[2]), to=Long.parseLong(a[3]); String[] want=a[4].split(",");
  ZoneOffset z=ZoneOffset.ofHours(1); TreeMap<String,double[]> fr=new TreeMap<>(); // frames, seconds
  for(String l:Files.readAllLines(Path.of(a[1]))){ if(l.startsWith("utc"))continue; String[] s=l.split(",",-1); if(!s[6].equals("1"))continue; long t=Long.parseLong(s[0]); if(t<from||t>to) continue;
    String k=LocalTime.ofInstant(Instant.ofEpochMilli(t-1000),z).toString().substring(0,5); double[] v=fr.computeIfAbsent(k,x->new double[2]); v[0]+=Integer.parseInt(s[1]); v[1]++; }
  TreeMap<String,int[]> cnt=new TreeMap<>(); TreeMap<String,double[]> cpu=new TreeMap<>();
  try(RecordingFile rf=new RecordingFile(Path.of(a[0]))){ while(rf.hasMoreEvents()){ RecordedEvent e=rf.readEvent(); String n=e.getEventType().getName(); long ms=e.getStartTime().toEpochMilli(); if(ms<from||ms>to) continue;
    String k=LocalTime.ofInstant(e.getStartTime(),z).toString().substring(0,5);
    if(n.equals("jdk.ThreadCPULoad")){ RecordedThread th=e.getThread("eventThread"); if(th==null||!"Render thread".equals(th.getJavaName())) continue; double[] v=cpu.computeIfAbsent(k,x->new double[2]); v[0]+=e.getFloat("user")+e.getFloat("system"); v[1]++; continue;}
    if(!n.equals("jdk.ExecutionSample")&&!n.equals("jdk.NativeMethodSample")) continue; RecordedThread th=e.getThread("sampledThread"); if(th==null||!"Render thread".equals(th.getJavaName())) continue;
    Set<String> seen=new HashSet<>(); boolean feed=false, inc=false;
    for(RecordedFrame f:e.getStackTrace().getFrames()){ String t=f.getMethod().getType().getName(); seen.add(t.substring(t.lastIndexOf('.')+1)+"."+f.getMethod().getName()); if(t.endsWith("LiveFeedTexture")) feed=true; if(t.startsWith("ua.zentix.incoming")) inc=true; }
    int[] c=cnt.computeIfAbsent(k,x->new int[want.length+3]); c[0]++; if(inc&&!feed) c[1]++; if(inc&&feed) c[2]++;
    for(int i=0;i<want.length;i++) if(seen.contains(want[i])&&!feed) c[i+3]++; }}
  System.out.print("min,fps,frame_ms,rt_busy,incoming_view_ms,incoming_feeds_ms"); for(String w:want) System.out.print(","+w+"_ms"); System.out.println();
  for(String k:fr.keySet()){ double[] f=fr.get(k); int[] c=cnt.get(k); double[] u=cpu.get(k); if(c==null||u==null||f[0]==0) continue; double fps=f[0]/f[1], fms=1000/fps, load=Math.min(1,16*u[0]/u[1]), q=load*fms/c[0];
    StringBuilder b=new StringBuilder(String.format(Locale.ROOT,"%s,%.0f,%.1f,%.0f%%,%.1f,%.1f",k,fps,fms,100*load,c[1]*q,c[2]*q)); for(int i=0;i<want.length;i++) b.append(String.format(Locale.ROOT,",%.1f",c[i+3]*q)); System.out.println(b); }
}}
