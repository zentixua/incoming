package ua.zentix.destruction.law;
import java.util.*; import java.util.stream.*;
/** One charge walked 1 to 16 blocks off a village house: the farther the less. */
final class Off { public static void main(String[] a){ Stuff[][] m={{Stuffs.BOARDS,Stuffs.BOARDS},{Stuffs.BRICK,Stuffs.CONCRETE}};
 for(Stuff[] q:m)for(double k:new double[]{1,2,5,8,19})System.out.println(q[0].name()+" "+k+" kg, 1..16 off: "+IntStream.rangeClosed(1,16).parallel().map(d->{Town h=Twenty.village(q[0],q[1]);return Blown.burst(h,Trial.blocks(h),5,0,-d,k).size();}).boxed().toList()); } }
