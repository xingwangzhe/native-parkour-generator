package io.github.xingwangzhe.nativeparkour;

import java.util.*;
import io.github.xingwangzhe.nativeparkour.SpatialCoursePlan.*;

public class SpatialCoursePlanTest {
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private static Edge pair(int a,int b){return new Edge(Math.min(a,b),Math.max(a,b));}
    private static void path(Course c,List<Integer> path,Set<Edge> edges){
        for(int i=1;i<path.size();i++)check(edges.contains(pair(path.get(i-1),path.get(i))),"non-connected path");
        check(new HashSet<>(path).size()==path.size(),"path visits tile twice");
    }
    private static void validate(Course c){
        check(c.equals(SpatialCoursePlan.create(c.seed(),c.steps(),c.width(),c.depth(),c.height(),c.paths())),"non-reproducible");
        check(c.actualWidth()<=c.width()&&c.actualDepth()<=c.depth(),"footprint too large");
        check(c.spine().size()==c.steps()+1,"incorrect length");
        check(c.blocks()==c.tiles().size()*49L,"block count");
        check(c.tiles().get(c.spine().getFirst()).material()==CoursePlan.Material.START,"start");
        check(c.tiles().get(c.spine().getLast()).material()==CoursePlan.Material.FINISH,"finish");
        check(c.tiles().get(c.spine().getFirst()).x()==0&&c.tiles().get(c.spine().getFirst()).z()==0,"start origin");
        check(c.tiles().get(c.spine().getFirst()).y()==0&&c.tiles().get(c.spine().getLast()).y()==c.height(),"bad rise");
        Set<Cell> cells=new HashSet<>();
        for(int i=0;i<c.tiles().size();i++){
            var t=c.tiles().get(i);
            check(t.id()==i&&t.y()>=0&&t.y()<=c.height(),"tile index or elevation");
            check(t.x()%8==0&&t.z()%8==0&&cells.add(new Cell(t.x(),t.z())),"overlap");
        }
        Set<Edge> edges=new HashSet<>(c.edges());
        check(edges.size()==c.edges().size(),"duplicate edge");
        Map<Integer,List<Integer>> adj=new HashMap<>();
        for(var e:edges){
            var a=c.tiles().get(e.from());var b=c.tiles().get(e.to());
            check(Math.abs(a.x()-b.x())+Math.abs(a.z()-b.z())==8,"not a one-block gap");
            check(Math.abs(a.y()-b.y())<=1,"unreachable rise");
            adj.computeIfAbsent(e.from(),k->new ArrayList<>()).add(e.to());
            adj.computeIfAbsent(e.to(),k->new ArrayList<>()).add(e.from());
        }
        path(c,c.spine(),edges);
        Set<Integer> seen=new HashSet<>();
        Deque<Integer> queue=new ArrayDeque<>();queue.add(c.spine().getFirst());seen.add(queue.getFirst());
        while(!queue.isEmpty())for(int next:adj.getOrDefault(queue.removeFirst(),List.of()))if(seen.add(next))queue.add(next);
        check(seen.size()==c.tiles().size(),"disconnected geometry");
        if(c.paths()>1)check(!c.forks().isEmpty(),"no actual fork");
        else check(c.forks().isEmpty(),"unexpected fork");
        for(var fork:c.forks()){
            Set<Integer> markers=new HashSet<>();
            check(fork.paths().size()==c.paths(),"wrong path count");
            for(var branch:fork.paths()){
                check(branch.nodeIds().getFirst()==fork.entry()&&branch.nodeIds().getLast()==fork.exit(),"bad merge or entry");
                check(branch.nodeIds().size()>=3&&branch.nodeIds().contains(branch.marker()),"bad branch marker");
                check(markers.add(branch.marker()),"duplicate marker");
                path(c,branch.nodeIds(),edges);
            }
            for(var branch:fork.paths())for(int marker:markers)if(marker!=branch.marker())check(!branch.nodeIds().contains(marker),"marker not exclusive");
        }
    }
    private static void reject(int steps,int width,int depth,int rise,int paths){
        try{SpatialCoursePlan.create(0,steps,width,depth,rise,paths);throw new AssertionError("accepted invalid geometry");}
        catch(IllegalArgumentException expected){}
    }
    public static void main(String[] args){
        int count=0;
        for(long seed=0;seed<100;seed++)for(int paths=1;paths<=4;paths++)for(int rise:new int[]{0,3,20}){
            validate(SpatialCoursePlan.create(seed,36,71,159,rise,paths)); count++;
        }
        for(long seed:new long[]{Long.MIN_VALUE,Long.MAX_VALUE})for(int paths=1;paths<=4;paths++){
            validate(SpatialCoursePlan.create(seed,6,55,31,6,paths));
            validate(SpatialCoursePlan.create(seed,160,255,255,80,paths));
            // End a route on the branch fan-in connector, not just a stripe boundary.
            validate(SpatialCoursePlan.create(seed,8,55,63,8,paths));count+=3;
        }
        // Spatiality: both X and Z travel, a true continuous climb and multiple forks.
        var sample=SpatialCoursePlan.create(721,20,55,79,12,3);
        validate(sample);count++;
        Set<Integer> xDirections=new HashSet<>(),zDirections=new HashSet<>();
        for(int i=1;i<sample.spine().size();i++){
            var a=sample.tiles().get(sample.spine().get(i-1));var b=sample.tiles().get(sample.spine().get(i));
            xDirections.add(Integer.signum(b.x()-a.x())); zDirections.add(Integer.signum(b.z()-a.z()));
        }
        check(xDirections.containsAll(List.of(-1,1))&&zDirections.contains(1)&&sample.forks().size()>=2,"no true switchback / branch");
        reject(5,55,31,0,3);reject(161,255,255,0,3);reject(6,30,31,0,3);reject(6,55,6,0,3);
        reject(6,55,23,7,3);reject(6,55,23,0,5);reject(36,31,7,0,1);reject(6,55,15,0,3);
        System.out.println("PASS "+count+" spatial geometry/fork cases and 8 rejected spatial parameters");
    }
}
