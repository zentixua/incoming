package ua.zentix.destruction.law;
import java.util.*;
import java.util.function.*;
final class Tall {
    static final Stuff K=Stuffs.BRICK,S=Stuffs.MASONRY,C=Stuffs.CONCRETE,B=Stuffs.BOARDS,L=Stuffs.LOG,A=Stuff.AIR,G=Stuffs.GLASS,M=Stuffs.METAL,F=Stuffs.FENCE,V=Stuffs.LEAVES,T=Stuffs.TRIFLE;
    static List<int[]> at(Town t){ return Trial.blocks(t,-4,0,-4,90,140,90); }
    /** how many of the blocks with x below cut go; and of the rest */
    static String lost(Town t,int cut,double g,double beat,double sec,int way){ Stand s=Blown.stand(t,at(t)); s.shake(g,way,beat,sec); int a=0,b=0,na=0,nb=0; for(int i=0;i<s.n;i++){ if(s.x[i]<cut){na++; if(!s.here[i])a++;} else {nb++; if(!s.here[i])b++;} } return a+"/"+na+(nb>0?"+"+b+"/"+nb:""); }
    static Town shaft(Town t,int x,int w,int h,Stuff wall,Stuff floor){ for(int y=0;y<h;y++){ for(int i=0;i<w;i++)for(int k=0;k<w;k++){ boolean o=i==0||k==0||i==w-1||k==w-1; if(o) t.set(x+i,y,k,wall); else if(y%5==4) t.set(x+i,y,k,floor);} } return t; }
    static final double[] GS={.1,.15,.2,.3,.45,.6,.8,1,1.5,2};
    static void row(String n,Supplier<Town> t,int cut){ for(int way:new int[]{0,4}){ StringBuilder s=new StringBuilder(String.format("%-44s %s",n,way==0?"x":"z")); for(double g:GS) s.append(" "+g+":"+lost(t.get(),cut,g,2,10,way)); System.out.println(s); } }
    public static void main(String[] a){
        System.out.println("off="+System.getProperty("off"));
        switch(a[0]){
        case "high"->{ for(Object[] o:new Object[][]{{"brick 7",7,K,C},{"brick 5 board floors",5,K,B},{"concrete 7",7,C,C}}) for(int h:new int[]{15,20,21,22,25,30,40,60,80}) row(o[0]+" shaft high "+h,()->shaft(new Town(),0,(int)o[1],h,(Stuff)o[2],(Stuff)o[3]),999); }
        case "link"->{ // a cottage beside a mast: how it fares alone, and with one thing that joins them
            for(Object[] o:new Object[][]{{"brick house",K,C},{"stone house, boards",S,B},{"brick house, boards",K,B}}) { Supplier<Town> h=()->new Town().house(0,0,9,7,4,(Stuff)o[1],(Stuff)o[2]).box(3,0,0,3,1,0,A).box(6,1,0,6,2,0,A);
              row(o[0]+" alone",h,10);
              for(Object[] j:new Object[][]{{"fence",F},{"leaves",V},{"boards",B},{"torch",T}}) { row("  + mast 60 of metal, joined by "+j[0],()->{Town t=h.get(); return t.box(11,0,2,13,59,4,M).box(9,0,3,10,0,3,(Stuff)j[1]);},11); }
              row("  + the mast, not joined",()->h.get().box(11,0,2,13,59,4,M),11);
              row("  + a log pole 60 on its roof",()->h.get().box(4,5,3,4,64,3,L),999);
              row("  + a log pole 15 on its roof",()->h.get().box(4,5,3,4,19,3,L),999); } }
        case "two"->{ // a tower of brick and the same with things
            Supplier<Town> t=()->shaft(new Town(),0,7,21,K,C); row("tower 21",t,999); for(int p:new int[]{1,10,30,60}) row("  + pole of fence "+p,()->t.get().box(0,21,0,0,20+p,0,F),999); for(int p:new int[]{1,10,30,60}) row("  + vine/leaves "+p,()->t.get().box(0,21,0,0,20+p,0,V),999); } }
    }
}
