// Inclusive render-thread JFR shares per method (each method once per sample), by frames.csv class; also ms/frame estimate.
// usage: java Inc.java recording.jfr frames.csv fromUtcMs toUtcMs [perMinuteMethodsCsv]
import jdk.jfr.consumer.*; import java.nio.file.*; import java.util.*;
public class Inc {
  static Set<String> RT=Set.of("main","Render thread");
  public static void main(String[] a) throws Exception {
    long from=Long.parseLong(a[2]), to=Long.parseLong(a[3]);
    Map<Long,String> cls=new HashMap<>(); Map<String,double[]> ft=new TreeMap<>(); // sum frames, seconds
    for(String l:Files.readAllLines(Path.of(a[1]))){ if(l.startsWith("utc"))continue; String[] s=l.split(",",-1); if(!s[6].equals("1"))continue;
      long t=Long.parseLong(s[0]); if(t<from||t>to) continue; int fps=Integer.parseInt(s[1]); double p50=Double.parseDouble(s[2]);
      String c= (fps>=14&&fps<=16&&p50>65.5&&p50<67.5)?"idle15":fps<30?"low<30":fps<50?"mid30-50":"good>=50";
      cls.put(t/1000-1,c); double[] f=ft.computeIfAbsent(c,x->new double[2]); f[0]+=fps; f[1]++; }
    // frames.csv row at t covers the second before t
    String[] mins=a.length>4?a[4].split(","):new String[0];
    Map<String,Map<String,Integer>> inc=new TreeMap<>(); Map<String,Integer> tot=new TreeMap<>(); Map<String,double[]> cpu=new TreeMap<>();
    TreeMap<String,int[]> perMin=new TreeMap<>();
    try(RecordingFile rf=new RecordingFile(Path.of(a[0]))){ while(rf.hasMoreEvents()){ RecordedEvent e=rf.readEvent(); String n=e.getEventType().getName();
      long ms=e.getStartTime().toEpochMilli(); if(ms<from||ms>to) continue; String c=cls.get(ms/1000); if(c==null) continue;
      if(n.equals("jdk.ThreadCPULoad")){ RecordedThread th=e.getThread("eventThread"); if(th==null||!RT.contains(th.getJavaName())) continue;
        double[] v=cpu.computeIfAbsent(c,x->new double[2]); v[0]+=e.getFloat("user")+e.getFloat("system"); v[1]++; continue; }
      if(!n.equals("jdk.ExecutionSample")&&!n.equals("jdk.NativeMethodSample")) continue;
      RecordedThread th=e.getThread("sampledThread"); if(th==null||!RT.contains(th.getJavaName())) continue;
      RecordedStackTrace st=e.getStackTrace(); if(st==null) continue;
      tot.merge(c,1,Integer::sum); Set<String> seen=new HashSet<>(); boolean ours=false;
      for(RecordedFrame f:st.getFrames()){ String t=f.getMethod().getType().getName(); String k=t.substring(t.lastIndexOf('.')+1)+"."+f.getMethod().getName();
        if(t.startsWith("ua.zentix.incoming.")){ ours=true; if(!t.contains("$$Lambda")) seen.add(k);} else if(k.startsWith("LevelRenderer.renderLevel")||k.startsWith("Minecraft.tick")||k.equals("ClientLevel.tickEntities")||k.startsWith("SodiumWorldRenderer")||k.startsWith("RenderSectionManager.")||k.startsWith("ParticleEngine.")||k.startsWith("EntityRenderDispatcher.render")||k.startsWith("LevelRenderer.renderEntity")||k.startsWith("ClientChunkCache")||k.startsWith("LevelLightEngine")||k.startsWith("RenderSystem.flipFrame")||k.startsWith("RenderSystem.limitDisplayFPS")||t.startsWith("me.cortex.voxy")&&k.contains("render")) seen.add("[mc] "+k); }
      if(ours) seen.add("== any Incoming frame");
      Map<String,Integer> m=inc.computeIfAbsent(c,x->new HashMap<>()); for(String k:seen) m.merge(k,1,Integer::sum);
      if(mins.length>0){ String key=java.time.LocalTime.ofInstant(e.getStartTime(),java.time.ZoneOffset.ofHours(1)).toString().substring(0,5);
        int[] v=perMin.computeIfAbsent(key,x->new int[mins.length+1]); v[0]++; for(int i=0;i<mins.length;i++) if(seen.contains(mins[i])) v[i+1]++; }
    }}
    for(String c:tot.keySet()){ double[] f=ft.get(c); double fps=f[0]/f[1]; double[] u=cpu.getOrDefault(c,new double[]{0,1}); double load=16*u[0]/u[1];
      double frameMs=1000/fps; System.out.printf("%n===== %s: %d s, mean fps %.1f (%.1f ms/frame), render thread busy %.0f%%, samples %d; ms/frame = share x busy x frame%n",c,(int)f[1],fps,frameMs,100*load,tot.get(c));
      inc.get(c).entrySet().stream().sorted((x,y)->y.getValue()-x.getValue()).limit(70).forEach(e->{double sh=(double)e.getValue()/tot.get(c); System.out.printf("  %5.1f%%  %6.2f ms  %s%n",100*sh,sh*load*frameMs,e.getKey());}); }
    if(mins.length>0){ System.out.println("\nper minute, share of render-thread samples:\nmin samples "+String.join(" ",mins));
      perMin.forEach((k,v)->{ StringBuilder b=new StringBuilder(k+" "+v[0]); for(int i=1;i<v.length;i++) b.append(String.format(" %.0f%%",100.0*v[i]/v[0])); System.out.println(b);}); }
  }
}
