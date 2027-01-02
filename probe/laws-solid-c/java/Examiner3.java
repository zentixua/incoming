package ua.zentix.destruction.law;
import java.util.*;
import java.util.stream.*;
final class Examiner3 {
    static final Map<String,Town> OK=new LinkedHashMap<>();
    static{for(var e:Examiner.ALL.entrySet())OK.put(e.getKey(),e.getValue());OK.put("cottages2",Examiner.cot(12,1,Examiner.cot(0,0,new Town(),Examiner.K,Examiner.K,Examiner.B),Examiner.M,Examiner.L,Stuffs.ROOF));}
    record P(int a,int b,int c){}
    static Set<P> run(Town t,int[][] at,Cases.Event ev,int way,int ox,int oy,int oz,long seed){
        Same.Lay l=new Same.Lay(way,ox,oy,oz);Map<P,Stuff> put=new HashMap<>();Map<P,P> back=new HashMap<>();List<int[]> mv=new ArrayList<>();
        for(int i=0;i<at[0].length;i++){int[] p=l.to(at[0][i],at[1][i],at[2][i]);mv.add(p);P q=new P(p[0],p[1],p[2]);put.put(q,t.at(at[0][i],at[1][i],at[2][i]));back.put(q,new P(at[0][i],at[1][i],at[2][i]));}
        Collections.shuffle(mv,new Random(seed));int[][] c=Run.columns(mv);Cells w=(x,y,z)->{Stuff s=put.get(new P(x,y,z));return s!=null?s:y<oy?Stuffs.SOIL:Stuff.AIR;};
        Stand s=new Stand(w,c[0],c[1],c[2]);
        // a sequence: take, charge, wind, shake in one
        Random r=new Random(seed*0+17);
        if(ev instanceof Cases.Take k)for(int[] b:k.boxes()){int[] p=l.to(b[0],b[1],b[2]),q=l.to(b[3],b[4],b[5]);for(int i=0;i<s.n;i++)if(s.x[i]>=Math.min(p[0],q[0])&&s.x[i]<=Math.max(p[0],q[0])&&s.y[i]>=p[1]&&s.y[i]<=q[1]&&s.z[i]>=Math.min(p[2],q[2])&&s.z[i]<=Math.max(p[2],q[2]))s.here[i]=false;s.settle();}
        else if(ev instanceof Cases.Charge k){int[] p=l.to(k.x(),k.y(),k.z());Blast b=new Blast(s,w,k.kg(),p[0],p[1],p[2]);s.blow(b.broken,b.px,b.pz);s.wind(.6*40*40,l.turn(4));s.shake(.35,l.turn(0)&4);}
        Set<P> o=new HashSet<>();for(int i=0;i<s.n;i++)if(!s.here[i])o.add(back.get(new P(s.x[i],s.y[i],s.z[i])));return o;}
    public static void main(String[] a){
        if(a[0].equals("same")){int[] c=new int[3];int seeds=Integer.parseInt(a[1]);IntStream.range(0,seeds).parallel().forEach(k->{Random r=new Random(k*31L+5);List<String> n=new ArrayList<>(OK.keySet());String nm=n.get(k%n.size());Town t=OK.get(nm);int[][] at=Run.blocks(t);int i=r.nextInt(at[0].length);int x=at[0][i],y=at[1][i],z=at[2][i];
            Cases.Event e;if(r.nextInt(3)==0)e=new Cases.Take(new int[]{x-r.nextInt(4),y-r.nextInt(3),z-r.nextInt(4),x+r.nextInt(4),y+r.nextInt(3),z+r.nextInt(4)});else{x+=r.nextInt(5)-2;z+=r.nextInt(5)-2;y=Math.max(0,y+r.nextInt(3)-1);if(t.at(x,y,z).solid())return;e=new Cases.Charge(Math.pow(19,r.nextDouble()),x,y,z);}
            Set<P> was=run(t,at,e,0,0,0,0,1);for(int w=1;w<8;w++){Set<P> is=run(t,at,e,w,w%2==0?10_000_000:-10_000_003,w*3,w%3==0?-10_000_001:9_999_999,w+9);synchronized(c){c[0]++;c[2]+=was.size();if(!is.equals(was)){c[1]++;System.out.println(nm+" "+(e instanceof Cases.Charge q?q.toString():Arrays.toString(((Cases.Take)e).boxes()[0]))+" way "+w+": "+was.size()+" vs "+is.size());}}}});
            System.out.println("same: runs "+c[0]+" differ "+c[1]+" blocks "+c[2]);}
        if(a[0].equals("order")){Map<String,int[]> m=new ConcurrentSkipListM();IntStream.range(0,Integer.parseInt(a[1])).parallel().forEach(k->{Random r=new Random(k*77L+1);List<String> n=new ArrayList<>(OK.keySet());String nm=n.get(k%n.size());Town t=OK.get(nm);int[][] at=Run.blocks(t);int N=at[0].length;List<Integer> take=new ArrayList<>();int i=r.nextInt(N),rx=r.nextInt(5),ry=r.nextInt(4),rz=r.nextInt(5);
            for(int j=0;j<N;j++)if(Math.abs(at[0][j]-at[0][i])<=rx&&Math.abs(at[1][j]-at[1][i])<=ry&&Math.abs(at[2][j]-at[2][i])<=rz||r.nextInt(200)==0)take.add(j);
            List<Integer> more=new ArrayList<>(take);for(int j=0;j<N;j++)if(r.nextInt(25)==0)more.add(j);
            for(int f=0;f<2;f++){boolean[][] e=new boolean[3][];boolean[] fl=null;for(int q=0;q<3;q++){Stand s=new Stand(t,at[0],at[1],at[2]);for(int j:q==2?more:take)s.here[j]=false;if(q==1)s.chance=r;s.settle(f==1);e[q]=s.here;}
                int off=0,back=0;for(int j=0;j<N;j++){if(e[0][j]!=e[1][j])off++;if(e[2][j]&&!e[0][j])back++;}
                synchronized(m){int[] v=m.computeIfAbsent(nm,z->new int[7]);v[0]+=1-f;if(off>0)v[1+f]++;if(back>0){v[3+f]++;v[5+f]=Math.max(v[5+f],back);}}}});
            m.forEach((k,v)->System.out.printf("%-24s tries %d | other order other end: reach %d, foot %d | loses more keeps more: reach %d (most %d), foot %d (most %d)%n",k,v[0],v[1],v[2],v[3],v[5],v[4],v[6]));}
        if(a[0].equals("charges")){for(var e:OK.entrySet())if(!e.getKey().contains("rail")&&!e.getKey().contains("fence")&&!e.getKey().contains("lamps")&&!e.getKey().contains("chain"))Charges.OF.put("my "+e.getKey(),e.getValue());Charges.main(new String[]{a[1],a[2],"my .*"});}
    }
    static class ConcurrentSkipListM extends TreeMap<String,int[]>{}
}
