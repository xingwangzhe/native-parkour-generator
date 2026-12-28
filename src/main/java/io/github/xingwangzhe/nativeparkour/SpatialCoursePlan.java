package io.github.xingwangzhe.nativeparkour;

import java.util.*;
import io.github.xingwangzhe.nativeparkour.CoursePlan.Material;

/**
 * Seeded, bounded three-dimensional switchback course. Each stripe can contain
 * several independently traversable routes between the same entry and exit.
 * Every tile is a real 7x7 platform separated by one full block of empty space.
 */
public final class SpatialCoursePlan {
    public static final int TILE_WIDTH=7, SPACING=8, HALF=TILE_WIDTH/2;
    public record Cell(int x,int z){}
    public record Tile(int id,int x,int y,int z,Material material){}
    public record Edge(int from,int to){}
    public record Branch(List<Integer> nodeIds,int marker){
        public Branch{nodeIds=List.copyOf(nodeIds);}
    }
    public record Fork(int entry,int exit,List<Branch> paths){
        public Fork{paths=List.copyOf(paths);}
    }
    public record Course(long seed,int steps,int width,int depth,int height,int paths,List<Tile> tiles,List<Edge> edges,List<Integer> spine,List<Fork> forks){
        public Course{
            tiles=List.copyOf(tiles);edges=List.copyOf(edges);spine=List.copyOf(spine);forks=List.copyOf(forks);
        }
        public int actualWidth(){return tiles.stream().mapToInt(Tile::x).max().orElseThrow()-tiles.stream().mapToInt(Tile::x).min().orElseThrow()+TILE_WIDTH;}
        public int actualDepth(){return tiles.stream().mapToInt(Tile::z).max().orElseThrow()-tiles.stream().mapToInt(Tile::z).min().orElseThrow()+TILE_WIDTH;}
        public long blocks(){return (long)tiles.size()*TILE_WIDTH*TILE_WIDTH;}
    }
    private SpatialCoursePlan(){}
    private static final Material[] PALETTE={Material.GRASS,Material.SPRUCE,Material.BRICK,Material.CHERRY,Material.PRISMARINE};
    private static final class Builder{
        final SplittableRandom random; final int mirror;
        final Map<Cell,Integer> ids=new LinkedHashMap<>();
        final List<Tile> tiles=new ArrayList<>();
        final Set<Edge> edges=new LinkedHashSet<>();
        Builder(SplittableRandom random,int mirror){this.random=random;this.mirror=mirror;}
        int tile(Cell cell,int y){
            Integer existing=ids.get(cell);
            if(existing!=null){
                if(tiles.get(existing).y()!=y)throw new IllegalStateException("inconsistent course height");
                return existing;
            }
            int id=tiles.size();ids.put(cell,id);
            tiles.add(new Tile(id,mirror*cell.x()*SPACING,y,cell.z()*SPACING,PALETTE[random.nextInt(PALETTE.length)]));
            return id;
        }
        void mark(int id,Material material){
            var t=tiles.get(id);
            tiles.set(id,new Tile(t.id(),t.x(),t.y(),t.z(),material));
        }
        void edge(int a,int b){
            if(a==b)throw new IllegalStateException("self edge");
            var x=tiles.get(a);var y=tiles.get(b);
            if(Math.abs(x.x()-y.x())+Math.abs(x.z()-y.z())!=SPACING||Math.abs(x.y()-y.y())>1)
                throw new IllegalStateException("non-jumpable edge");
            edges.add(new Edge(Math.min(a,b),Math.max(a,b)));
        }
        int columnHeight(Cell c,int offset,int fallback){
            var id=ids.get(c);return id==null?fallback:tiles.get(id).y()-offset;
        }
    }
    public static Course create(long seed,int steps,int width,int depth,int height,int paths){
        if(steps<6||steps>160||width<31||width>255||depth<7||depth>255||height<0||height>Math.min(80,steps)||paths<1||paths>4)
            throw new IllegalArgumentException("steps 6..160; width 31..255; depth 7..255; rise 0..min(80,steps); paths 1..4");
        int cols=1+(width-TILE_WIDTH)/SPACING,rows=1+(depth-TILE_WIDTH)/SPACING;
        if(rows<paths)throw new IllegalArgumentException("Depth must fit "+paths+" paths (at least "+(TILE_WIDTH+(paths-1)*SPACING)+" blocks)");
        // Plan the main route first. Only whole path-width stripes are used.
        List<Cell> main=new ArrayList<>();
        List<List<Cell>> strips=new ArrayList<>();
        for(int row=0,dir=1;row+paths<=rows;row+=paths,dir=-dir){
            var strip=new ArrayList<Cell>();
            for(int x=dir==1?0:cols-1;x>=0&&x<cols;x+=dir){
                var c=new Cell(x,row);
                main.add(c);strip.add(c);
                if(main.size()==steps+1)break;
            }
            strips.add(strip);
            if(main.size()==steps+1)break;
            if(row+2*paths<=rows){
                int x=strip.getLast().x();
                for(int dz=1;dz<paths;dz++){
                    main.add(new Cell(x,row+dz));
                    if(main.size()==steps+1)break;
                }
            }
            if(main.size()==steps+1)break;
        }
        if(main.size()!=steps+1)throw new IllegalArgumentException("Course will not fit: current footprint permits "+(main.size()-1)+" jumps. Increase width/depth, reduce steps or choose fewer paths.");
        SplittableRandom random=new SplittableRandom(seed);
        int phase=random.nextInt(steps);
        Builder b=new Builder(random,random.nextBoolean()?1:-1);
        List<Integer> spine=new ArrayList<>(main.size());
        List<Fork> forks=new ArrayList<>();
        for(int i=0;i<main.size();i++){
            int id=b.tile(main.get(i),(i*height+phase)/steps);
            if(!spine.isEmpty())b.edge(spine.getLast(),id);
            spine.add(id);
        }
        if(paths>1)for(var strip:strips){
            // A fork with fewer than two edges has no interior waypoint.
            if(strip.size()<3)continue;
            int row=strip.getFirst().z(),endX=strip.getLast().x();
            List<Integer> primary=strip.stream().map(b.ids::get).toList();
            int entry=primary.getFirst(),exit=primary.getLast();
            int exitY=b.tiles.get(exit).y();
            List<Branch> alternatives=new ArrayList<>();
            alternatives.add(new Branch(primary,primary.get(primary.size()/2)));
            List<Integer> left=new ArrayList<>(List.of(entry)),right=new ArrayList<>(List.of(exit));
            int shift=0;
            for(int k=1;k<paths;k++){
                // If the spine traverses the fan-in column to the next stripe, share
                // those real tiles and carry their height offset across this branch.
                // Each connector rises by <=1, so both horizontal and fan-in edges remain legal.
                shift=b.columnHeight(new Cell(endX,row+k),exitY,shift);
                List<Integer> branch=new ArrayList<>();
                for(int x=0;x<strip.size();x++){
                    int id=b.tile(new Cell(strip.get(x).x(),row+k),b.tiles.get(primary.get(x)).y()+shift);
                    if(!branch.isEmpty())b.edge(branch.getLast(),id);
                    branch.add(id);
                }
                b.edge(left.getLast(),branch.getFirst());b.edge(right.getLast(),branch.getLast());
                left.add(branch.getFirst());right.add(branch.getLast());
                ArrayList<Integer> route=new ArrayList<>(left.subList(0,left.size()-1));
                route.addAll(branch);
                for(int i=right.size()-2;i>=0;i--)route.add(right.get(i));
                alternatives.add(new Branch(route,branch.get(branch.size()/2)));
            }
            b.mark(entry,Material.CHECKPOINT);b.mark(exit,Material.CHECKPOINT);
            forks.add(new Fork(entry,exit,alternatives));
        }
        b.mark(spine.getFirst(),Material.START);b.mark(spine.getLast(),Material.FINISH);
        return new Course(seed,steps,width,depth,height,paths,b.tiles,new ArrayList<>(b.edges),spine,forks);
    }

