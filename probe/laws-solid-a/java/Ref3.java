package ua.zentix.destruction.law;
import java.util.*; import java.util.stream.*;
final class Ref3 { public static void main(String[] a){
 if(a[0].equals("air")){ Stuff W=Stuffs.BOARDS,G=Stuffs.GLASS,O=Stuff.AIR;
  for(int y:new int[]{0,20})for(double k:new double[]{3,19}){Town t=new Town().box(0,y,0,8,y+4,6,W).box(1,y+1,1,7,y+3,5,O);System.out.println("wooden box at height "+y+", "+k+" kg inside: "+Door.lost(t,Look.blocks(t),null,new int[]{4,y+2,3},k,0,1).size()+" of "+Look.blocks(t).size());}
  for(int y:new int[]{0,20})for(double g:new double[]{3,10}){Town t=new Town().box(0,y,0,8,y+4,6,W).box(1,y+1,1,7,y+3,5,O);System.out.println("height "+y+" shaken "+g+" g: "+Door.lost(t,Look.blocks(t),null,null,0,g,1).size());}
  Town t=Ref.two(true,0);for(int x=9;x<12;x++)System.out.println("link block "+x+" mined: "+Door.lost(t,Look.blocks(t),new int[]{x,22,3,x,22,3},null,0,0,1).size()+" of "+Look.blocks(t).size()); }
 if(a[0].equals("turn")){Town t=Scenes.home(2);List<int[]> l=Look.blocks(t);for(double k:new double[]{10,19}){Set<Long> r=Ref.keys(Door.lost(t,l,null,new int[]{4,1,5},k,0,1));System.out.print(k+" kg, same blocks shuffled and not turned: off ");List<int[]> m=new ArrayList<>(l);Collections.shuffle(m,new Random(1));System.out.println(Judge.off(r,Ref.keys(Door.lost(t,m,null,new int[]{4,1,5},k,0,1))));}}
 if(a[0].equals("stone")){Town t=Scenes.home(2);List<int[]> l=Look.blocks(t);int[] c=Arrays.stream(a,1,4).mapToInt(Integer::parseInt).toArray();double[] q=IntStream.range(0,10).mapToDouble(i->Math.pow(19,(i+.5)/10)).toArray();Mark.sheet("stone house "+Arrays.toString(c),l.size(),q,Math.log(19)/10,(kg,f)->new Charge(t,l,c,kg,Bear.STEP*f).run(120,1).d.lost(),false,0,0);}
}}
