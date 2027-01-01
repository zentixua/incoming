package ua.zentix.destruction.law;
import java.util.*;
final class Examiner7 {
    static List<int[]> l(int[][] a){List<int[]> o=new ArrayList<>();for(int i=0;i<a[0].length;i++)o.add(new int[]{a[0][i],a[1][i],a[2][i]});return o;}
    public static void main(String[] a){
        Town t=Examiner.lamps();System.out.println("village lamps, one cottage block 4 1 6 mined, by Door: falls "+Door.lost(t,l(Examiner.at(t)),Examiner.b(4,1,6,4,1,6),null,0,0,1).size());
        Town f=new Town().set(0,0,0,Stuffs.FENCE).set(9,0,0,Stuffs.BRICK).set(5,0,0,Stuffs.TRIFLE);System.out.println("one fence post, one torch, one brick on the ground, settle: "+Examiner.take(f,Examiner.at(f)).lost()+" of 3");
        Town w=Examiner.cot(0,0,new Town(),Examiner.B,Examiner.L,Examiner.B);w.box(9,0,0,13,25,4,Examiner.M).box(10,0,1,12,25,3,Stuff.AIR);int[][] at=Examiner.at(w);
        Stand s=Examiner.take(w,at,Examiner.b(9,0,0,13,2,4));double tw=0,c=0;for(int i=0;i<s.n;i++)if(s.here[i]){if(s.x[i]>8)tw+=s.stuff[i].mass();else c+=s.stuff[i].mass();}System.out.printf("tower left %.0f t, cottage %.0f t%n",tw/1e3,c/1e3);
        s.wind(.6*30*30,0);System.out.println("then wind 30 m/s +x: lost "+s.lost());s.shake(.2,0);System.out.println("then shake .2: lost "+s.lost());
        for(int h:new int[]{26,40,60,80}){Town q=Examiner.cot(0,0,new Town(),Examiner.B,Examiner.L,Examiner.B);q.box(9,0,0,13,h-1,4,Examiner.M).box(10,0,1,12,h-1,3,Stuff.AIR);System.out.println("tower "+h+" high: fell "+Examiner.fell(Examiner.take(q,Examiner.at(q),Examiner.b(9,0,0,13,2,4))));}
        // brick cottage with one touching column only
        Town q=Examiner.cot(0,0,new Town(),Examiner.B,Examiner.L,Examiner.B);q.box(9,0,4,13,25,8,Examiner.M).box(10,0,5,12,25,7,Stuff.AIR);System.out.println("tower touching over 3 columns: fell "+Examiner.fell(Examiner.take(q,Examiner.at(q),Examiner.b(9,0,4,13,2,8))));
        // wrong way handed to shake
        Town fr=Examiner.freestair(false);int[][] fa=Examiner.at(fr);for(int k:new int[]{0,1,4,5}){Stand z=new Stand(fr,fa[0],fa[1],fa[2]);z.shake(.35,k);System.out.print("freestair shake .35 way "+k+" lost "+z.lost()+"; ");}System.out.println();
        for(Object[] o:new Object[][]{{"Lbrick",Examiner.lshape(Stuffs.BRICK,Stuffs.CONCRETE)},{"manor 31x21x3",Examiner5.manor(31,21,3)},{"manor 41x41x4",Examiner5.manor(41,41,4)}}){Town m=(Town)o[1];int[][] p=Examiner.at(m);for(int e=0;e<2;e++){double sum=0,wo=0;for(int k=0;k<120;k++){Random r=new Random(k);int i=r.nextInt(p[0].length);int x=p[0][i],y=p[1][i],z=p[2][i];double ms=Run.of(m,p,e==0?new Cases.Take(Examiner.b(x-4,Math.max(0,y-3),z-4,x+4,y+3,z+4)):new Cases.Shake(.4,0)).ms();if(k>=80){sum+=ms;wo=Math.max(wo,ms);}}System.out.printf("%s %d blocks %s: mean %.1f worst %.1f ms%n",o[0],p[0].length,e==0?"take":"shake",sum/40,wo);}}
    }
}