    /** JSON contains only generator-owned geometry, relative to the start platform centre. */
    public static String manifest(Course c){
        StringBuilder out=new StringBuilder();
        out.append("{\"seed\":").append(c.seed()).append(",\"steps\":").append(c.steps())
            .append(",\"width\":").append(c.actualWidth()).append(",\"depth\":").append(c.actualDepth())
            .append(",\"height\":").append(c.height()).append(",\"pathCount\":").append(c.paths()).append(",\"blocks\":").append(c.blocks())
            .append(",\"origin\":[0,0,0],\"start\":").append(c.spine().getFirst()).append(",\"finish\":").append(c.spine().getLast())
            .append(",\"spine\":").append(ids(c.spine())).append(",\"tiles\":[");
        for(int i=0;i<c.tiles().size();i++){
            if(i>0)out.append(',');
            var t=c.tiles().get(i);
            out.append("{\"id\":").append(t.id()).append(",\"x\":").append(t.x()).append(",\"y\":").append(t.y())
                .append(",\"z\":").append(t.z()).append(",\"minX\":").append(t.x()-HALF).append(",\"maxX\":").append(t.x()+HALF)
                .append(",\"minZ\":").append(t.z()-HALF).append(",\"maxZ\":").append(t.z()+HALF)
                .append(",\"standY\":").append(t.y()+1).append(",\"material\":\"").append(t.material().name().toLowerCase(Locale.ROOT)).append("\"}");
        }
        out.append("],\"edges\":[");
        for(int i=0;i<c.edges().size();i++){
            if(i>0)out.append(',');var e=c.edges().get(i);
            out.append('[').append(e.from()).append(',').append(e.to()).append(']');
        }
        out.append("],\"forks\":[");
        for(int i=0;i<c.forks().size();i++){
            if(i>0)out.append(',');var f=c.forks().get(i);
            out.append("{\"entry\":").append(f.entry()).append(",\"exit\":").append(f.exit()).append(",\"paths\":[");
            for(int j=0;j<f.paths().size();j++){
                if(j>0)out.append(',');var p=f.paths().get(j);
                out.append("{\"nodeIds\":").append(ids(p.nodeIds())).append(",\"marker\":").append(p.marker()).append('}');
            }
            out.append("]}");
        }
        return out.append("]}").toString();
    }
    private static String ids(List<Integer> ids){return ids.toString();}
    public static void main(String[] args){
        if(args.length!=6)throw new IllegalArgumentException("seed steps width depth height paths");
        var c=create(Long.parseLong(args[0]),Integer.parseInt(args[1]),Integer.parseInt(args[2]),Integer.parseInt(args[3]),Integer.parseInt(args[4]),Integer.parseInt(args[5]));
        System.out.println(manifest(c));
    }
}
