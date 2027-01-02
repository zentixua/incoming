package ua.zentix.destruction.law;

import java.util.*;

/** Published houses at published pressures (MARK.md, M3): each alone on flat ground. */
final class Damage {
    record Case(String id, String say, Houses.Kind house, double kt, double high, double at, double least, double most) {}
    static List<Case> cases() {
        Houses.Kind wood = Houses.kind("wood", (Town) Home.OF[0][1]), brick = Houses.kind("brick, wooden floors", Home.house(Stuffs.BRICK, Stuffs.BRICK, Stuffs.BOARDS)), panel = Houses.kind("panels, one storey", Houses.cabin(Stuffs.CONCRETE, Stuffs.CONCRETE)),
            posts = Houses.kind("frame", Houses.frame(5, 31, 13)), big = Houses.kind("large brick", Houses.flats(3, 36, 13, 9, Stuffs.BRICK, Stuffs.BOARDS));
        double ft = .3048;
        return List.of(new Case("a", "wood, 5 psi, 16 kt", wood, 16, 91, Nuke.range(5, 91, 16), .5, 1), new Case("b", "wood, 1.7 psi", wood, 16, 91, Nuke.range(1.7, 91, 16), 0, .15),
            new Case("c", "brick, 5 psi, 29 kt", brick, 29, 152, Nuke.range(5, 152, 29), .5, 1), new Case("d", "brick, 1.7 psi", brick, 29, 152, Nuke.range(1.7, 152, 29), 0, .15),
            new Case("e", "panels, 5 psi, 29 kt", panel, 29, 152, Nuke.range(5, 152, 29), 0, .1), new Case("f", "wood, 3 psi, 22 kt", wood, 22, 500, Nuke.range(3, 500, 22), .5, 1),
            new Case("g", "wood, 2 psi, 22 kt", wood, 22, 500, Nuke.range(2, 500, 22), 0, .25), new Case("h", "wood, 1 Mt, 22,000 ft", wood, 1000, 0, 22000 * ft, .5, 1),
            new Case("i", "frame, 0.13 mile, 15 kt", posts, 15, 580, .13 * 1609, 0, .5), new Case("k", "large brick, 6300 ft, 22 kt", big, 22, 500, 6300 * ft, .5, 1), new Case("l", "large brick, 1 psi", big, 22, 500, Nuke.range(1, 500, 22), 0, .1));
    }

    static Stuff of(Houses.Kind h,int x,int y,int z){return h.town().at(x,y,z);}
    public static void main(String[] a) {
      for(int w=0;w<2;w++) Far.wash(Houses.kinds()[3],-60,1,5,Doors.tnt(900),1);
      int in=0;
      for (Case k : cases()) { double most=0,least=1; StringBuilder s=new StringBuilder(); boolean above=k.id().equals("i"); double R=Math.hypot(k.at(),above?k.high():0);
        for (int way=0;way<2;way++) { var h=k.house(); double near=above?150:100, e=above?k.high()/R:0, f=near*Math.sqrt(1-e*e); int ox=way==0?-(int)f:h.wide()/2, oz=way==0?h.deep()/2:-(int)f, oy=above?(int)(near*e):1;
          Nuke n=new Nuke(k.kt(),k.high()); double div=above?2:1; // the ground doubles it in the air itself
          java.util.function.DoubleUnaryOperator g=r->{double t=r+R-near; return above?Math.sqrt(Math.max(0,t*t-k.high()*k.high())):t;};
          var c=new ua.zentix.laws.seam.Front.Curve(){ public double peak(double r){return n.peak(g.applyAsDouble(r))/div;} public double push(double r){return n.impulse(g.applyAsDouble(r))/div;} };
          var l=Far.wash(h,ox,oy,oz,c,1); int all=0,out=0; for(int i=0;i<h.at()[0].length;i++){Stuff u=of(h,h.at()[0][i],h.at()[1][i],h.at()[2][i]); if(u.form()==Stuff.Form.PANE||above&&u.bend()!=Stuffs.CONCRETE.bend())continue; all++;}
          for(var q:l){Stuff u=of(h,q.x(),q.y(),q.z()); if(u.form()==Stuff.Form.PANE||above&&u.bend()!=Stuffs.CONCRETE.bend())continue; out++;}
          if(way==0) s.append(String.format(Locale.ROOT,"%-2s %-24s %5.1f kPa %.2f s:",k.id(),k.say(),c.peak(near)/1000*div,2*c.push(near)/c.peak(near)));
          s.append(String.format(Locale.ROOT," | %3.0f %% %s",100.*out/all,Far.say(h,l)));
          most=Math.max(most,1.*out/all);least=Math.min(least,1.*out/all); }
        boolean ok=least>=k.least()&&most<=k.most(); if(ok)in++; System.out.printf(Locale.ROOT,"%s asked %.0f to %.0f: %s%n",s,100*k.least(),100*k.most(),ok?"in":"OUT"); }
      System.out.println(in+" of "+cases().size());
    }
}
