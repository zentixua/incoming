package ua.zentix.destruction.law;
import java.util.*; import java.util.stream.*;
/** A pane, boards or bricks before a wall, laid on it or two blocks off: what it loses of a charge five blocks away. */
final class Shield { public static void main(String[] a){
 for(Stuff w:new Stuff[]{Stuffs.BOARDS,Stuffs.BRICK}) for(int s=0;s<5;s++){ int q=s; double[] ks={.5,1,2,3,4,6,8,12,19};
  System.out.println(w.name()+" wall 13x6, charge 5 off, "+new String[]{"bare","glass laid on it","glass 2 before it","boards laid on it","the same brick laid on it"}[s]+": wall lost "+Arrays.stream(ks).parallel().mapToObj(k->{ Town t=new Town(); t.box(0,0,0,12,5,0,w); if(q==1)t.box(0,0,-1,12,5,-1,Stuffs.GLASS); if(q==2)t.box(0,0,-3,12,5,-3,Stuffs.GLASS); if(q==3)t.box(0,0,-1,12,5,-1,Stuffs.BOARDS); if(q==4)t.box(0,0,-1,12,5,-1,Stuffs.BRICK);
   return Blown.burst(t,Trial.blocks(t),6,1,-5,k).stream().filter(g->g.z()==0).count(); }).toList()); } } }
