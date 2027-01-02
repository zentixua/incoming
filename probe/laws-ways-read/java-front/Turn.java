package front;
import java.util.*;
final class Turn {
  public static void main(String[] a){ int n=Integer.parseInt(a[0]); long seed=Long.parseLong(a[1]); int ks=a.length>2?Integer.parseInt(a[2]):-1;
   for(int j=0;j<n;j++){ Random r=new Random(seed*7919+j); int kind=ks<0?j%5:ks; S s=S.draw(r,kind); int reach=j%7==0?1+r.nextInt(4):8+r.nextInt(50); double kg=Math.pow(10,r.nextDouble()*4-.5); int cy=r.nextInt(9)==0?r.nextInt(30)-4:0;
    OneFront[] f=new OneFront[8]; List<Set<String>> g=new ArrayList<>(); long t0=System.nanoTime();
    for(int k=0;k<8;k++){ S t=new S(s,k); t.g=s.g; f[k]=new OneFront(t,0,cy,0,OneFront.Wave.tnt(kg),reach); Set<String> h=new HashSet<>(); int kk=k; f[k].field((x,y,z,q)->{int[] p=S.back(kk,x,z);h.add(p[0]+" "+y+" "+p[1]);}); g.add(h);}
    double ms=(System.nanoTime()-t0)/8e6; double[] w=new double[6]; String[] at=new String[6]; int sw=0,neg=0,nan=0,ways=0;
    for(int x=-reach;x<=reach;x++)for(int z=-reach;z<=reach;z++)for(int y=Math.max(-reach,s.low-cy);y<=Math.min(reach,s.high+2-cy);y++){ if(s.at(x,y+cy,z).solid())continue;
      double[] o=null; double sec0=0; for(int k=0;k<8;k++){ int[] p=S.turn(k,x,z); int px=p[0],py=y+cy,pz=p[1]; double sec=f[k].seconds(px,py,pz);
        int[] d=S.turn(k,1,0), e=S.turn(k,0,1);
        double[] v={f[k].open(px,py,pz,false),f[k].share(px,py,pz,false),f[k].share(px,py,pz,true),sec,f[k].onto(px,py,pz,d[0],0,d[1]),f[k].onto(px,py,pz,e[0],0,e[1])};
        for(double q:v) if(q!=q||Double.isInfinite(q)) nan++; if(k==0){o=v; if(sec>=0)ways++; continue;}
        if((sec<0)!=(o[3]<0)) {sw++; }
        for(int q=0;q<6;q++){ double df=Math.abs(v[q]-o[q]); if(q==3&&(sec<0)!=(o[3]<0)) df=0; if(q==1||q==2) df/=Math.max(.01,o[q]); if(df>w[q]){w[q]=df;at[q]=x+","+y+","+z+" turn "+k+" "+o[q]+" / "+v[q];}} } }
    int gd=0; for(int k=1;k<8;k++){ Set<String> q=new HashSet<>(g.get(k)); q.removeAll(g.get(0)); gd=Math.max(gd,q.size()); q=new HashSet<>(g.get(0)); q.removeAll(g.get(k)); gd=Math.max(gd,q.size()); }
    boolean bad=w[1]>1e-3||w[2]>1e-3||w[4]>1e-2||w[5]>1e-2||gd>0||nan>0;
    System.out.printf(Locale.ROOT,"%d %s reach %d cy %d kg %.1f ways %d ms %.0f: open %.1e share %.1e late %.1e sec %.1e onto %.1e %.1e switch %d nan %d gone %d of %d %s%n",j,s.name,reach,cy,kg,ways,ms,w[0],w[1],w[2],w[3],w[4],w[5],sw,nan,gd,g.get(0).size(),bad?" share "+at[1]+" | onto "+at[4]:"");
   } } }
