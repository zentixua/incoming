// Inclusive shares split by primary view vs Vista live feed (LiveFeedTexture on the stack), per frames.csv class.
import jdk.jfr.consumer.*; import java.nio.file.*; import java.util.*;
public class Split { public static void main(String[] a) throws Exception {
  long from=Long.parseLong(a[2]), to=Long.parseLong(a[3]); List<String> want=List.of(a[4].split(","));
  Map<Long,String> cls=new HashMap<>(); Map<String,double[]> ft=new TreeMap<>();
  for(String l:Files.readAllLines(Path.of(a[1]))){ if(l.startsWith("utc"))continue; String[] s=l.split(",",-1); if(!s[6].equals("1"))continue;
    long t=Long.parseLong(s[0]); if(t<from||t>to) continue; int fps=Integer.parseInt(s[1]); double p50=Double.parseDouble(s[2]);
    String c=(fps>=14&&fps<=16&&p50>65.5&&p50<67.5)?"idle15":fps<30?"low<30":fps<50?"mid30-50":"good>=50"; cls.put(t/1000-1,c); double[] f=ft.computeIfAbsent(c,x->new double[2]); f[0]+=fps; f[1]++; }
  Map<String,int[]> tot=new TreeMap<>(); Map<String,Map<String,int[]>> inc=new TreeMap<>(); Map<String,double[]> cpu=new TreeMap<>();
  try(RecordingFile rf=new RecordingFile(Path.of(a[0]))){ while(rf.hasMoreEvents()){ RecordedEvent e=rf.readEvent(); String n=e.getEventType().getName();
    long ms=e.getStartTime().toEpochMilli(); if(ms<from||ms>to) continue; String c=cls.get(ms/1000); if(c==null) continue;
    if(n.equals("jdk.ThreadCPULoad")){ RecordedThread th=e.getThread("eventThread"); if(th==null||!"Render thread".equals(th.getJavaName())) continue; double[] v=cpu.computeIfAbsent(c,x->new double[2]); v[0]+=e.getFloat("user")+e.getFloat("system"); v[1]++; continue; }
    if(!n.equals("jdk.ExecutionSample")&&!n.equals("jdk.NativeMethodSample")) continue; RecordedThread th=e.getThread("sampledThread"); if(th==null||!"Render thread".equals(th.getJavaName())) continue;
    List<RecordedFrame> fs=e.getStackTrace().getFrames(); boolean feed=false; Set<String> seen=new HashSet<>();
    for(RecordedFrame f:fs){ String t=f.getMethod().getType().getName(); String k=t.substring(t.lastIndexOf('.')+1)+"."+f.getMethod().getName(); if(t.endsWith("LiveFeedTexture")) feed=true; if(want.contains(k)) seen.add(k); if(t.startsWith("ua.zentix.incoming")) seen.add("any Incoming"); }
    seen.add("all"); int[] tt=tot.computeIfAbsent(c,x->new int[2]); tt[feed?1:0]++;
    Map<String,int[]> m=inc.computeIfAbsent(c,x->new HashMap<>()); for(String k:seen) m.computeIfAbsent(k,x->new int[2])[feed?1:0]++;
  }}
  for(String c:tot.keySet()){ double[] f=ft.get(c); double fms=1000/(f[0]/f[1]); double[] u=cpu.get(c); double load=16*u[0]/u[1]; int all=tot.get(c)[0]+tot.get(c)[1]; double k=load*fms/all;
    System.out.printf("%n===== %s: %.1f ms/frame, busy %.0f%% | ms/frame in the player's view | in Vista TV feeds%n",c,fms,100*load);
    List<String> keys=new ArrayList<>(List.of("all","any Incoming")); keys.addAll(want);
    for(String w:keys){ int[] v=inc.get(c).getOrDefault(w,new int[2]); System.out.printf("  %-30s %6.2f   %6.2f%n",w,v[0]*k,v[1]*k);} }
}}
