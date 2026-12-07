// Render-thread ("main") JFR analysis keyed by osdiag frames.csv seconds.
// usage: java Rt.java recording.jfr frames.csv fromUtcMs toUtcMs
import jdk.jfr.consumer.*; import java.nio.file.*; import java.util.*; import java.io.*;
public class Rt { static Set<String> RT=Set.of("main","Render thread");
  static Map<Long,String> cls=new HashMap<>();
  static Map<String,Map<String,Integer>> leafPkg=new TreeMap<>(), ourEntry=new TreeMap<>(), ourLeaf=new TreeMap<>(), nat=new TreeMap<>(), top=new TreeMap<>();
  static Map<String,int[]> count=new TreeMap<>(); // java, native
  static Map<String,double[]> cpu=new TreeMap<>(); // user,sys,n
  static void inc(Map<String,Map<String,Integer>> m,String c,String k){m.computeIfAbsent(c,x->new HashMap<>()).merge(k,1,Integer::sum);}
  static String pkg(String c){
    String[][] P={{"ua.zentix.incoming.","incoming"},{"net.caffeinemc.","sodium"},{"me.jellysquid.","sodium"},{"me.cortex.voxy","voxy"},{"org.lwjgl.","lwjgl(GL/GLFW call)"},{"com.mojang.blaze3d","blaze3d"},
      {"net.minecraft.client.renderer.","mc.renderer"},{"net.minecraft.client.particle","mc.particle"},{"net.minecraft.world.level.lighting","mc.light"},{"net.minecraft.client.multiplayer","mc.multiplayer"},{"net.minecraft.client.gui","mc.gui"},{"net.minecraft.","mc.other"},
      {"dev.ryanhcode.sable","sable"},{"foundry.veil","veil"},{"dev.engine_room.flywheel","flywheel"},{"com.simibubi.create","create"},{"net.irisshaders","iris"},{"xaero","xaero"},{"net.raphimc.immediatelyfast","immediatelyfast"},{"com.github.","github.*"},
      {"java.","java"},{"jdk.","java"},{"sun.","java"},{"it.unimi","fastutil"},{"net.neoforged","neoforge"},{"gg.essential","essential"},{"com.moulberry.flashback","flashback"},{"net.mehvahdjukaar","moonlight/vista"},{"dev.lambdaurora","lambdynlights"},{"toni.","toni(lattice/transition)"}};
    for(String[] p:P) if(c.startsWith(p[0])) return p[1];
    int i=c.indexOf('.'); i=i<0?-1:c.indexOf('.',i+1); return i<0?c:c.substring(0,i);
  }
  static String fr(RecordedFrame f){String c=f.getMethod().getType().getName(); int d=c.lastIndexOf('.'); return c.substring(d+1)+"."+f.getMethod().getName();}
  public static void main(String[] a) throws Exception {
    long from=Long.parseLong(a[2]), to=Long.parseLong(a[3]);
    for(String l:Files.readAllLines(Path.of(a[1]))){ if(l.startsWith("utc"))continue; String[] s=l.split(",",-1);
      if(!s[6].equals("1")) continue; long t=Long.parseLong(s[0])/1000; int fps=Integer.parseInt(s[1]); double p50=Double.parseDouble(s[2]);
      String c; if(fps>=14&&fps<=16&&p50>65.5&&p50<67.5) c="idle15"; else if(fps<30) c="low<30"; else if(fps<50) c="mid30-50"; else c="good>=50";
      cls.put(t,c); cls.put(t-1,cls.getOrDefault(t-1,c)); }
    try(RecordingFile rf=new RecordingFile(Path.of(a[0]))){ while(rf.hasMoreEvents()){ RecordedEvent e=rf.readEvent(); String n=e.getEventType().getName();
      long ms=e.getStartTime().toEpochMilli(); if(ms<from||ms>to) continue; String c=cls.get(ms/1000); if(c==null) continue;
      if(n.equals("jdk.ThreadCPULoad")){ RecordedThread th=e.getThread("eventThread"); if(th==null||!RT.contains(th.getJavaName())) continue;
        double[] v=cpu.computeIfAbsent(c,x->new double[3]); v[0]+=e.getFloat("user"); v[1]+=e.getFloat("system"); v[2]++; continue;}
      boolean ex=n.equals("jdk.ExecutionSample"), na=n.equals("jdk.NativeMethodSample"); if(!ex&&!na) continue;
      RecordedThread th=e.getThread("sampledThread"); if(th==null||!RT.contains(th.getJavaName())) continue;
      RecordedStackTrace st=e.getStackTrace(); if(st==null) continue; List<RecordedFrame> fs=st.getFrames(); if(fs.isEmpty()) continue;
      count.computeIfAbsent(c,x->new int[2])[ex?0:1]++;
      String leaf=fs.get(0).getMethod().getType().getName();
      if(na){ // the native call and the nearest non-lwjgl caller
        String caller="?"; for(RecordedFrame f:fs){String t=f.getMethod().getType().getName(); if(!t.startsWith("org.lwjgl")){caller=fr(f);break;}}
        inc(nat,c,fr(fs.get(0))+" <- "+caller); }
      inc(leafPkg,c,(na?"native: ":"")+pkg(leaf));
      String entry=null, ol=null; for(int i=fs.size()-1;i>=0;i--){String t=fs.get(i).getMethod().getType().getName(); if(t.startsWith("ua.zentix.incoming.")){ if(entry==null) entry=fr(fs.get(i)); ol=fr(fs.get(i));}}
      if(entry!=null){ inc(ourEntry,c,entry); inc(ourLeaf,c,ol+(na?" [native]":"")); }
      // top-level phase: frame under GameRenderer/LevelRenderer
      String ph="other"; for(int i=fs.size()-1;i>=0;i--){String f=fr(fs.get(i)); if(f.startsWith("LevelRenderer.")||f.startsWith("GameRenderer.render")&&!f.equals("GameRenderer.render")||f.startsWith("Minecraft.tick")||f.startsWith("RenderSystem.flipFrame")||f.startsWith("Window.updateDisplay")||f.startsWith("Gui.render")||f.startsWith("ClientLevel.tick")){ph=f; if(!f.startsWith("GameRenderer"))break;}}
      inc(top,c,ph);
    }}
    for(String c:count.keySet()){ int[] k=count.get(c); double[] u=cpu.getOrDefault(c,new double[3]);
      System.out.printf("%n===== %s: samples java %d native %d; render thread CPU user %.1f%% sys %.1f%% (n=%d, share of one core x16 cpus)%n",c,k[0],k[1],u[2]>0?100*16*u[0]/u[2]:0,u[2]>0?100*16*u[1]/u[2]:0,(int)u[2]);
      dump("leaf package",leafPkg.get(c),k[0]+k[1],25); dump("phase",top.get(c),k[0]+k[1],20); dump("incoming entry (outermost)",ourEntry.get(c),k[0]+k[1],25); dump("incoming innermost",ourLeaf.get(c),k[0]+k[1],30); dump("native leaf <- caller",nat.get(c),k[0]+k[1],15);}
  }
  static void dump(String t,Map<String,Integer> m,int tot,int n){ if(m==null)return; System.out.println("-- "+t); m.entrySet().stream().sorted((x,y)->y.getValue()-x.getValue()).limit(n).forEach(e->System.out.printf("  %5.1f%% %6d  %s%n",100.0*e.getValue()/tot,e.getValue(),e.getKey()));}
}
