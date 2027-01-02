package ua.zentix.destruction.law;
import java.util.*;
import java.util.concurrent.*;
import ua.zentix.base.api.Material;
final class Hund {
    static final int W=8,D=8,ST=20;
    static Stuff[][][] g=new Stuff[200][20][200];
    static void put(int x,int y,int z,Stuff s){g[x+20][y+4][z+20]=s;}
    static void box(int a,int b,int c,int d,int e,int f,Stuff s){for(int x=a;x<=d;x++)for(int y=b;y<=e;y++)for(int z=c;z<=f;z++)put(x,y,z,s);}
    static Stuff S(Material m){return Stuff.of(m,1).even();}
    public static void main(String[] a) throws Exception {
        int threads=Integer.parseInt(a[0]), charges=Integer.parseInt(a[1]);
        for(var x:g)for(var y:x)Arrays.fill(y,Stuff.AIR);
        Stuff soil=S(Material.SOIL),b=S(Material.BOARDS),br=S(Material.BRICK),co=S(Material.CONCRETE),gl=S(Material.GLASS);
        box(-10,-3,-10,170,-1,170,soil);
        Stuff[][] of={{b,b},{br,co},{co,b}};
        for(int i=0;i<W;i++)for(int k=0;k<D;k++)if(i!=4||k!=4){Stuff[] m=of[(i*7+k*3)%3];int x=i*ST,z=k*ST;for(int s=0;s<2;s++){int y=4*s;box(x,y,z,x+10,y+2,z+8,m[0]);box(x+1,y,z+1,x+9,y+2,z+7,Stuff.AIR);box(x,y+3,z,x+10,y+3,z+8,m[1]);for(int q=2;q<9;q+=3){put(x+q,y+1,z,gl);put(x+q,y+1,z+8,gl);}}box(x+5,0,z,x+5,1,z,Stuff.AIR);}
        Ruin.Land l=new Ruin.Land(){public Stuff at(int x,int y,int z){return y<-3?soil:x<-19||z<-19||y>14||x>178||z>178?Stuff.AIR:g[x+20][y+4][z+20];}public boolean empty(int x,int y,int z){return false;}};
        for(int round=0;round<Integer.parseInt(a[2]);round++){
        Random dice=new Random(5);List<Ruin.Charge> c=new ArrayList<>();
        while(c.size()<charges){int n=c.size(),i=dice.nextInt(W),k=dice.nextInt(D);boolean in=n%10<6;int x=i*ST+(in?1+dice.nextInt(9):12+dice.nextInt(7)),y=in?4*dice.nextInt(2):0,z=k*ST+(in?1+dice.nextInt(7):dice.nextInt(18));double kg=Math.pow(19,dice.nextDouble());c.add(new Ruin.Charge(x,y,z,kg,List.of()));}
        for(var t:Many.TIME)t.reset();
        long t0=System.nanoTime();
        List<int[]> built=Ruin.built(l,c,new int[]{-80,-4,-80,240,80,240},Set.of());long t1=System.nanoTime();
        Ruin r=Ruin.of(l,built,c);long t2=System.nanoTime();
        double LITTLE=Double.parseDouble(System.getProperty("little",".02")), px=85,pz=84;
        int n=r.events();Ruin.Work[] w=new Ruin.Work[n];double[] far=new double[n];boolean[] busy=new boolean[n],done=new boolean[n];
        for(int i=0;i<n;i++){w[i]=r.begin(i);int[] q=r.box(i);far[i]=Math.hypot(Math.max(0,Math.max(q[0]-px,px-q[3])),Math.max(0,Math.max(q[2]-pz,pz-q[5])));}
        List<double[]> late=Collections.synchronizedList(new ArrayList<>());int[] left={n};Object lock=new Object();Thread[] t=new Thread[threads];double[] worst0={0};
        for(int q=0;q<threads;q++)(t[q]=new Thread(()->{while(true){int o=-1;synchronized(lock){if(left[0]==0)return;for(int i=0;i<n;i++)if(!done[i]&&!busy[i]&&(o<0||rk(far[i],w[i])<rk(far[o],w[o])))o=i;if(o<0){try{lock.wait(1);}catch(InterruptedException e){}continue;}busy[o]=true;}
          List<Ruin.Gone> l2=w[o].on(LITTLE);if(w[o].over()){l2=new ArrayList<>(l2);l2.addAll(w[o].rest().gone());}
          double now=(System.nanoTime()-t0)/1e9;for(var gg:l2)late.add(new double[]{far[o],Math.max(0,now-gg.seconds()),gg.fell()?1:0,o});
          synchronized(lock){busy[o]=false;if(w[o].over()){done[o]=true;left[0]--;}lock.notifyAll();}}})).start();
        for(var q:t)q.join();double last=(System.nanoTime()-t0)/1e9,sum=0,worst=0;int gone=late.size();
        for(int near=0;near<2;near++){int N=near;double[] v=late.stream().filter(d->N==1||d[0]<=64).mapToDouble(d->d[1]).sorted().toArray();long fell=late.stream().filter(d->(N==1||d[0]<=64)&&d[2]==1).count();if(v.length>0)System.out.printf(Locale.ROOT,"  %s: %d blocks (%d fell), late %.2f middle, %.2f nine in ten, %.2f last%n",near==0?"near":"all",v.length,fell,v[v.length/2],v[v.length*9/10],v[v.length-1]);}
        System.out.printf(Locale.ROOT,"  built %d in %.2f, made in %.2f, %d events, %d gone, last %.1f s, thread s %.1f, worst event %.1f; bare %.1f air %.1f fronts %.1f faces %.1f off %.1f rests %.1f%n",built.size(),(t1-t0)/1e9,(t2-t1)/1e9,r.events(),gone,last,sum,worst,Many.TIME[0].sum()/1e9,Many.TIME[1].sum()/1e9,Many.TIME[2].sum()/1e9,Many.TIME[3].sum()/1e9,Many.TIME[4].sum()/1e9,Many.TIME[5].sum()/1e9);
        }
    }
    static double rk(double far,Ruin.Work w){return far<=64?w.now():1e6+w.now()+far;}
}
