package ua.zentix.destruction.law;
import java.util.*;
import ua.zentix.base.api.Material;
/** A chain of charges along two houses, outside the game: what it costs, by parts. Chain <charges> <kg> <ticks between> */
final class Chain {
    static Stuff S(Material m){return Stuff.of(m,1).even();}
    public static void main(String[] a){
        int n=Integer.parseInt(a[0]);double kg=Double.parseDouble(a[1]),every=Double.parseDouble(a[2])*.05;
        Map<Long,Stuff> g=new HashMap<>();
        Stuff b=S(Material.BOARDS),br=S(Material.BRICK),gl=S(Material.GLASS),soil=S(Material.SOIL);
        List<int[]> bl=new ArrayList<>();
        for(int h=0;h<2;h++)for(int s=0;s<2;s++)for(int x=0;x<=10;x++)for(int z=0;z<=8;z++)for(int y=0;y<4;y++){boolean side=x==0||x==10||z==0||z==8;if(y<3&&!side)continue;if(s==0&&x==5&&z==0&&y<2)continue;Stuff w=y==3?b:y==1&&z%8==0&&x%3==2&&x<9?gl:h==0?br:b;int q[]={16*h+x,4*s+y,z};bl.add(q);g.put(Places.key(q[0],q[1],q[2]),w);}
        Cells c=(x,y,z)->y<0?soil:g.getOrDefault(Places.key(x,y,z),Stuff.AIR);
        for(int round=0;round<3;round++){
            List<Ruin.Charge> l=new ArrayList<>();for(int i=0;i<n;i++)l.add(new Ruin.Charge(1+i,0,-3,kg,List.of(),i*every));
            for(var t:Many.TIME)t.reset();long t0=System.nanoTime();
            Ruin r=Ruin.of(c,bl,l);long t1=System.nanoTime();int gone=0;for(Ruin.Answer w:r.work())gone+=w.gone().size();long t2=System.nanoTime();
            System.out.printf(Locale.ROOT,"%d charges of %.0f kg: %d events, %d of %d gone, made in %.2f, worked in %.2f s, play %.2f; bare %.2f air %.2f fronts %.2f faces %.2f off %.2f rests %.2f%n",n,kg,r.events(),gone,bl.size(),(t1-t0)/1e9,(t2-t1)/1e9,0.,Many.TIME[0].sum()/1e9,Many.TIME[1].sum()/1e9,Many.TIME[2].sum()/1e9,Many.TIME[3].sum()/1e9,Many.TIME[4].sum()/1e9,Many.TIME[5].sum()/1e9);
        }
    }
}
