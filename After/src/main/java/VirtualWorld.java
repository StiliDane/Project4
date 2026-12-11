import java.io.File;
import java.io.FileNotFoundException;
import java.util.*;

import processing.core.*;

public final class VirtualWorld extends PApplet {
    private static final int PATH_SEARCH_SCALE = 2;
    private static final int GENERATED_PATH_WIDTH = 8;
    private static final int HOUSE_WOOD_COST = 30;
    private static final int DUDE_WOOD_COST = 10;
    private static final double NEW_DUDE_ACTION_PERIOD = 0.5;
    private static final double NEW_DUDE_ANIMATION_PERIOD = 0.1;
    private static final int NEW_DUDE_RESOURCE_LIMIT = 4;
    private static final double BEAVER_SPAWN_MIN_PERIOD = 8.0;
    private static final double BEAVER_SPAWN_MAX_PERIOD = 20.0;
    private static String[] ARGS;

    public static final int VIEW_WIDTH = 640;
    public static final int VIEW_HEIGHT = 480;
    public static final int TILE_WIDTH = 32;
    public static final int TILE_HEIGHT = 32;

    public static final int VIEW_COLS = VIEW_WIDTH / TILE_WIDTH;
    public static final int VIEW_ROWS = VIEW_HEIGHT / TILE_HEIGHT;

    public static final String IMAGE_LIST_FILE_NAME = "imagelist";
    public static final String DEFAULT_IMAGE_NAME = "background_default";
    public static final int DEFAULT_IMAGE_COLOR = 0x808080;

    public static final String FAST_FLAG = "-fast";
    public static final String FASTER_FLAG = "-faster";
    public static final String FASTEST_FLAG = "-fastest";
    public static final double FAST_SCALE = 0.5;
    public static final double FASTER_SCALE = 0.25;
    public static final double FASTEST_SCALE = 0.10;

    public String loadFile = "world.sav";
    public long startTimeMillis = 0;
    public double timeScale = 1.0;

    private  ImageStore imageStore;
    private  WorldModel world;
    private  WorldView view;
    private  EventScheduler scheduler;
    private final Map<Point, Integer> generatedPathMasks = new HashMap<>();
    private int nextDudeId;
    private int nextBeaverId;
    private double timeUntilNextBeaver;

    public void settings() {
        size(VIEW_WIDTH, VIEW_HEIGHT);
    }

    /*
       Processing entry point for "sketch" setup.
    */
    public void setup() {
        parseCommandLine(ARGS);
        loadImages(IMAGE_LIST_FILE_NAME);
        loadWorld(loadFile, this.imageStore);

        this.view = new WorldView(VIEW_ROWS, VIEW_COLS, this, world, TILE_WIDTH, TILE_HEIGHT);
        this.scheduler = new EventScheduler();
        this.startTimeMillis = System.currentTimeMillis();
        this.timeUntilNextBeaver = randomBeaverSpawnPeriod();
        this.scheduleActions(world, scheduler, imageStore);
    }

    public void draw() {
        double appTime = (System.currentTimeMillis() - startTimeMillis) * 0.001;
        double frameTime = (appTime - scheduler.getCurrentTime())/timeScale;
        this.update(frameTime);
        view.drawViewport();
        fill(0);
        textSize(16);
        text("Wood collected: " + world.getWoodCollected(), 10, 20);
    }

    public void update(double frameTime){
        scheduler.updateOnTime(frameTime);
        this.timeUntilNextBeaver -= frameTime;
        if (this.timeUntilNextBeaver <= 0) {
            spawnBeaver();
            this.timeUntilNextBeaver = randomBeaverSpawnPeriod();
        }
    }


    public void mousePressed() {
        Point pressed = mouseToPoint();
        if (!world.withinBounds(pressed)) {
            return;
        }

        if (world.isOccupied(pressed)) {
            Entity clickedEntity = world.getOccupancyCell(pressed);
            if (clickedEntity instanceof House) {
                createDudeAtHouse(clickedEntity);
            } else if (clickedEntity instanceof Beaver) {
                world.removeEntity(scheduler, clickedEntity);
            }
            return;
        }

        if (world.getWoodCollected() >= HOUSE_WOOD_COST
                && "grass".equals(world.getBackgroundCell(pressed).getId())) {
            world.tryAddEntity(new House(House.HOUSE_KEY, pressed, imageStore.getImageList(House.HOUSE_KEY)));
            world.trySpendWood(HOUSE_WOOD_COST);
            connectHouseToNearestPath(pressed);
        }

    }

