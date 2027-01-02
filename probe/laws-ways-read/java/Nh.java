package ua.zentix.destruction.law;
import java.util.*;
import front.OneFront;
/** A house one storey: a closed corridor with a door to a hall, a corridor beyond it. */
final class Nh { 
 /** closed corridor house, door in the middle; hall blocks of open ground; then two houses with an alley of `wide` between them, away deep */
 static Map<Long,Stuff> house(int arm,int hall,int away,int wide,Stuff wall){ Map<Long,Stuff> of=new HashMap<>();
  for(int x=-arm-1;x<=arm+1;x++)for(int z=-1;z<=wide;z++)for(int y=0;y<=3;y++) if(y==3||z==-1||z==wide||Math.abs(x)==arm+1) of.put(Turned.key(x,y,z),wall);
  of.remove(Turned.key(1,0,wide)); of.remove(Turned.key(1,1,wide));
  for(int side=0;side<2;side++) for(int x=0;x<=5;x++)for(int z=0;z<away;z++)for(int y=0;y<=3;y++) if(y==3||z==0||z==away-1||x==0||x==5) of.put(Turned.key(side==0?-1-x:wide+x,y,wide+1+hall+z),wall);
  return of; }
 public static void main(String[] a){ int shown=0; for(Stuff wall:new Stuff[]{Stuffs.BRICK,Stuffs.MASONRY,Stuffs.CONCRETE,Stuffs.METAL})for(int wide=1;wide<=3;wide++)for(int arm=2;arm<=7;arm++)for(int hall=8;hall<=16;hall+=2)for(int away=4;away<=10;away+=3){ Map<Long,Stuff> of=house(arm,hall,away,wide,wall); Town t=new Town(); List<int[]> at=new ArrayList<>(); of.forEach((q,s)->{int[] p=Turned.at(q); t.set(p[0],p[1],p[2],s); at.add(p);});
   for(double kg:new double[]{.05,.2,.5,2,8}){ Blown b=new Blown(t,Blown.stand(t,at),new int[]{0,1,0},kg,0); int n=0; for(int o=0;o<b.peak.length;o++) if(b.peak[o]!=b.peak[o]||b.lasts[o]!=b.lasts[o]||b.comes[o]!=b.comes[o]) n++; if(n>0&&shown++<12) System.out.println(wall.name()+" wide "+wide+" arms "+arm+" hall "+hall+" way "+away+" kg "+kg+": faces NaN "+n+" of "+b.peak.length+" last "+b.last); } } System.out.println(shown+" cases"); if(a.length>0){ int w=Integer.parseInt(a[0]); Map<Long,Stuff> of=house(Integer.parseInt(a[1]),Integer.parseInt(a[2]),Integer.parseInt(a[3]),w,Stuffs.BRICK); Town t=new Town(); List<int[]> at=new ArrayList<>(); of.forEach((q,s)->{int[] p=Turned.at(q); t.set(p[0],p[1],p[2],s); at.add(p);}); long q=System.nanoTime(); System.out.println("burst begins, "+at.size()+" blocks"); var l=Blown.burst(t,at,0,1,0,Double.parseDouble(a[4])); System.out.println("lost "+l.size()+" in "+(System.nanoTime()-q)/1e9+" s, when NaN "+l.stream().filter(g->g.when()!=g.when()).count()); } } }
