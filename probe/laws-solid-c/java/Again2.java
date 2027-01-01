package ua.zentix.destruction.law;
import java.util.*;
final class Again2 {
    static float mx(Stand s,String f)throws Exception{var q=Stand.class.getDeclaredField(f);q.setAccessible(true);float m=0;for(float v:(float[])q.get(s))m=Math.max(m,v);return m;}
    static Town tw(boolean hut,Stuff foot,int n,int h){Town t=hut?Examiner.cot(0,0,new Town(),Examiner.B,Examiner.L,Examiner.B):new Town();t.box(9,0,0,13,h-1,4,Examiner.M).box(10,0,1,12,h-1,3,Stuff.AIR);int[][] c={{9,2},{13,2},{11,0},{11,4},{9,0},{13,4}};for(int k=0;k<n;k++)t.box(c[k][0],0,c[k][1],c[k][0],2,c[k][1],foot);return t;}
    public static void main(String[] a)throws Exception{
        Town w=Examiner.windmill();int[][] at=Examiner.at(w);Stand s=new Stand(w,at[0],at[1],at[2]);System.out.println("windmill as found: hangs "+mx(s,"hangs")+" leant "+mx(s,"leant"));
        s.here[s.at(6,5,2)]=false;int[] v=new int[1];s.settle();System.out.println("one block 6 5 2 mined: fell "+Examiner.fell(s)+" by foot "+s.byFoot);Examiner.pic(s,2,2,3,6,9);
        for(int i=0;i<s.n;i++){Stand q=new Stand(w,at[0],at[1],at[2]);q.here[i]=false;q.settle();if(Examiner.fell(q)>9)System.out.print(s.x[i]+" "+s.y[i]+" "+s.z[i]+":"+Examiner.fell(q)+" ");}System.out.println();
        for(boolean hut:new boolean[]{true,false})for(Object[] o:new Object[][]{{"glass",Stuffs.GLASS},{"door",Stuffs.DOOR},{"torch",Stuffs.TRIFLE},{"fence",Stuffs.FENCE},{"hay",Stuffs.GOODS}})for(int n:new int[]{1,4}){Town t=tw(hut,(Stuff)o[1],n,26);int[][] p=Examiner.at(t);Stand z=new Stand(t,p[0],p[1],p[2]);for(int i=0;i<z.n;i++)if(z.x[i]>8&&z.y[i]<3&&z.stuff[i]==Examiner.M)z.here[i]=false;int tk=z.lost();z.settle();System.out.println((hut?"tower by the hut":"tower alone")+", foot gone but "+n+" stack(s) of "+o[0]+": fell "+Examiner.fell(z)+" of "+(z.n-tk));}
        // party wall houses by size, and without common front
        for(int f:new int[]{1,2,4,8}){Town t=Again.hall(new Town(),0,0,9,9,f,Examiner.K,Examiner.C);Again.hall(t,8,0,9,9,f,Examiner.K,Examiner.C);Stand z=Examiner.take(t,Examiner.at(t),Examiner.b(9,0,0,16,3,8));int l=0;double kg=0;for(int i=0;i<z.n;i++)if(z.here[i]&&z.x[i]>8){l++;kg+=z.stuff[i].mass();}System.out.printf("party wall, %d storeys: fell %d, hang over nothing %d blocks %.0f t%n",f,Examiner.fell(z),l,kg/1e3);z.shake(.1,4);System.out.println("   then .1 g across: lost "+z.lost());}
        // solid piers, other heights and stuffs
        for(Stuff m:new Stuff[]{Examiner.M,Examiner.L})for(int h:new int[]{4,8,12}){System.out.print(m.name()+" piers "+h+" high, by width 1..6: ");for(int wd=1;wd<=6;wd++){Town t=new Town();for(int x:new int[]{0,20-wd})for(int z:new int[]{0,8})t.box(x,0,z,x+wd-1,h-1,z,m);t.box(0,h,0,19,h+1,8,Examiner.M);System.out.printf(Locale.ROOT,"%.2f ",Ways.from(t,.005,50,g->new Cases.Shake(g,0)));}System.out.println("g");}
    }
}
