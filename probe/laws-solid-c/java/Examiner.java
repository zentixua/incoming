package ua.zentix.destruction.law;
import java.util.*;
import java.util.stream.*;
/** buildings of the examiner */
final class Examiner {
    static final Stuff B=Stuffs.BOARDS,L=Stuffs.LOG,K=Stuffs.BRICK,M=Stuffs.MASONRY,C=Stuffs.CONCRETE,G=Stuffs.GLASS,F=Stuffs.FENCE,T=Stuffs.TRIFLE,V=Stuffs.LEAVES,R=Stuffs.ROCK,S=Stuffs.SOIL,A=Stuff.AIR,D=Stuffs.DOOR;
    static int[] b(int... v){return v;}
    static Town cot(int x0,int z0,Town t,Stuff w,Stuff p,Stuff roof){ // 9x7 house with gable
        t.house(x0,z0,9,7,4,w,A);
        for(int x:new int[]{0,8})for(int z:new int[]{0,6})t.box(x0+x,0,z0+z,x0+x,3,z0+z,p);
        for(int i=0;i<=3;i++){t.box(x0,4+i,z0+i,x0+8,4+i,z0+i,roof).box(x0,4+i,z0+6-i,x0+8,4+i,z0+6-i,roof);
            for(int x:new int[]{x0,x0+8})if(i<3)t.box(x,4+i,z0+i+1,x,4+i,z0+5-i,w);}
        return t.box(x0+4,0,z0,x0+4,1,z0,D).set(x0+2,2,z0,G).set(x0+6,2,z0,G);
    }
    static Town lshape(Stuff w,Stuff fl){ // L house two storeys with porch and chimney
        Town t=new Town();
        for(int s=0;s<2;s++){int y=4*s;
            t.box(0,y,0,13,y+2,6,w).box(1,y,1,12,y+2,5,A).box(0,y,6,6,y+2,14,w).box(1,y,6,5,y+2,13,A);
            t.box(0,y+3,0,13,y+3,6,fl).box(0,y+3,7,6,y+3,14,fl);
            for(int x=2;x<13;x+=3)t.set(x,y+1,0,G); for(int z=3;z<14;z+=3)t.set(0,y+1,z,G);}
        t.box(9,0,0,9,1,0,A).box(8,0,-3,8,2,-3,L).box(12,0,-3,12,2,-3,L).box(7,3,-3,13,3,-1,B);
        return t.box(13,0,7,13,11,7,K);
    }
    static Town windmill(){Town t=new Town();
        for(int y=0;y<14;y++){int r=y<7?4:3;for(int x=-r;x<=r;x++)for(int z=-r;z<=r;z++){int q=x*x+z*z;if(q<=r*r+1&&q>(r-1)*(r-1)+1)t.set(x+6,y,z+6,M);}
            if(y==6||y==13)for(int x=-4;x<=4;x++)for(int z=-4;z<=4;z++)if(x*x+z*z<=(y==6?17:10))t.set(x+6,y,z+6,B);}
        t.box(6,0,2,6,1,2,A).box(6,11,1,6,11,3,L); for(int k=1;k<6;k++)t.set(6+k,11,1,B).set(6-k,11,1,B).set(6,11+k,1,B).set(6,11-k,1,B); return t;}
    static Town aqueduct(){Town t=new Town(); // arches, overhang
        for(int p=0;p<4;p++){int x=10*p;t.box(x,0,0,x+1,7,2,M);
            if(p<3){t.box(x+2,7,0,x+2,8,2,M).box(x+9,7,0,x+9,8,2,M).box(x+3,8,0,x+8,8,2,M);}}
        return t.box(0,9,0,31,9,2,M).box(0,10,0,31,10,0,M).box(0,10,2,31,10,2,M);}
    static Town spiral(Stuff s){Town t=new Town().box(3,0,3,3,20,3,M);int[][] r={{1,0},{1,1},{0,1},{-1,1},{-1,0},{-1,-1},{0,-1},{1,-1}};
        for(int k=0;k<20;k++){int[] q=r[k%8];t.set(3+q[0],k,3+q[1],s).set(3+2*q[0],k,3+2*q[1],s);}return t;}
    static Town freestair(boolean rail){Town t=new Town();for(int k=0;k<12;k++){t.set(k,k,0,C);if(rail)t.set(k,k+1,0,F);}return t;}
    static Town tree(){Town t=new Town().box(4,0,4,4,8,4,L);for(int y=5;y<=10;y++){int r=y<9?3:1;for(int x=-r;x<=r;x++)for(int z=-r;z<=r;z++)if(Math.abs(x)+Math.abs(z)<2*r&&!(x==0&&z==0&&y<9))t.set(4+x,y,4+z,V);}return t.set(7,4,4,T);}
    static Town greenhouse(){Town t=new Town().house(0,0,13,9,4,G,G);for(int x=0;x<=12;x+=4)for(int z:new int[]{0,8})t.box(x,0,z,x,4,z,L);return t.box(4,4,0,4,4,8,L).box(8,4,0,8,4,8,L);}
    static Town lamps(){Town t=cot(0,0,new Town(),B,L,B);for(int x:new int[]{12,16}){t.box(x,0,3,x,2,3,F).set(x,3,3,Stuffs.GOODS).set(x+1,3,3,T);}
        for(int x=12;x<=18;x++)t.set(x,0,6,F);return t.box(4,5,3,4,5,3,T);}
    static Town gazebo(){Town t=new Town();for(int x:new int[]{0,5})for(int z:new int[]{0,5})t.box(x,0,z,x,2,z,F);return t.box(0,3,0,5,3,5,B).set(20,0,0,T);}
    static Town lantern(){Town t=cot(0,0,new Town(),B,L,B);for(int x:new int[]{4})t.box(x,6,3,x,6,3,T).box(x,5,3,x,5,3,T).box(x,4,3,x,4,3,T);return t;}
    static Town slope(){Town t=new Town();for(int x=0;x<14;x++)for(int z=-3;z<14;z++)for(int y=0;y<x/2;y++)t.set(x,y,z,S);
        t.box(0,0,0,13,9,9,A);for(int x=0;x<14;x++)for(int z=0;z<10;z++){boolean e=x==0||x==13||z==0||z==9;for(int y=0;y<10;y++){if(e&&y<9||y==6||y==9)t.set(x,y,z,y==6||y==9?C:K);else if(y<Math.max(0,x/2)&&!e)t.set(x,y,z,A);}}return t;}
    static Town slopeGround(){return slope();}
    static Town stilt(){Town t=new Town();for(int x=0;x<=8;x+=4)for(int z=0;z<=8;z+=4)t.box(x,0,z,x,4,z,L);t.box(0,5,0,8,5,8,B);for(int y=6;y<9;y++)t.box(0,y,0,8,y,8,B).box(1,y,1,7,y,7,A);return t.box(-1,9,-1,9,9,9,B).box(4,6,0,4,7,0,A).box(3,5,-3,5,5,-1,B);}
    static Town skybridge(Stuff way,int len){Town t=Buildings0(0,new Town());Buildings0(5+len,t);return t.box(5,20,2,4+len,20,2,way);}
    static Town Buildings0(int x,Town t){t.box(x,0,0,x+4,29,4,M).box(x+1,0,1,x+3,29,3,A);for(int y=4;y<30;y+=5)t.box(x,y,0,x+4,y,4,M);return t;}
    static Town cliff(Stuff way,int len){Town t=Buildings0(0,new Town());return t.box(5,20,2,4+len,20,2,way);}
    static Town church(){Town t=new Town().house(0,0,9,21,8,M,A);for(int i=0;i<=4;i++)t.box(i,8+i,0,i,8+i,20,Stuffs.ROOF).box(8-i,8+i,0,8-i,8+i,20,Stuffs.ROOF);
        for(int i=1;i<4;i++)for(int z:new int[]{0,20})t.box(i,8,z,8-i,7+i,z,M).set(4,11,z,M); for(int z=3;z<20;z+=4)t.box(0,2,z,0,5,z,G).box(8,2,z,8,5,z,G);
        t.box(2,0,-5,6,20,-1,M).box(3,0,-4,5,20,-2,A).box(2,21,-5,6,21,-1,M).box(3,22,-4,5,22,-2,M).box(4,23,-3,4,25,-3,M).box(4,0,-5,4,2,0,A);return t;}
    static Town colonnade(){Town t=new Town();for(int x=0;x<=24;x+=6)for(int z=0;z<=12;z+=12)t.box(x,0,z,x,5,z,M);return t.box(0,6,0,24,6,12,M).box(0,7,0,24,7,12,M);}
    static Town mushroom(){return new Town().box(5,0,5,6,9,6,M).box(0,10,0,11,10,11,M).box(0,11,0,0,13,11,M).box(11,11,0,11,13,11,M).box(0,14,0,11,14,11,B);}
    static Town ring(){Town t=new Town().box(0,40,0,20,40,8,B).box(9,40,0,10,40,8,A).box(9,40,4,10,40,4,B);return t;} // floating: two parts by a bridge
    static final Map<String,Town> ALL=new LinkedHashMap<>();
    static{ALL.put("cottage",cot(0,0,new Town(),B,L,B));ALL.put("Lbrick",lshape(K,C));ALL.put("Lwood",lshape(B,B));ALL.put("Lstone",lshape(M,B));ALL.put("windmill",windmill());ALL.put("aqueduct",aqueduct());ALL.put("spiral",spiral(B));ALL.put("freestair",freestair(false));
        ALL.put("freestair+rail",freestair(true));ALL.put("tree",tree());ALL.put("greenhouse",greenhouse());ALL.put("village lamps",lamps());ALL.put("gazebo on fences",gazebo());ALL.put("chain lantern in house",lantern());ALL.put("stilt",stilt());ALL.put("church",church());ALL.put("colonnade",colonnade());ALL.put("mushroom",mushroom());ALL.put("floating two",ring());ALL.put("skybridge",skybridge(C,5));}
    static int[][] at(Town t){return Run.blocks(t);}
    static int[][] only(Town t,java.util.function.Predicate<int[]> p){int[][] a=at(t);List<int[]> l=new ArrayList<>();for(int i=0;i<a[0].length;i++){int[] q={a[0][i],a[1][i],a[2][i]};if(p.test(q))l.add(q);}return Run.columns(l);}
    static String kinds(Stand s){Map<String,Integer> m=new TreeMap<>();for(int i=0;i<s.n;i++)if(!s.here[i])m.merge(s.stuff[i].name(),1,Integer::sum);return m.toString();}
    static void pic(Stand s,int axis,int... at){ // slices
        int[] lo={9999,9999,9999},hi={-9999,-9999,-9999};for(int i=0;i<s.n;i++){int[] q={s.x[i],s.y[i],s.z[i]};for(int k=0;k<3;k++){lo[k]=Math.min(lo[k],q[k]);hi[k]=Math.max(hi[k],q[k]);}}
        int o=axis==2?0:2;for(int y=hi[1];y>=lo[1];y--){StringBuilder b=new StringBuilder();for(int v:at){for(int u=lo[o];u<=hi[o];u++){int i=axis==2?s.at(u,y,v):s.at(v,y,u);b.append(i<0?'.':s.here[i]?'#':s.fell[i]?'x':'o');}b.append("   ");}System.out.println(b);}}
    static Stand take(Town t,int[][] at,int[]... bx){Stand s=new Stand(t,at[0],at[1],at[2]);for(int[] b:bx)for(int i=0;i<s.n;i++)if(s.x[i]>=b[0]&&s.y[i]>=b[1]&&s.z[i]>=b[2]&&s.x[i]<=b[3]&&s.y[i]<=b[4]&&s.z[i]<=b[5])s.here[i]=false;s.settle();return s;}
    static int fell(Stand s){int c=0;for(boolean f:s.fell)if(f)c++;return c;}
    static void hang(Town t,int[][] at,String n,int ax,int[] sl,int[]... bx){Stand s=take(t,at,bx);System.out.println("== "+n+": "+s.n+" blocks, taken "+(s.lost()-fell(s))+", fell "+fell(s)+", left "+(s.n-s.lost()));if(sl!=null)pic(s,ax,sl);}
    public static void main(String[] a){
        for(var e:ALL.entrySet()){int[][] at=at(e.getValue());Stand s=new Stand(e.getValue(),at[0],at[1],at[2]);s.settle();int un=s.lost();String k=kinds(s);
            int over=0,most=0,som=0;int[] w={0,0,0};if(un==0)for(int i=0;i<s.n;i++){Stand q=new Stand(e.getValue(),at[0],at[1],at[2]);q.here[i]=false;q.settle();int f=fell(q);if(f>0)som++;if(f>.03*s.n)over++;if(f>most){most=f;w=new int[]{s.x[i],s.y[i],s.z[i]};}}
            System.out.printf("%-24s %5d untouched falls %d %s | mined: some %d over3%% %d most %d at %s%n",e.getKey(),s.n,un,un>0?k:"",som,over,most,Arrays.toString(w));}
    }
}