    private double randomBeaverSpawnPeriod() {
        return BEAVER_SPAWN_MIN_PERIOD
                + Math.random() * (BEAVER_SPAWN_MAX_PERIOD - BEAVER_SPAWN_MIN_PERIOD);
    }

    private void spawnBeaver() {
        List<Point> borderPositions = new ArrayList<>();
        for (int x = 0; x < world.getNumCols(); x++) {
            borderPositions.add(new Point(x, 0));
            if (world.getNumRows() > 1) {
                borderPositions.add(new Point(x, world.getNumRows() - 1));
            }
        }
        for (int y = 1; y < world.getNumRows() - 1; y++) {
            borderPositions.add(new Point(0, y));
            if (world.getNumCols() > 1) {
                borderPositions.add(new Point(world.getNumCols() - 1, y));
            }
        }
        Collections.shuffle(borderPositions);

        for (Point position : borderPositions) {
            if (world.isOccupied(position)) {
                continue;
            }
            Beaver beaver = new Beaver(
                    Beaver.BEAVER_KEY + "_" + nextBeaverId++,
                    position,
                    imageStore.getImageList(Beaver.BEAVER_KEY));
            world.tryAddEntity(beaver);
            beaver.scheduleActions(scheduler, world, imageStore);
            return;
        }
    }

