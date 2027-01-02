package ua.zentix.destruction.law;
import java.util.*;
import java.util.function.*;
final class Tall2 {
    static final Stuff K=Stuffs.BRICK,S=Stuffs.MASONRY,C=Stuffs.CONCRETE,B=Stuffs.BOARDS,L=Stuffs.LOG,A=Stuff.AIR,G=Stuffs.GLASS,M=Stuffs.METAL,F=Stuffs.FENCE,V=Stuffs.LEAVES,T=Stuffs.TRIFLE;
    static double least(Town t,double share,double beat,double sec){ List<int[]> at=Tall.at(t); double lo=.01,hi=20; while(hi/lo>1.03){ double m=Math.sqrt(lo*hi); Stand s=Blown.stand(t,at); s.shake(m,0,beat,sec); if(s.lost()>=Math.max(1,share*s.n)) hi=m; else lo=m; } return hi; }
    static void line(String n,IntFunction<Town> t,int... hs){ StringBuilder s=new StringBuilder(String.format("%-28s",n)); for(int h:hs) s.append(String.format(Locale.ROOT," %d:%.2f/%.2f",h,least(t.apply(h),.3,2,10),least(t.apply(h),.3,2,1))); System.out.println(s); }
    public static void main(String[] a){ System.out.println("off="+System.getProperty("off"));
        if(a[0].equals("least")){ System.out.println("least g that takes a third, 10 s / 1 s");
        int[] h={6,10,15,21,25,30,40,60,90};
        line("log pole",q->new Town().box(0,0,0,0,q-1,0,L),h); line("log pole on a brick house",q->new Town().house(0,0,9,7,4,K,C).box(4,5,3,4,4+q,3,L),h);
        line("metal mast 3x3",q->new Town().box(0,0,0,2,q-1,2,M),h); line("concrete pillar 3x3",q->new Town().box(0,0,0,2,q-1,2,C),h); line("brick pillar 3x3",q->new Town().box(0,0,0,2,q-1,2,K),h);
        line("brick shaft 7",q->Tall.shaft(new Town(),0,7,q,K,C),h); line("metal shaft 7",q->Tall.shaft(new Town(),0,7,q,M,C),h); line("boards shaft 7",q->Tall.shaft(new Town(),0,7,q,B,B),h);
        } else { // a garden wall and a tower, a thing between
        for(Object[] w:new Object[][]{{"brick garden wall 4 high",K},{"stone garden wall",S}}) for(Object[] j:new Object[][]{{"alone",null},{"tower, a gap of one",A},{"a torch in the gap",T},{"a flower/plant",Stuffs.PLANT},{"leaves",V},{"brick",K}}){ StringBuilder s=new StringBuilder(String.format("%-26s %-20s",w[0],j[0])); for(double g:new double[]{.1,.15,.2,.25,.3,.4,.5,.6,.8}){ Town t=new Town().box(0,0,3,0,3,24,(Stuff)w[1]); if(j[1]!=null){ for(int y=0;y<80;y++) for(int x=2;x<=12;x++)for(int z=0;z<11;z++) if(x==2||x==12||z==0||z==10||y%5==4) t.set(x,y,z,M); t.set(1,0,5,(Stuff)j[1]); } s.append(" "+g+":"+Tall.lost(t,1,g,2,10,0)); } System.out.println(s); }
        // a street: every house joined by paving to a tower at its end
        for(int q=0;q<3;q++){ StringBuilder s=new StringBuilder(q==0?"street of 3 houses           ":q==1?"the same, paved, no tower    ":"the same, paved to the tower "); for(double g:new double[]{.3,.45,.6,.8,1,1.3}){ Town t=new Town(); for(int k=0;k<3;k++) t.house(11*k,2,9,7,4,S,C); if(q>0) t.box(0,0,1,31,0,1,Stuffs.ROOF); if(q==2) t.box(31,0,2,34,0,2,K); for(int y=0;y<80&&q==2;y++) for(int x=35;x<=45;x++)for(int z=0;z<11;z++) if(x==35||x==45||z==0||z==10||y%5==4) t.set(x,y,z,M); s.append(" "+g+":"+Tall.lost(t,31,g,2,10,4)); } System.out.println(s); } }
    }
}
