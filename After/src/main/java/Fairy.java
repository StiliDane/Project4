import processing.core.PImage;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class Fairy extends Movable {
    private static final int TREE_SPAWN_RADIUS = 3;
    private static final double TREE_SPAWN_CHANCE = 0.4;

    public static final String FAIRY_KEY = "fairy";
    public static final int FAIRY_ANIMATION_PERIOD = 0;
    public static final int FAIRY_ACTION_PERIOD = 1;
    public static final int FAIRY_NUM_PROPERTIES = 2;

    public Fairy(String id, Point position, List<PImage> images, double actionPeriod, double animationPeriod) {
        super(id, position, images, actionPeriod, animationPeriod);
    }

    @Override
    public void executeActivity(WorldModel world, ImageStore imageStore, EventScheduler scheduler) {
        Optional<Entity> fairyTarget = world.findNearest(this.getPosition(), new ArrayList<>(List.of(Stump.class)));

        if (fairyTarget.isPresent()) {
            Point tgtPos = fairyTarget.get().getPosition();

            if (this.moveTo(world, fairyTarget.get(), scheduler)) {

                Sapling sapling = new Sapling(Sapling.SAPLING_KEY + "_" + fairyTarget.get().getId(), tgtPos,
                        imageStore.getImageList(Sapling.SAPLING_KEY), Sapling.SAPLING_ACTION_ANIMATION_PERIOD,
                        Sapling.SAPLING_ACTION_ANIMATION_PERIOD, 0, Sapling.SAPLING_HEALTH_LIMIT);

                world.addEntity(sapling);
                sapling.scheduleActions(scheduler, world, imageStore);
            }
        }

        spawnTreeNearFairy(world, imageStore, scheduler);
        scheduler.scheduleEvent(this, new Activity(this, world, imageStore), this.getActionPeriod());
    }

    private void spawnTreeNearFairy(WorldModel world, ImageStore imageStore, EventScheduler scheduler) {
        if (Math.random() >= TREE_SPAWN_CHANCE) {
            return;
        }

        List<Point> availablePositions = new ArrayList<>();
        for (int dy = -TREE_SPAWN_RADIUS; dy <= TREE_SPAWN_RADIUS; dy++) {
            for (int dx = -TREE_SPAWN_RADIUS; dx <= TREE_SPAWN_RADIUS; dx++) {
                if (Math.abs(dx) + Math.abs(dy) > TREE_SPAWN_RADIUS) {
                    continue;
                }

                Point position = new Point(this.getPosition().x + dx, this.getPosition().y + dy);
                if (world.withinBounds(position)
                        && !world.isOccupied(position)
                        && "grass".equals(world.getBackgroundCell(position).getId())) {
                    availablePositions.add(position);
                }
            }
        }

        if (availablePositions.isEmpty()) {
            return;
        }

        Point treePosition = availablePositions.get((int) (Math.random() * availablePositions.size()));
        String treeId = Tree.TREE_KEY + "_" + this.getId() + "_" + treePosition.x + "_" + treePosition.y;
        Tree tree = new Tree(
                treeId,
                treePosition,
                imageStore.getImageList(Tree.TREE_KEY),
                Functions.getNumFromRange(Tree.TREE_ACTION_MAX, Tree.TREE_ACTION_MIN),
                Functions.getNumFromRange(Tree.TREE_ANIMATION_MAX, Tree.TREE_ANIMATION_MIN),
                Functions.getIntFromRange(Tree.TREE_HEALTH_MAX + 1, Tree.TREE_HEALTH_MIN));
        world.addEntity(tree);
        tree.scheduleActions(scheduler, world, imageStore);
    }


    public boolean moveTo(WorldModel world, Entity target, EventScheduler scheduler) {
        if (this.getPosition().adjacent(target.getPosition())) {
            world.removeEntity(scheduler, target);
            return true;
        } else {
            Point nextPos = this.nextPosition(world, target.getPosition());

            if (!this.getPosition().equals(nextPos)) {
                world.moveEntity(scheduler, this, nextPos);
            }
            return false;
        }
    }
}
