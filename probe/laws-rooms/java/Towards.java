package ua.zentix.destruction.law;
import java.util.*;
import java.util.stream.*;
/** Where each form goes as its steps grow finer: blocks lost in three houses at the given weights. Args: weights. */
final class Towards {
    public static void main(String[] a) {
        double[] fine = {1, .5, .25, .125};
        List<double[]> jobs = new ArrayList<>();
        for (int h = 0; h < 3; h++) for (String kg : a) for (int f = 0; f < 2; f++) for (double s : fine) if (f == 1 || s > .2) jobs.add(new double[]{h, Double.parseDouble(kg), f, s});
        Map<String, String> out = new LinkedHashMap<>();
        List<Integer> got = jobs.parallelStream().map(j -> { Town t = (Town) Home.OF[(int) j[0]][1]; int[] c = {4, 1, 5}; return (j[2] == 0 ? Joined.lost(t, Trial.blocks(t), null, c, j[1], 0, j[3]) : RoomsDoor.lost(t, Trial.blocks(t), null, c, j[1], 0, j[3])).size(); }).toList();
        for (int i = 0; i < got.size(); i++) out.merge(Home.OF[(int) jobs.get(i)[0]][0] + " " + jobs.get(i)[1] + " kg, " + (jobs.get(i)[2] == 0 ? "older" : "new"), " " + got.get(i), String::concat);
        out.forEach((k, v) -> System.out.println(k + ":" + v));
    }
}