    private void createDudeAtHouse(Entity house) {
        if (world.getWoodCollected() < DUDE_WOOD_COST) {
            return;
        }

        Point housePosition = house.getPosition();
        int[][] directions = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};
        for (int[] direction : directions) {
            Point spawnPosition = new Point(housePosition.x + direction[0], housePosition.y + direction[1]);
            if (!world.withinBounds(spawnPosition) || world.isOccupied(spawnPosition)) {
                continue;
            }

            DudeNotFull dude = new DudeNotFull(
                    house.getId() + "_dude_" + nextDudeId++,
                    spawnPosition,
                    imageStore.getImageList(Dude.DUDE_KEY),
                    NEW_DUDE_ACTION_PERIOD,
                    NEW_DUDE_ANIMATION_PERIOD,
                    NEW_DUDE_RESOURCE_LIMIT,
                    0);
            world.tryAddEntity(dude);
            world.trySpendWood(DUDE_WOOD_COST);
            dude.scheduleActions(scheduler, world, imageStore);
            return;
        }
    }

    private void connectHouseToNearestPath(Point housePosition) {
        List<Point> houseCorners = List.of(
                new Point(housePosition.x * PATH_SEARCH_SCALE, housePosition.y * PATH_SEARCH_SCALE + 1),
                new Point(housePosition.x * PATH_SEARCH_SCALE + 1, housePosition.y * PATH_SEARCH_SCALE + 1),
                new Point(housePosition.x * PATH_SEARCH_SCALE, housePosition.y * PATH_SEARCH_SCALE),
                new Point(housePosition.x * PATH_SEARCH_SCALE + 1, housePosition.y * PATH_SEARCH_SCALE));

        List<Point> shortestRoute = findShortestRouteToPath(houseCorners, housePosition);
        if (shortestRoute == null) {
            return;
        }

        Map<Point, Integer> pathMasks = new HashMap<>();
        for (Point gridPoint : shortestRoute) {
            Point tile = new Point(gridPoint.x / PATH_SEARCH_SCALE, gridPoint.y / PATH_SEARCH_SCALE);
            if (!isPath(tile)) {
                int localX = gridPoint.x % PATH_SEARCH_SCALE;
                int localY = gridPoint.y % PATH_SEARCH_SCALE;
                int quadrant = localY * PATH_SEARCH_SCALE + localX;
                pathMasks.merge(tile, 1 << quadrant, (first, second) -> first | second);
            }
        }

        for (Map.Entry<Point, Integer> entry : pathMasks.entrySet()) {
            if (!world.isOccupied(entry.getKey()) && !isPath(entry.getKey())) {
                world.setBackgroundCell(entry.getKey(), createGeneratedPathBackground(entry.getKey(), shortestRoute));
                generatedPathMasks.put(entry.getKey(), entry.getValue());
            }
        }
    }

    private List<Point> findShortestRouteToPath(List<Point> starts, Point housePosition) {
        Queue<Point> queue = new ArrayDeque<>();
        Map<Point, Point> previous = new HashMap<>();
        for (Point start : starts) {
            queue.add(start);
            previous.put(start, start);
        }

        int[][] directions = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        while (!queue.isEmpty()) {
            Point current = queue.remove();
            for (int[] direction : directions) {
                Point next = new Point(current.x + direction[0], current.y + direction[1]);
                Point nextTile = new Point(next.x / PATH_SEARCH_SCALE, next.y / PATH_SEARCH_SCALE);
                if (next.x < 0 || next.y < 0
                        || nextTile.x >= world.getNumCols() || nextTile.y >= world.getNumRows()
                        || (world.isOccupied(nextTile) && !nextTile.equals(housePosition))) {
                    continue;
                }

                if (isPath(nextTile)) {
                    if (isPathSubcell(next)) {
                        List<Point> route = new ArrayList<>();
                        for (Point point = current; ; point = previous.get(point)) {
                            route.add(point);
                            if (previous.get(point).equals(point)) {
                                break;
                            }
                        }
                        Collections.reverse(route);
                        route.add(next);
                        return route;
                    }
                    continue;
                }

                if (previous.containsKey(next)) {
                    continue;
                }
                previous.put(next, current);
                queue.add(next);
            }
        }

        return null;
    }

    private boolean isPathSubcell(Point gridPosition) {
        Point tile = new Point(gridPosition.x / PATH_SEARCH_SCALE, gridPosition.y / PATH_SEARCH_SCALE);
        String backgroundId = world.getBackgroundCell(tile).getId();
        int cornerX = gridPosition.x % PATH_SEARCH_SCALE;
        int cornerY = gridPosition.y % PATH_SEARCH_SCALE;

        Integer generatedMask = generatedPathMasks.get(tile);
        if (generatedMask != null) {
            int quadrant = cornerY * PATH_SEARCH_SCALE + cornerX;
            return (generatedMask & (1 << quadrant)) != 0;
        }

        return switch (backgroundId) {
            case "dirt_horiz" -> cornerY == 1;
            case "dirt_vert_left" -> cornerX == 0;
            case "dirt_vert_right" -> cornerX == 1;
            case "dirt_bot_left_corner" -> cornerX == 0 && cornerY == 1;
            case "dirt_bot_right_up" -> cornerX == 1 || cornerY == 1;
            case "dirt_vert_left_bot" -> cornerX == 0 || cornerY == 1;
            case "dirt", "bridge" -> true;
            default -> false;
        };
    }

    private Background createGeneratedPathBackground(Point tile, List<Point> route) {
        PImage grass = imageStore.getImageList("grass").getFirst();
        PImage stone = imageStore.getImageList("stone").getFirst();
        grass.loadPixels();
        stone.loadPixels();

        PImage pathImage = createImage(TILE_WIDTH, TILE_HEIGHT, ARGB);
        pathImage.loadPixels();
        int tileLeft = tile.x * TILE_WIDTH;
        int tileTop = tile.y * TILE_HEIGHT;
        double halfWidthSquared = GENERATED_PATH_WIDTH * GENERATED_PATH_WIDTH / 4.0;

        for (int y = 0; y < TILE_HEIGHT; y++) {
            for (int x = 0; x < TILE_WIDTH; x++) {
                double pixelX = tileLeft + x + 0.5;
                double pixelY = tileTop + y + 0.5;
                boolean onPath = false;

                for (int i = 1; i < route.size(); i++) {
                    Point from = route.get(i - 1);
                    Point to = route.get(i);
                    double fromX = from.x / (double) PATH_SEARCH_SCALE * TILE_WIDTH
                            + TILE_WIDTH / (double) (PATH_SEARCH_SCALE * 2);
                    double fromY = from.y / (double) PATH_SEARCH_SCALE * TILE_HEIGHT
                            + TILE_HEIGHT / (double) (PATH_SEARCH_SCALE * 2);
                    double toX = to.x / (double) PATH_SEARCH_SCALE * TILE_WIDTH
                            + TILE_WIDTH / (double) (PATH_SEARCH_SCALE * 2);
                    double toY = to.y / (double) PATH_SEARCH_SCALE * TILE_HEIGHT
                            + TILE_HEIGHT / (double) (PATH_SEARCH_SCALE * 2);

                    if (distanceSquaredToSegment(pixelX, pixelY, fromX, fromY, toX, toY) <= halfWidthSquared) {
                        onPath = true;
                        break;
                    }
                }

                int imageIndex = y * TILE_WIDTH + x;
                int textureX = x * stone.width / TILE_WIDTH;
                int textureY = y * stone.height / TILE_HEIGHT;
                int textureIndex = textureY * stone.width + textureX;
                pathImage.pixels[imageIndex] = onPath ? stone.pixels[textureIndex] : grass.pixels[imageIndex];
            }
        }

        pathImage.updatePixels();
        return new Background("generated_path", List.of(pathImage));
    }

    private double distanceSquaredToSegment(double x, double y, double startX, double startY, double endX, double endY) {
        double deltaX = endX - startX;
        double deltaY = endY - startY;
        double lengthSquared = deltaX * deltaX + deltaY * deltaY;
        double projection = lengthSquared == 0 ? 0
                : ((x - startX) * deltaX + (y - startY) * deltaY) / lengthSquared;
        double clampedProjection = Math.max(0, Math.min(1, projection));
        double nearestX = startX + clampedProjection * deltaX;
        double nearestY = startY + clampedProjection * deltaY;
        double distanceX = x - nearestX;
        double distanceY = y - nearestY;
        return distanceX * distanceX + distanceY * distanceY;
    }

    private boolean isPath(Point position) {
        String backgroundId = world.getBackgroundCell(position).getId();
        return "dirt".equals(backgroundId)
                || backgroundId.startsWith("dirt_")
                || "bridge".equals(backgroundId)
                || "generated_path".equals(backgroundId);
    }

    public void scheduleActions(WorldModel world, EventScheduler scheduler, ImageStore imageStore) {
        for (Entity entity : world.getEntities()) {
            if (entity instanceof Animatable) {
                ((Animatable) entity).scheduleActions(scheduler, world, imageStore);
            } else if (entity instanceof Active) {
                ((Active) entity).scheduleActions(scheduler, world, imageStore);
            }
        }
    }

    private Point mouseToPoint() {
        return view.getViewport().viewportToWorld(mouseX / TILE_WIDTH, mouseY / TILE_HEIGHT);
    }

    public void keyPressed() {
        if (key == CODED) {
            int dx = 0;
            int dy = 0;

            switch (keyCode) {
                case UP -> dy -= 1;
                case DOWN -> dy += 1;
                case LEFT -> dx -= 1;
                case RIGHT -> dx += 1;
            }
            view.shiftView(dx, dy);
        }
    }

    public static Background createDefaultBackground(ImageStore imageStore) {
        return new Background(DEFAULT_IMAGE_NAME, imageStore.getImageList(DEFAULT_IMAGE_NAME));
    }

    public static PImage createImageColored(int width, int height, int color) {
        PImage img = new PImage(width, height, RGB);
        img.loadPixels();
        Arrays.fill(img.pixels, color);
        img.updatePixels();
        return img;
    }

    public void loadImages(String filename) {
        this.imageStore = new ImageStore(createImageColored(TILE_WIDTH, TILE_HEIGHT, DEFAULT_IMAGE_COLOR));
        try {
            Scanner in = new Scanner(new File(filename));
            WorldModel.loadImages(in, imageStore,this);
        } catch (FileNotFoundException e) {
            System.err.println(e.getMessage());
        }
    }

    public void loadWorld(String file, ImageStore imageStore) {
        this.world = new WorldModel();
        try {
            Scanner in = new Scanner(new File(file));
            world.load(in, imageStore, createDefaultBackground(imageStore));
        } catch (FileNotFoundException e) {
            Scanner in = new Scanner(file);
            world.load(in, imageStore, createDefaultBackground(imageStore));
        }
    }

    public void parseCommandLine(String[] args) {
        for (String arg : args) {
            switch (arg) {
                case FAST_FLAG -> timeScale = Math.min(FAST_SCALE, timeScale);
                case FASTER_FLAG -> timeScale = Math.min(FASTER_SCALE, timeScale);
                case FASTEST_FLAG -> timeScale = Math.min(FASTEST_SCALE, timeScale);
                default -> loadFile = arg;
            }
        }
    }

    public static void main(String[] args) {
        VirtualWorld.ARGS = args;
        PApplet.main(VirtualWorld.class);
    }

    public static List<String> headlessMain(String[] args, double lifetime){
        VirtualWorld.ARGS = args;

        VirtualWorld virtualWorld = new VirtualWorld();
        virtualWorld.setup();
        virtualWorld.update(lifetime);

        return virtualWorld.world.log();
    }
}
