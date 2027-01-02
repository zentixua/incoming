package ua.zentix.destruction.law;
import java.util.*;
import java.util.stream.*;
/** Buildings by chance. */
final class Fz {
    static final Stuff B=Stuffs.BOARDS,K=Stuffs.BRICK,S=Stuffs.MASONRY,C=Stuffs.CONCRETE,L=Stuffs.LOG,G=Stuffs.GLASS,R=Stuffs.ROOF,M=Stuffs.METAL,A=Stuff.AIR,E=Stuffs.SOIL;
    final TreeMap<Long,int[]> at=new TreeMap<>(); final Town t=new Town();
    Fz set(int x,int y,int z,Stuff s){ t.set(x,y,z,s); long k=Town.key(x,y,z); if(s==A) at.remove(k); else at.put(k,new int[]{x,y,z}); return this; }
    Fz box(int a,int b,int c,int d,int e,int f,Stuff s){ for(int x=a;x<=d;x++)for(int y=b;y<=e;y++)for(int z=c;z<=f;z++)set(x,y,z,s); return this; }
    boolean is(int x,int y,int z){ return at.containsKey(Town.key(x,y,z)); }
    Fz walls(int x,int y,int z,int w,int d,int h,Stuff s){ box(x,y,z,x+w-1,y+h-1,z,s).box(x,y,z+d-1,x+w-1,y+h-1,z+d-1,s).box(x,y,z,x,y+h-1,z+d-1,s).box(x+w-1,y,z,x+w-1,y+h-1,z+d-1,s); return this; }
    /** gable along x; run blocks per step up; over: overhang */
    Fz gable(int x,int y,int z,int w,int d,int run,int over,Stuff roof,Stuff wall){ int lo=z-over,hi=z+d-1+over,k=0; while(lo+k<=hi-k){ int h=y+k/run; for(int i=x-over;i<x+w+over;i++){ set(i,h,lo+k,roof); set(i,h,hi-k,roof);} for(int q=lo+k+1;q<hi-k;q++) if(q>=z&&q<z+d && (k%run==run-1||lo+k+1>hi-k-1)) { set(x,h,q,wall); set(x+w-1,h,q,wall);} k++; } return this; }
    static Stuff pick(Random r,Stuff... s){ return s[r.nextInt(s.length)]; }
    static Fz of(long seed){ Random r=new Random(seed*7919+13); Fz f=new Fz(); int y0=0; 
        int parts=1+r.nextInt(3), px=0, pz=0; Stuff wall=pick(r,B,K,S,C,L,B,K),roof=pick(r,B,B,B,R,C,L,G,M);
        if(r.nextInt(5)==0){ y0=r.nextInt(3); }
        for(int p=0;p<parts;p++){ int w=3+r.nextInt(8),d=3+r.nextInt(8),h=2+r.nextInt(4),fl=1+(r.nextInt(3)==0?r.nextInt(4):0); int x=px,z=pz;
            for(int q=0;q<fl;q++){ f.walls(x,y0+q*(h+1),z,w,d,h,wall); f.box(x,y0+q*(h+1)+h,z,x+w-1,y0+q*(h+1)+h,z+d-1,q==fl-1?roof:pick(r,roof,B,C)); }
            int top=y0+fl*(h+1)-1;
            switch(r.nextInt(6)){ case 0,1->{ if(r.nextBoolean()) f.box(x,top,z,x+w-1,top,z+d-1,A); f.gable(x,top,z,w,d,1+r.nextInt(3),r.nextInt(3),roof,wall); } case 2->{ int o=1+r.nextInt(3); f.box(x-o,top,z-o,x+w-1+o,top,z+d-1+o,roof);} case 3->f.box(x+1,top,z+1,x+w-2,top,z+d-2,A); case 4->{ for(int k=0;k<2;k++) f.walls(x,top+1,z,w,d,1,wall);} default->{} }
            // openings
            for(int k=0;k<r.nextInt(8);k++){ int yy=y0+r.nextInt(fl)*(h+1)+r.nextInt(h); Stuff o=r.nextInt(3)==0?A:G; int wd=1+r.nextInt(2); if(r.nextBoolean()) f.box(x+1+r.nextInt(w-2),yy,r.nextBoolean()?z:z+d-1,0,-1,0,A); int zz=r.nextBoolean()?z:z+d-1, xx=x+1+r.nextInt(w-2); if(r.nextBoolean()) for(int q=0;q<wd&&xx+q<x+w-1;q++) f.set(xx+q,yy,zz,o); else { zz=z+1+r.nextInt(d-2); xx=r.nextBoolean()?x:x+w-1; for(int q=0;q<wd&&zz+q<z+d-1;q++) f.set(xx,yy,zz+q,o);} }
            if(r.nextInt(3)==0) f.box(x+w/2,y0,z+1,x+w/2,y0+h-1,z+d-2,pick(r,wall,B));
            if(r.nextInt(4)==0){ // porch or carport on the side
                int o=2+r.nextInt(3); Stuff post=pick(r,L,B,K); int yy=y0+h-1+(r.nextBoolean()?1:0); f.box(x-o,yy,z,x-1,yy,z+d-1,roof); f.box(x-o,y0,z,x-o,yy-1,z,post); f.box(x-o,y0,z+d-1,x-o,yy-1,z+d-1,post); }
            if(r.nextInt(6)==0){ int th=6+r.nextInt(10); f.walls(x,y0,z,3,3,th,wall); f.box(x,y0+th,z,x+2,y0+th,z+2,roof);} 
            if(r.nextInt(2)==0) px+=w-1-r.nextInt(2); else pz+=d-1-r.nextInt(2); if(r.nextInt(4)==0){px+=3;} }
        if(y0>0&&r.nextInt(3)>0){ // listed land, uneven, or posts if floating otherwise
            int[] b=f.box(); for(int x=b[0]-2;x<=b[3]+2;x++)for(int z=b[2]-2;z<=b[5]+2;z++){ int hh=Math.max(0,y0-(r.nextInt(6)==0?1:0)); if(r.nextInt(25)==0&&hh>0) hh--; for(int y=0;y<hh;y++) f.set(x,y,z,E);} }
        if(r.nextInt(4)==0){ List<int[]> l=new ArrayList<>(f.at.values()); for(int k=0;k<1+r.nextInt(12);k++){int[] p=l.get(r.nextInt(l.size())); f.set(p[0],p[1],p[2],A);} }
        return f; }
    int[] box(){ int[] b={99,99,99,-99,-99,-99}; for(int[] p:at.values())for(int k=0;k<3;k++){b[k]=Math.min(b[k],p[k]);b[3+k]=Math.max(b[3+k],p[k]);} return b; }
    List<int[]> list(){ return new ArrayList<>(at.values()); }
    Stand st(){ return Blown.stand(t,list()); }
    static int[] tp(int[] p,int k){ int x=(k&4)!=0?-p[0]:p[0],z=p[2]; for(int j=0;j<(k&3);j++){int u=x;x=-z;z=u;} return new int[]{x+7,p[1],z-3}; }
    static double[] tv(double wx,double wz,int k){ if((k&4)!=0) wx=-wx; for(int j=0;j<(k&3);j++){double u=wx;wx=-wz;wz=u;} return new double[]{wx,wz}; }
    /** turned, shuffled */
    Fz turned(int k){ Fz f=new Fz(); for(int[] p:at.values()){int[] q=tp(p,k); f.set(q[0],q[1],q[2],t.at(p[0],p[1],p[2]));} return f; }
    Stand raw(long seed){ List<int[]> l=list(); Collections.shuffle(l,new Random(seed)); int[][] a=new int[3][l.size()]; for(int i=0;i<l.size();i++)for(int k=0;k<3;k++)a[k][i]=l.get(i)[k]; return new Stand(t,a[0],a[1],a[2]); }
    static Set<Long> gone(Stand s,int un){ return null; }
    static int diff(Fz a,Stand x,Fz b,Stand y,int k){ Map<Long,Boolean> m=new HashMap<>(); for(int i=0;i<y.n;i++) m.put(Town.key(y.x[i],y.y[i],y.z[i]),y.here[i]); int d=0; for(int i=0;i<x.n;i++){int[] q=tp(new int[]{x.x[i],x.y[i],x.z[i]},k); if(m.get(Town.key(q[0],q[1],q[2]))!=x.here[i]) d++;} return d; }
    /** print layers */
    String pic(Stand s){ int[] b=box(); StringBuilder o=new StringBuilder(); for(int y=b[1];y<=b[4];y++){ o.append("y="+y+"\n"); for(int z=b[2];z<=b[5];z++){ for(int x=b[0];x<=b[3];x++){ if(!is(x,y,z)) o.append('.'); else { char c=t.at(x,y,z).name().charAt(0); if(t.at(x,y,z)==K) c='k'; if(t.at(x,y,z)==S) c='m'; if(t.at(x,y,z)==M) c='i'; if(t.at(x,y,z)==E) c='e'; int i=s==null?-1:s.at(x,y,z); o.append(i>=0&&!s.here[i]?Character.toUpperCase(c):c);} } o.append('\n'); } } return o.toString(); }
}
