// Per-class: (1) owner mod of each render-thread sample = outermost frame outside vanilla/loader/java; (2) inclusive shares of a given method list.
import jdk.jfr.consumer.*; import java.nio.file.*; import java.util.*;
public class Own {
  static Set<String> RT=Set.of("main","Render thread");
  static boolean base(String t){ return t.startsWith("net.minecraft.")||t.startsWith("com.mojang.")||t.startsWith("java.")||t.startsWith("jdk.")||t.startsWith("sun.")||t.startsWith("net.neoforged.")||t.startsWith("org.lwjgl.")||t.startsWith("cpw.")||t.startsWith("it.unimi")||t.startsWith("com.google")||t.startsWith("org.joml")||t.contains("$$Lambda")||t.startsWith("net.minecraftforge"); }
  static String owner(String t){ String[] p=t.split("\\."); if(p.length<3) return t; if(t.startsWith("ua.zentix.incoming.")) return "incoming."+p[3]; return p[0]+"."+p[1]+(p[0].equals("net")||p[0].equals("com")||p[0].equals("dev")||p[0].equals("me")||p[0].equals("io")?"."+p[2]:""); }
  public static void main(String[] a) throws Exception {
    long from=Long.parseLong(a[2]), to=Long.parseLong(a[3]); List<String> want=List.of(a[4].split(","));
    Map<Long,String> cls=new HashMap<>(); Map<String,double[]> ft=new TreeMap<>();
    for(String l:Files.readAllLines(Path.of(a[1]))){ if(l.startsWith("utc"))continue; String[] s=l.split(",",-1); if(!s[6].equals("1"))continue;
      long t=Long.parseLong(s[0]); if(t<from||t>to) continue; int fps=Integer.parseInt(s[1]); double p50=Double.parseDouble(s[2]);
      String c=(fps>=14&&fps<=16&&p50>65.5&&p50<67.5)?"idle15":fps<30?"low<30":fps<50?"mid30-50":"good>=50"; cls.put(t/1000-1,c); double[] f=ft.computeIfAbsent(c,x->new double[2]); f[0]+=fps; f[1]++; }
    Map<String,Map<String,Integer>> own=new TreeMap<>(), inc=new TreeMap<>(), tickOwn=new TreeMap<>(); Map<String,Integer> tot=new TreeMap<>(); Map<String,double[]> cpu=new TreeMap<>();
    try(RecordingFile rf=new RecordingFile(Path.of(a[0]))){ while(rf.hasMoreEvents()){ RecordedEvent e=rf.readEvent(); String n=e.getEventType().getName();
      long ms=e.getStartTime().toEpochMilli(); if(ms<from||ms>to) continue; String c=cls.get(ms/1000); if(c==null) continue;
      if(n.equals("jdk.ThreadCPULoad")){ RecordedThread th=e.getThread("eventThread"); if(th==null||!RT.contains(th.getJavaName())) continue; double[] v=cpu.computeIfAbsent(c,x->new double[2]); v[0]+=e.getFloat("user")+e.getFloat("system"); v[1]++; continue; }
      if(!n.equals("jdk.ExecutionSample")&&!n.equals("jdk.NativeMethodSample")) continue;
      RecordedThread th=e.getThread("sampledThread"); if(th==null||!RT.contains(th.getJavaName())) continue; RecordedStackTrace st=e.getStackTrace(); if(st==null) continue;
      List<RecordedFrame> fs=st.getFrames(); tot.merge(c,1,Integer::sum);
      String o=null; boolean tick=false; for(int i=fs.size()-1;i>=0;i--){ String t=fs.get(i).getMethod().getType().getName(); String k=t.substring(t.lastIndexOf('.')+1)+"."+fs.get(i).getMethod().getName(); if(k.startsWith("Minecraft.tick")) tick=true; if(o==null&&!base(t)) o=owner(t); }
      if(o==null){ RecordedFrame f=fs.get(0); String t=f.getMethod().getType().getName(); o=n.equals("jdk.NativeMethodSample")?"native:"+t.substring(t.lastIndexOf('.')+1)+"."+f.getMethod().getName():"vanilla:"+(t.startsWith("net.minecraft.client.renderer")?"renderer":t.startsWith("net.minecraft.world.level.lighting")?"light":t.startsWith("net.minecraft.client.multiplayer")?"multiplayer":t.startsWith("net.minecraft.client.particle")?"particle":t.startsWith("net.minecraft.world.entity")||t.startsWith("net.minecraft.client.renderer.entity")?"entity":"other"); }
      own.computeIfAbsent(c,x->new HashMap<>()).merge(o,1,Integer::sum); if(tick) tickOwn.computeIfAbsent(c,x->new HashMap<>()).merge(o,1,Integer::sum);
      Set<String> seen=new HashSet<>(); for(RecordedFrame f:fs){ String t=f.getMethod().getType().getName(); String k=t.substring(t.lastIndexOf('.')+1)+"."+f.getMethod().getName(); if(want.contains(k)) seen.add(k);} 
      Map<String,Integer> m=inc.computeIfAbsent(c,x->new HashMap<>()); for(String k:seen) m.merge(k,1,Integer::sum);
    }}
    for(String c:tot.keySet()){ double[] f=ft.get(c); double fms=1000/(f[0]/f[1]); double[] u=cpu.getOrDefault(c,new double[]{0,1}); double load=16*u[0]/u[1]; double k=load*fms/tot.get(c);
      System.out.printf("%n===== %s: %.1f ms/frame, render thread busy %.0f%%, samples %d%n-- owner (outermost non-vanilla frame), ms/frame%n",c,fms,100*load,tot.get(c));
      own.get(c).entrySet().stream().sorted((x,y)->y.getValue()-x.getValue()).limit(30).forEach(e->System.out.printf("  %5.1f%% %6.2f ms  %s%n",100.0*e.getValue()/tot.get(c),e.getValue()*k,e.getKey()));
      System.out.println("-- inside Minecraft.tick, by owner"); tickOwn.getOrDefault(c,Map.of()).entrySet().stream().sorted((x,y)->y.getValue()-x.getValue()).limit(15).forEach(e->System.out.printf("  %5.1f%% %6.2f ms  %s%n",100.0*e.getValue()/tot.get(c),e.getValue()*k,e.getKey()));
      System.out.println("-- inclusive, chosen methods"); for(String w:want){ int v=inc.get(c).getOrDefault(w,0); System.out.printf("  %5.2f%% %6.2f ms  %s%n",100.0*v/tot.get(c),v*k,w);} }
  }
}
