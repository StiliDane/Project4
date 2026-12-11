import processing.core.PImage;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;

public abstract class Dude extends Movable {
    public static final String DUDE_KEY = "dude";
    public static final int DUDE_ACTION_PERIOD = 0;
    public static final int DUDE_ANIMATION_PERIOD = 1;
    public static final int DUDE_LIMIT = 2;
    public static final int DUDE_NUM_PROPERTIES = 3;
    private final int resourceLimit;

    public Dude(String id, Point position, List<PImage> images, double actionPeriod,
                double animationPeriod, int resourceLimit) {
        super(id, position, images, actionPeriod, animationPeriod);
        this.resourceLimit = resourceLimit;
    }

    public int getResourceLimit() {
        return this.resourceLimit;
    }

    /**
     * Dudes can move to any unoccupied point or points occupied by stumps.
     */
    @Override
    public boolean isInvalidMove(WorldModel world, Point destination) {
        return world.isOccupied(destination) &&
                world.getOccupancyCell(destination).getClass() != Stump.class;
    }

    /**
     * The default movement of the Dude assumes we haven't yet reached the target.
     * Each subclass will specify behaviours for when we reach the target.
     */
    public boolean moveTo(WorldModel world, Entity target, EventScheduler scheduler) {
        Point nextPos = this.nextPosition(world, target.getPosition());

        if (!this.getPosition().equals(nextPos)) {
            world.moveEntity(scheduler, this, nextPos);
        }
        return false;
    }

    @Override
    public Point nextPosition(WorldModel world, Point destPos) {
        Queue<Point> queue = new ArrayDeque<>();
        Map<Point, Point> firstSteps = new HashMap<>();
        Point start = this.getPosition();
        queue.add(start);
        firstSteps.put(start, start);
        int[][] directions = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

        while (!queue.isEmpty()) {
            Point current = queue.remove();
            if (current.adjacent(destPos)) {
                return firstSteps.get(current);
            }

            for (int[] direction : directions) {
                Point next = new Point(current.x + direction[0], current.y + direction[1]);
                if (!world.withinBounds(next) || firstSteps.containsKey(next) || next.equals(destPos)) {
                    continue;
                }
                if (world.isOccupied(next) && world.getOccupancyCell(next).getClass() != Stump.class) {
                    continue;
                }
                firstSteps.put(next, current.equals(start) ? next : firstSteps.get(current));
                queue.add(next);
            }
        }

        return start;
    }

    public abstract boolean transform(WorldModel world, EventScheduler scheduler, ImageStore imageStore);
}
