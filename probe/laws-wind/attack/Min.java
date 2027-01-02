package ua.zentix.destruction.law;
import java.util.*;
import java.util.function.*;
/** Least building that still shows it. */
final class Min {
    static Fz copy(Collection<int[]> l,Fz of){ Fz f=new Fz(); for(int[] p:l) f.set(p[0],p[1],p[2],of.t.at(p[0],p[1],p[2])); return f; }
    static Fz shrink(Fz f,Predicate<Fz> bad,double sec){ long end=System.nanoTime()+(long)(sec*1e9); int[] b=f.box();
        // whole slabs first, then pieces, then blocks
        boolean any=true; while(any&&System.nanoTime()<end){ any=false; b=f.box(); for(int th:new int[]{6,3,2,1}) for(int ax=0;ax<3;ax++) for(int c=b[ax];c<=b[3+ax];c+=th){ int A=ax,C=c,T=th; List<int[]> l=f.list(); l.removeIf(p->p[A]>=C&&p[A]<C+T); if(l.size()==f.at.size()||l.isEmpty()) continue; Fz g=copy(l,f); if(bad.test(g)){f=g;any=true;} if(System.nanoTime()>end) return f; }
            for(int sz:new int[]{16,8,4,2,1}){ List<int[]> all=f.list(); for(int i=0;i<all.size()&&System.nanoTime()<end;){ List<int[]> l=new ArrayList<>(all); l.subList(i,Math.min(l.size(),i+sz)).clear(); if(!l.isEmpty()){ Fz g=copy(l,f); if(bad.test(g)){f=g;all=l;any=true;continue;} } i+=sz; } } }
        return f; }
    static boolean still(Fz g){ Stand s=g.st(); s.settle(); return s.lost()==0; }
    public static void main(String[] a){ Fz f=Fz.of(Integer.parseInt(a[1])); double x=Double.parseDouble(a[2]),z=Double.parseDouble(a[3]),v=Double.parseDouble(a[4]),s1=Double.parseDouble(a[5]),s2=Double.parseDouble(a[6]); int kk=Integer.parseInt(a[7]); double[] d={x,z};
        Predicate<Fz> bad=switch(a[0]){
            case "at20"->g->still(g)&&Fuzz.w(g,20,d,s1)>0;
            // the longer takes much more / less
            case "more"->g->g.at.size()>8&&still(g)&&Fuzz.w(g,v,d,s1)==0&&Fuzz.w(g,v,d,s2)>.8*g.at.size();
            case "less"->g->still(g)&&Fuzz.w(g,v,d,s1)-Fuzz.w(g,v,d,s2)>=Math.max(3,.2*g.at.size());
            case "turnw"->g->{ Stand s=g.st(); s.wind(Fuzz.q(v),x,z,3); Fz h=g.turned(kk); double[] e=Fz.tv(x,z,kk); Stand u=h.raw(1); u.wind(Fuzz.q(v),e[0],e[1],3); return still(g)&&Fz.diff(g,s,h,u,kk)>0; };
            case "turns"->g->{ Stand s=g.st(); int way=x!=0?0:4; s.shake(v,way,2,10); Fz h=g.turned(kk); Stand u=h.raw(1); u.shake(v,(kk&1)==0?way:4-way,2,10); return still(g)&&Fz.diff(g,s,h,u,kk)>0; };
            case "slens"->g->still(g)&&Fuzz.k(g,v,x!=0?0:4,2,s1)-Fuzz.k(g,v,x!=0?0:4,2,s2)>=Math.max(3,.2*g.at.size());
            default->throw new Error(); };
        if(!bad.test(f)){System.out.println("does not show"); return;}
        f=shrink(f,bad,Double.parseDouble(a.length>8?a[8]:"40")); System.out.println(Arrays.toString(a)+" least "+f.at.size()); Stand s=f.st();
        if(a[0].startsWith("turns")||a[0].equals("slens")) s.shake(v,x!=0?0:4,2,a[0].equals("slens")?s1:10); else s.wind(Fuzz.q(a[0].equals("at20")?20:v),x,z,a[0].equals("more")?s2:a[0].equals("turnw")?3:s1); System.out.println(f.pic(s)+" capital: lost "+s.lost()); 
        if(a[0].equals("less")||a[0].equals("slens")){ s=f.st(); if(a[0].equals("less")) s.wind(Fuzz.q(v),x,z,s2); else s.shake(v,x!=0?0:4,2,s2); System.out.println("other "+f.pic(s)); }
        if(a[0].startsWith("turn")){ Fz h=f.turned(kk); Stand u=h.raw(1); double[] e=Fz.tv(x,z,kk); if(a[0].equals("turnw")) u.wind(Fuzz.q(v),e[0],e[1],3); else {int way=x!=0?0:4; u.shake(v,(kk&1)==0?way:4-way,2,10);} System.out.println("turned "+h.pic(u)); } }
}
