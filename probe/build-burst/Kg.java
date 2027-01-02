package ua.zentix.destruction.law;
import java.util.*;
import ua.zentix.base.api.Material;
final class Kg {
    public static void main(String[] a) {
        Stuff soil=Stuff.of(Material.SOIL,1),b=Stuff.of(Material.BOARDS,1),br=Stuff.of(Material.BRICK,1),gl=Stuff.of(Material.GLASS,1);
        Ruin.Land l=new Ruin.Land(){public Stuff at(int x,int y,int z){if(y<0)return soil;if(x<0||z<0||x>12||z>10||y>7)return Stuff.AIR;if(y%4==3)return b;boolean side=x==0||x==12||z==0||z==10||x==6&&z!=5;return !side?Stuff.AIR:y%4==1&&(x+z)%3==0?gl:br;}public boolean empty(int x,int y,int z){return false;}};
        Ruin.warm(System.nanoTime()+6_000_000_000L);
        for(double kg:new double[]{3,6,19,50,100,200,450}) for(int r=0;r<2;r++){
            List<Ruin.Charge> c=List.of(new Ruin.Charge(6,8,5,kg,List.of()));
            long t=System.nanoTime();Ruin q=Ruin.of(l,Ruin.built(l,c,new int[]{-66,-4,-66,80,60,80},Set.of()),c);int n=0;for(int i=0;i<q.events();i++)n+=q.work(i).gone().size();
            System.out.printf(Locale.ROOT,"%.0f kg %s: %d gone, %.2f s%n",kg,r==0?"first":"again",n,(System.nanoTime()-t)/1e9);}
    }
}
