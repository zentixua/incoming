package ua.zentix.destruction.law;
import java.util.*;
final class Again {
    static final Stuff B=Stuffs.BOARDS,L=Stuffs.LOG,K=Stuffs.BRICK,M=Stuffs.MASONRY,C=Stuffs.CONCRETE,G=Stuffs.GLASS,F=Stuffs.FENCE,T=Stuffs.TRIFLE,V=Stuffs.LEAVES,R=Stuffs.ROCK,A=Stuff.AIR;
    static Town hall(Town t,int x,int z,int w,int d,int f,Stuff wall,Stuff fl){for(int s=0;s<f;s++){t.house(x,z,w,d,4,wall,fl);break;}
        for(int s=0;s<f;s++){int y=5*s;t.box(x,y,z,x+w-1,y+3,z+d-1,wall).box(x+1,y,z+1,x+w-2,y+3,z+d-2,A).box(x,y+4,z,x+w-1,y+4,z+d-1,fl);}return t;}
    static final Map<String,Town> ALL=new LinkedHashMap<>();
    static Town balconies(){Town t=hall(new Town(),0,0,11,9,4,K,C);for(int s=0;s<4;s++)t.box(3,5*s+4,-3,7,5*s+4,-1,C).box(3,5*s+5,-3,7,5*s+5,-3,F).set(3,5*s+5,-2,F).set(7,5*s+5,-2,F).box(4,5*s,0,4,5*s+1,0,Stuffs.DOOR);return t;}
    static Town woodBalcony(){Town t=hall(new Town(),0,0,11,9,2,B,B);return t.box(0,9,-4,10,9,-1,B).box(0,10,-4,10,11,-4,B);}
    static Town lamps(){Town t=hall(new Town(),0,0,15,15,1,M,C);for(int x=3;x<15;x+=4){t.box(x,1,7,x,3,7,T);}return t.box(7,2,3,7,3,3,F).box(6,1,2,8,1,4,Stuffs.GOODS);}
    static Town chains(Stuff ch){Town t=new Town().box(0,0,0,0,9,8,M).box(12,0,0,12,9,8,M).box(0,10,0,12,10,8,C);for(int x:new int[]{3,9})for(int z:new int[]{1,7})t.box(x,5,z,x,9,z,ch);return t.box(3,4,1,9,4,7,B);}
    static Town hungRoof(){Town t=Examiner.Buildings0(0,new Town());Examiner.Buildings0(13,t);return t.box(5,15,0,12,15,4,B).box(5,16,0,12,16,0,F).box(5,16,4,12,16,4,F);}
    static Town half(){Town t=hall(new Town(),0,0,9,9,2,K,C);hall(t,7,0,0,0,0,K,C);t.box(6,10,0,14,24,8,M).box(7,10,1,13,23,7,A).box(10,0,0,14,9,0,M).box(14,0,0,14,9,8,M).box(10,0,8,14,9,8,M);return t;}
    static Town flatRoof(){Town t=new Town();for(int x=0;x<=24;x+=8)for(int z=0;z<=24;z+=8)t.box(x,0,z,x,4,z,C);return t.box(0,5,0,24,5,24,C);}
    static Town flatWood(){Town t=new Town();for(int x=0;x<=20;x+=10)for(int z=0;z<=20;z+=10)t.box(x,0,z,x,4,z,L);return t.box(0,5,0,20,5,20,B).box(0,6,0,20,6,20,B);}
    static Town towerHall(int gap){Town t=hall(new Town(),0,0,21,21,2,M,C);int x=21+gap;t.box(21,9,10,20+gap,9,10,C);t.box(x,0,8,x+4,29,12,M).box(x+1,0,9,x+3,29,11,A);for(int y=4;y<30;y+=5)t.box(x,y,8,x+4,y,12,M);return t;}
    static Town pier(int w,int d){Town t=new Town();for(int x:new int[]{0,20-w})for(int z:new int[]{0,8})t.box(x,0,z,x+w-1,7,z+d-1,M);return t.box(0,8,0,19,9,8+d-1,M);}
    static Town glassFoot(){return new Town().box(0,0,0,8,2,0,G).box(0,3,0,8,12,0,M).box(0,0,1,0,12,6,M).box(8,0,1,8,12,6,M).box(0,13,0,8,13,6,C);}
    static Town awning(){Town t=hall(new Town(),0,0,11,9,2,K,C);for(int k=0;k<3;k++)t.box(0,6-k,-1-k,10,6-k,-1-k,B);return t;}
    static Town chapel(){Town t=hall(new Town(),0,0,9,13,1,M,B);for(int z=2;z<13;z+=4)for(int s:new int[]{-1,9})t.box(s,0,z,s,2,z,M);t.box(2,5,2,6,14,6,M).box(3,5,3,5,14,5,A).box(2,15,2,6,15,6,B);return t;}
    static Town treehouse(){Town t=new Town().box(5,0,5,5,14,5,L).box(2,7,2,8,7,8,B).box(2,8,2,8,10,8,B).box(3,8,3,7,10,7,A).box(5,8,5,5,14,5,L).box(2,11,2,8,11,8,B);for(int x=2;x<=8;x++)for(int z=2;z<=8;z++)for(int y=13;y<16;y++)if(t.at(x,y,z)==A&&Math.abs(x-5)+Math.abs(z-5)<5)t.set(x,y,z,V);return t;}
    static{ALL.put("balconies",balconies());ALL.put("wood balcony 4 deep",woodBalcony());ALL.put("hall with lamps",lamps());ALL.put("platform on chains (trifle)",chains(T));ALL.put("platform on fences",chains(F));ALL.put("roof between towers",hungRoof());ALL.put("tower half over neighbour",half());ALL.put("flat roof 25x25 concrete",flatRoof());ALL.put("flat roof 21x21 wood",flatWood());ALL.put("tower+hall gap1",towerHall(1));ALL.put("glass shopfront",glassFoot());ALL.put("awning",awning());ALL.put("chapel, tower on roof",chapel());ALL.put("treehouse",treehouse());ALL.put("pier2",pier(2,1));ALL.put("pier3",pier(3,1));}
    static void h(String n,Town t,int ax,int[] sl,int[]... b){Examiner.hang(t,Examiner.at(t),n,ax,sl,b);}
    public static void main(String[] a){
        for(var e:ALL.entrySet()){int[][] at=Examiner.at(e.getValue());Stand s=new Stand(e.getValue(),at[0],at[1],at[2]);s.settle();int over=0,most=0,som=0;int[] w=null;int step=at[0].length>1200?3:1;for(int i=0;i<s.n;i+=step){Stand q=new Stand(e.getValue(),at[0],at[1],at[2]);q.here[i]=false;q.settle();int f=Examiner.fell(q);if(f>0)som++;if(f>.03*s.n)over++;if(f>most){most=f;w=new int[]{s.x[i],s.y[i],s.z[i]};}}
            System.out.printf("%-28s %5d untouched %d %s| mined: some %d over3%% %d most %d at %s%n",e.getKey(),s.n,s.lost(),s.lost()>0?Examiner.kinds(s):"",som,over,most,Arrays.toString(w));}
        for(int g=1;g<=4;g++)h("tower tied by 1x1 to the floor of a hall, gap "+g+", tower foot gone",towerHall(g),2,null,Examiner.b(21+g,0,8,25+g,2,12));
        for(int g=1;g<=3;g++){Town q=towerHall(g);q.set(20,9,10,C);h("  gap "+g+", hall alone kept only its floor tie",q,2,null,Examiner.b(21+g,0,8,25+g,8,12));}
        h("half tower: its own side's foot gone",half(),2,new int[]{0,4,8},Examiner.b(10,0,0,14,9,8));
        h("half tower: neighbour's right wall gone",half(),2,new int[]{0,4,8},Examiner.b(8,0,0,8,9,8));
        h("roof between towers: left end cut",hungRoof(),2,new int[]{0,2},Examiner.b(5,15,0,5,16,4));
        h("chains: two of four cut",chains(T),2,new int[]{1,7},Examiner.b(3,6,1,3,6,7));h("chains: three of four",chains(T),2,new int[]{1,7},Examiner.b(3,6,1,3,6,7),Examiner.b(9,6,1,9,6,1));h("fences: three of four",chains(F),2,new int[]{1,7},Examiner.b(3,6,1,3,6,7),Examiner.b(9,6,1,9,6,1));
        h("glass front: glass out",glassFoot(),2,new int[]{0,3},Examiner.b(0,0,0,8,2,0));h("glass front: side walls' ground storey out, glass stays",glassFoot(),2,new int[]{0,3},Examiner.b(0,0,1,8,2,6));
        h("flat roof: four inner posts",flatRoof(),2,new int[]{0,8,12},Examiner.b(8,0,8,16,4,16));h("flat wood: middle post",flatWood(),2,new int[]{0,10},Examiner.b(10,0,10,10,4,10));
        h("treehouse: trunk cut at 3",treehouse(),2,new int[]{5},Examiner.b(5,3,5,5,3,5));
        h("balconies: front wall storey 2",balconies(),2,new int[]{-2,0,4},Examiner.b(0,5,0,10,8,0));
        h("chapel: front and one side wall",chapel(),2,new int[]{0,4,8},Examiner.b(0,0,0,0,3,12),Examiner.b(-1,0,0,-1,3,12),Examiner.b(0,0,0,8,3,0));
        // a stone house joined to another: cut all the walls of one under its floors
        {Town t=hall(new Town(),0,0,9,9,4,K,C);hall(t,8,0,9,9,4,K,C);h("two brick houses with one wall between, all other walls of the right one's ground storey gone",t,2,new int[]{0,4,8},Examiner.b(9,0,0,16,3,8));}
        for(int w=1;w<=5;w++)for(int d=1;d<=1;d++){Town t=pier(w,d);System.out.printf(Locale.ROOT,"piers %d wide x %d, 8 high: shake along %.3g g, wind along %.3g m/s%n",w,d,Ways.from(t,.005,50,g->new Cases.Shake(g,0)),Math.sqrt(Ways.from(t,1,1e7,p->new Cases.Wind(p,0))/.6));}
        // posts with a side stair, short corbels, diagonal decorations
        for(int k=0;k<8;k++){Town t=Examiner5.frame(0,L);String n="none";for(int z:new int[]{0,8}){if(k==1){t.box(1,0,z,2,0,z,L).set(1,1,z,L);n="3-block heap of steps at the foot";}if(k==2){for(int i=0;i<3;i++)t.set(1+i,3+i,z,L);n="slant of 3 from a post into the air";}if(k==3){for(int i=0;i<3;i++)t.set(1+i,5+i,z,L);n="slant of 3 under the deck";}if(k==4){for(int i=0;i<3;i++)t.set(1+i,2-i,z,L);n="slant of 3, post to ground";}if(k==5){t.box(1,3,z,1,4,z,L).box(2,4,z,2,5,z,L).set(3,5,z,L);n="bracket zigzag in the air";}if(k==6){for(int i=0;i<3;i++)t.set(1+i,5+i,z,B);n="boards slant under the deck";}if(k==7){for(int i=1;i<8;i++)t.set(i,i,z,Stuffs.GOODS);n="hay slant whole";}}
            System.out.printf(Locale.ROOT,"deck on logs, %-40s shake %.3g g%n",n,Ways.from(t,.005,50,g->new Cases.Shake(g,0)));}
        Examiner3.OK.clear();Examiner3.OK.putAll(ALL);Examiner3.main(new String[]{"same","300"});Examiner3.main(new String[]{"order","320"});
    }
}
