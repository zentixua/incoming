package ua.zentix.incoming.trial;

 import ua.zentix.destruction.law.*; import ua.zentix.base.api.*; import java.nio.file.*; import java.util.*; import java.util.stream.*;
/** Fit of the two laws (peak, impulse) to all Euler cases. args: list of k:n for both */
public final class TrialFit {
 static Map<String,double[]> load(String f)throws Exception{Map<String,double[]> m=new HashMap<>();for(String l:Files.readAllLines(Path.of(DIR,f))){String[] p=l.split(" ");m.put(p[0]+" "+p[1],new double[]{Double.parseDouble(p[2]),Double.parseDouble(p[3])});}return m;}
 /** What docs/design/laws/trial-blast/reference.sh has written. */
 static final String DIR=System.getProperty("reference","docs/design/laws/trial-blast/out"); record Pt(String c,double x,double y,double z,double p,double i){}
 record Sc(String name,OneFront.Land l,double kg,int R,List<Pt> pts){}
 static OneFront.Land land(int hi,int lo,java.util.function.IntBinaryOperator top,Cells at){return new OneFront.Land(){public Stuff at(int x,int y,int z){return at.at(x,y,z);}public int top(int x,int z){return top.applyAsInt(x,z);}public int low(){return lo;}public int high(){return hi;}};}
 static final Stuff F=Stuff.of(Material.FIRM,1);
 public static void main(String[] a)throws Exception{ List<Sc> all=new ArrayList<>();
  for(String s:new String[]{"4 .25 12","4 .5 12","4 1 12","4 2 12","8 .5 8","8 1 8","8 2 8","8 4 8"}){String[] p=s.split(" ");int rw=Integer.parseInt(p[0]);double h=Double.parseDouble(p[1]),w=Double.parseDouble(p[2]);var e=load("w"+rw+"_"+p[1]+".txt");var fr=load("f"+rw+".txt");int R=(int)(rw*w),H=(int)Math.round(h*w);List<Pt> l=new ArrayList<>();
   for(double k:new double[]{.5,1,2,4,8}){double x=Math.round((rw+Math.max(.25,k*h))*4)/4.;for(double z:new double[]{0,.5}){String key=String.format(Locale.ROOT,"%.2f %.2f",x,z);if(!e.containsKey(key)||x*w>13*w-2)continue;boolean cut=rw==4&&h>=1&&x>9;for(int q=0;q<8;q++){double g=Math.PI*2*(q+.3)/8;l.add(new Pt("",Math.round(x*w*Math.cos(g)),(int)(z*w),Math.round(x*w*Math.sin(g)),e.get(key)[0]/fr.get(key)[0],cut?0:e.get(key)[1]/fr.get(key)[1]));}}}
   all.add(new Sc("wall "+s,land(60,-2,(x,z)->{double r=Math.hypot(x,z);return r>=R&&r<R+1.5?H-1:-1;},(x,y,z)->{if(y<0)return Stuff.UNKNOWN;double r=Math.hypot(x,z);return r>=R&&r<R+1.5&&y<H?F:Stuff.AIR;}),w*w*w,(int)(13*w),l));}
  for(int L:new int[]{5,20})for(int g:new int[]{2,8}){double kg=1;int R=40;while(2*Shock.impulse(R,kg)/Shock.peak(R,kg)*343<L)kg*=1.05;var E=Files.readAllLines(Path.of(DIR,"s_"+g+"_"+L+".txt"));var Fr=Files.readAllLines(Path.of(DIR,"s_99_"+L+".txt"));List<Pt> l=new ArrayList<>();
   for(int i=0;i<E.size();i++){String[] p=E.get(i).split(" "),q=Fr.get(i).split(" ");l.add(new Pt("",R+1+Integer.parseInt(p[0]),0,Integer.parseInt(p[1]),Double.parseDouble(p[2])/Double.parseDouble(q[2]),Double.parseDouble(p[3])/Double.parseDouble(q[3])));}
   all.add(new Sc("slit "+g+" L "+L,land(62,-64,(x,z)->x==R&&!(z>=-g/2&&z<g/2)?63:-65,(x,y,z)->x==R&&!(z>=-g/2&&z<g/2)?F:Stuff.AIR),kg,64,l));}
  for(String s:a){String[] p=s.split(":");double k=Double.parseDouble(p[0]),n=Double.parseDouble(p[1]);OneFront.SPREAD_PEAK=OneFront.SPREAD_IMPULSE=k;OneFront.KEEPS_PEAK=OneFront.KEEPS_IMPULSE=n;
   double[][] r=all.parallelStream().map(c->{OneFront f=new OneFront(c.l,0,0,0,c.kg,c.R);f.field((x,y,z,d)->{});double[] e=new double[6];for(Pt q:c.pts){double mp=f.share((int)q.x,(int)q.y,(int)q.z,false),mi=f.share((int)q.x,(int)q.y,(int)q.z,true);double u=Math.log(Math.max(.02,mp)/q.p);e[0]+=u*u;e[4]+=u;e[1]++;if(q.i>0){double v=Math.log(Math.max(.02,mi)/q.i);e[2]+=v*v;e[5]+=v;e[3]++;}}return e;}).toArray(double[][]::new);
   double[] w=new double[4],sl=new double[4];StringBuilder b=new StringBuilder();for(int i=0;i<r.length;i++){double[] t=i<8?w:sl;for(int j=0;j<4;j++)t[j]+=r[i][j];if(a.length<4)b.append(String.format(Locale.ROOT,"  %s: peak rms %.2f mean %+.2f, impulse %.2f %+.2f%n",all.get(i).name,Math.sqrt(r[i][0]/r[i][1]),r[i][4]/r[i][1],Math.sqrt(r[i][2]/r[i][3]),r[i][5]/r[i][3]));}
   System.out.printf(Locale.ROOT,"k %.2f n %.1f | walls peak %.2f imp %.2f | slits peak %.2f imp %.2f%n%s",k,n,Math.sqrt(w[0]/w[1]),Math.sqrt(w[2]/w[3]),Math.sqrt(sl[0]/sl[1]),Math.sqrt(sl[2]/sl[3]),b);}}}
