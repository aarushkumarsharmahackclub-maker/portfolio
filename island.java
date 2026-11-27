import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

public class island extends JPanel implements ActionListener, KeyListener {
    private static final int VIEW_WIDTH = 960;
    private static final int VIEW_HEIGHT = 760;
    private static final int HUD_WIDTH = 320;
    private static final int SCREEN_WIDTH = VIEW_WIDTH + HUD_WIDTH;
    private static final int SCREEN_HEIGHT = VIEW_HEIGHT;
    private static final double WORLD_X = 950;
    private static final double WORLD_Y = 700;
    private enum ResourceType {
        TREE("Driftwood", "wood"),
        ROCK("Stone", "stone"),
        BUSH("Wild fruit", "fruit");

        final String label;
        final String item;

        ResourceType(String label, String item) {
            this.label = label;
            this.item = item;
        }
    }

    private static final class Resource {
        final ResourceType type;
        final double x;
        final double y;
        boolean gathered;
        double regrowAt;
        final int variation;

        Resource(ResourceType type, double x, double y, int variation) {
            this.type = type;
            this.x = x;
            this.y = y;
            this.variation = variation;
        }
    }

    private final Random random = new Random(41);
    private final ArrayList<Resource> resources = new ArrayList<>();
    private final Set<Integer> keys = new HashSet<>();
    private final Path2D.Double beach = makeIsland(805, 555, 0.12);
    private final Path2D.Double meadow = makeIsland(746, 497, 0.10);
    private final int[] inventory = new int[3];
    private final Timer timer = new Timer(16, this);
    private long previousTick = System.nanoTime();
    private double elapsed;
    private double playerX = WORLD_X;
    private double playerY = WORLD_Y;
    private double hunger = 100;
    private double hydration = 100;
    private double health = 100;
    private double playerBob;
    private double shelterX = Double.NaN;
    private double shelterY = Double.NaN;
    private String toast = "You wake beneath the palms. Find what you need to build a shelter.";
    private double toastUntil = 8;

    public island() {
        setPreferredSize(new Dimension(SCREEN_WIDTH, SCREEN_HEIGHT));
        setFocusable(true);
        addKeyListener(this);
        generateResources();
        timer.start();
    }

    private Path2D.Double makeIsland(double radiusX, double radiusY, double wobble) {
        Path2D.Double shape = new Path2D.Double();
        int points = 90;
        for (int i = 0; i <= points; i++) {
            double angle = Math.PI * 2 * i / points;
            double ripple = 1 + wobble * (0.50 * Math.sin(3 * angle + 0.5)
                    + 0.28 * Math.sin(5 * angle + 1.3)
                    + 0.22 * Math.cos(7 * angle - 0.4));
            double x = WORLD_X + Math.cos(angle) * radiusX * ripple;
            double y = WORLD_Y + Math.sin(angle) * radiusY * ripple;
            if (i == 0) {
                shape.moveTo(x, y);
            } else {
                shape.lineTo(x, y);
            }
        }
        shape.closePath();
        return shape;
    }

    private void generateResources() {
        ResourceType[] types = {ResourceType.TREE, ResourceType.ROCK, ResourceType.BUSH};
        int[] counts = {54, 28, 34};
        for (int t = 0; t < types.length; t++) {
            int placed = 0;
            int attempts = 0;
            while (placed < counts[t] && attempts++ < 5000) {
                double x = WORLD_X + random.nextDouble() * 1450 - 725;
                double y = WORLD_Y + random.nextDouble() * 950 - 475;
                if (!meadow.contains(x, y) || Point2D.distance(x, y, WORLD_X, WORLD_Y) < 105) {
                    continue;
                }
                boolean crowded = false;
                for (Resource existing : resources) {
                    if (Point2D.distance(x, y, existing.x, existing.y) < 42) {
                        crowded = true;
                        break;
                    }
                }
                if (!crowded) {
                    resources.add(new Resource(types[t], x, y, random.nextInt(5)));
                    placed++;
                }
            }
        }
    }

    @Override
    public void actionPerformed(ActionEvent event) {
        long now = System.nanoTime();
        double delta = Math.min(0.05, (now - previousTick) / 1_000_000_000.0);
        previousTick = now;
        elapsed += delta;
        updateGame(delta);
        repaint();
    }

    private void updateGame(double delta) {
        double dx = 0;
        double dy = 0;
        if (keys.contains(KeyEvent.VK_W) || keys.contains(KeyEvent.VK_UP)) dy--;
        if (keys.contains(KeyEvent.VK_S) || keys.contains(KeyEvent.VK_DOWN)) dy++;
        if (keys.contains(KeyEvent.VK_A) || keys.contains(KeyEvent.VK_LEFT)) dx--;
        if (keys.contains(KeyEvent.VK_D) || keys.contains(KeyEvent.VK_RIGHT)) dx++;
        if (dx != 0 || dy != 0) {
            double length = Math.hypot(dx, dy);
            double speed = 205;
            playerX += dx / length * speed * delta;
            playerY += dy / length * speed * delta;
            if (!beach.contains(playerX, playerY)) {
                playerX -= dx / length * speed * delta;
                playerY -= dy / length * speed * delta;
            }
            playerBob += delta * 11;
        }

        hunger = Math.max(0, hunger - delta * 0.12);
        hydration = Math.max(0, hydration - delta * 0.17);
        if (hunger <= 0 || hydration <= 0) {
            health = Math.max(0, health - delta * 1.8);
        } else {
            health = Math.min(100, health + delta * 0.10);
        }
        if (health <= 0) {
            health = 60;
            hunger = Math.max(hunger, 45);
            hydration = Math.max(hydration, 45);
            playerX = WORLD_X;
            playerY = WORLD_Y;
            showToast("You recover at your landing spot. Keep an eye on food and water.");
        }
        for (Resource resource : resources) {
            if (resource.gathered && elapsed >= resource.regrowAt) {
                resource.gathered = false;
            }
        }
        if (elapsed > toastUntil) {
            toast = "";
        }
    }

    private void gather() {
        Resource nearest = null;
        double nearestDistance = 68;
        for (Resource resource : resources) {
            if (resource.gathered) continue;
            double distance = Point2D.distance(playerX, playerY, resource.x, resource.y);
            if (distance < nearestDistance) {
                nearest = resource;
                nearestDistance = distance;
            }
        }
        if (nearest == null) {
            showToast("Nothing to gather here. Explore the island.");
            return;
        }
        nearest.gathered = true;
        nearest.regrowAt = elapsed + (nearest.type == ResourceType.TREE ? 85 : 55);
        int index = nearest.type.ordinal();
        int amount = nearest.type == ResourceType.BUSH ? 2 : 1 + random.nextInt(2);
        inventory[index] += amount;
        showToast("Gathered " + amount + " " + nearest.type.item + ".");
    }

    private void eatFruit() {
        if (inventory[ResourceType.BUSH.ordinal()] <= 0) {
            showToast("No wild fruit to eat. Gather from a berry bush.");
            return;
        }
        inventory[ResourceType.BUSH.ordinal()]--;
        hunger = Math.min(100, hunger + 24);
        hydration = Math.min(100, hydration + 15);
        showToast("Sweet berries restore your energy and a little water.");
    }

    private void buildShelter() {
        if (!Double.isNaN(shelterX)) {
            showToast("Your shelter is ready. You made it through the first night!");
            return;
        }
        if (inventory[0] < 8 || inventory[1] < 4 || inventory[2] < 5) {
            showToast("Not enough supplies yet. Gather 8 wood, 4 stone and 5 fruit.");
            return;
        }
        inventory[0] -= 8;
        inventory[1] -= 4;
        inventory[2] -= 5;
        shelterX = playerX + 46;
        shelterY = playerY + 27;
        showToast("Shelter built! You turned this quiet island into a home.");
    }

    private void showToast(String message) {
        toast = message;
        toastUntil = elapsed + 4.2;
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        Graphics2D g = (Graphics2D) graphics.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        drawWorld(g);
        drawHud(g);
        g.dispose();
    }

    private void drawWorld(Graphics2D g) {
        Graphics2D water = (Graphics2D) g.create(0, 0, VIEW_WIDTH, VIEW_HEIGHT);
        water.setPaint(new GradientPaint(0, 0, new Color(43, 139, 166),
                VIEW_WIDTH, VIEW_HEIGHT, new Color(20, 91, 126)));
        water.fillRect(0, 0, VIEW_WIDTH, VIEW_HEIGHT);
        drawWater(water);
        water.translate(VIEW_WIDTH / 2.0 - playerX, VIEW_HEIGHT / 2.0 - playerY);

        Graphics2D islandShadow = (Graphics2D) water.create();
        islandShadow.translate(15, 23);
        islandShadow.setColor(new Color(8, 41, 54, 48));
        islandShadow.fill(beach);
        islandShadow.dispose();

        water.setPaint(new GradientPaint(300, 180, new Color(246, 220, 162),
                1500, 1220, new Color(216, 177, 115)));
        water.fill(beach);
        water.setColor(new Color(255, 243, 197, 125));
        water.setStroke(new BasicStroke(5));
        water.draw(beach);
        water.setPaint(new GradientPaint(300, 180, new Color(123, 184, 116),
                1450, 1220, new Color(73, 139, 91)));
        water.fill(meadow);
        water.setColor(new Color(49, 114, 80, 95));
        water.setStroke(new BasicStroke(3));
        water.draw(meadow);
        drawGroundDetails(water);

        ArrayList<Resource> visible = new ArrayList<>(resources);
        visible.sort(Comparator.comparingDouble(resource -> resource.y));
        for (Resource resource : visible) {
            if (!resource.gathered) {
                drawResource(water, resource);
            } else if (resource.type == ResourceType.TREE) {
                drawLogStump(water, resource);
            } else if (resource.type == ResourceType.BUSH) {
                drawPickedBush(water, resource);
            }
        }
        if (!Double.isNaN(shelterX)) drawShelter(water, shelterX, shelterY);
        drawPlayer(water);

        water.dispose();
        drawWorldOverlay(g);
    }

    private void drawWater(Graphics2D g) {
        for (int i = 0; i < 32; i++) {
            double x = (i * 127 + elapsed * (15 + i % 4 * 3)) % (VIEW_WIDTH + 90) - 45;
            double y = (i * 83 + (i % 3) * 21) % VIEW_HEIGHT;
            g.setColor(new Color(205, 244, 235, 29 + i % 3 * 7));
            g.setStroke(new BasicStroke(i % 4 == 0 ? 2 : 1));
            g.draw(new Ellipse2D.Double(x, y, 42 + (i % 5) * 9, 5));
        }
        g.setColor(new Color(233, 255, 233, 20));
        g.fill(new Ellipse2D.Double(80, 100, 145, 145));
    }

    private void drawGroundDetails(Graphics2D g) {
        Random details = new Random(90210);
        for (int i = 0; i < 480; i++) {
            double x = WORLD_X + details.nextDouble() * 1500 - 750;
            double y = WORLD_Y + details.nextDouble() * 1000 - 500;
            if (!meadow.contains(x, y)) {
                if (beach.contains(x, y)) {
                    g.setColor(new Color(255, 244, 205, 105));
                    g.fill(new Ellipse2D.Double(x, y, 3, 2));
                }
                continue;
            }
            if (Point2D.distance(x, y, WORLD_X, WORLD_Y) < 65) continue;
            if (i % 5 == 0) {
                g.setColor(new Color(233, 239, 174, 70));
                g.draw(new Ellipse2D.Double(x, y, 9, 4));
            } else {
                g.setColor(i % 2 == 0 ? new Color(40, 105, 74, 34) : new Color(221, 229, 145, 42));
                g.fill(new Ellipse2D.Double(x, y, 3, 2));
            }
        }
        for (int i = 0; i < 7; i++) {
            double x = WORLD_X + (i - 3) * 155;
            double y = WORLD_Y - 270 - Math.sin(i * 1.2) * 100;
            if (meadow.contains(x, y)) drawPalm(g, x, y, 0.75 + i % 3 * 0.13);
        }
    }

    private void drawResource(Graphics2D g, Resource resource) {
        switch (resource.type) {
            case TREE -> drawTree(g, resource);
            case ROCK -> drawRock(g, resource);
            case BUSH -> drawBush(g, resource);
        }
    }

    private void drawTree(Graphics2D g, Resource tree) {
        double x = tree.x;
        double y = tree.y;
        double size = 0.85 + tree.variation * 0.07;
        g.setColor(new Color(28, 68, 51, 53));
        g.fill(new Ellipse2D.Double(x - 29 * size, y - 9 * size, 70 * size, 28 * size));
        g.setPaint(new GradientPaint((float) x, (float) (y - 31 * size),
                new Color(151, 105, 65), (float) x, (float) (y + 3 * size),
                new Color(86, 62, 44)));
        g.fill(new Rectangle2D.Double(x - 8 * size, y - 41 * size, 17 * size, 45 * size));
        g.setColor(new Color(211, 165, 104, 170));
        g.setStroke(new BasicStroke(2));
        g.drawLine((int) (x - 3 * size), (int) (y - 35 * size), (int) (x - 3 * size), (int) (y - 5 * size));

        Color[] greens = {new Color(33, 105, 72), new Color(50, 133, 82),
                new Color(71, 154, 91), new Color(37, 119, 76)};
        double[][] leaves = {{-22, -53, 38}, {4, -68, 41}, {28, -48, 37},
                {-2, -39, 43}, {-28, -33, 31}, {24, -23, 30}};
        for (int i = 0; i < leaves.length; i++) {
            double[] leaf = leaves[(i + tree.variation) % leaves.length];
            double lx = x + leaf[0] * size;
            double ly = y + leaf[1] * size;
            double diameter = leaf[2] * size;
            g.setColor(new Color(19, 62, 48, 45));
            g.fill(new Ellipse2D.Double(lx - diameter / 2 + 3, ly - diameter / 2 + 5,
                    diameter, diameter * 0.8));
            g.setPaint(new GradientPaint((float) (lx - diameter / 3), (float) (ly - diameter / 2),
                    greens[(i + tree.variation) % greens.length], (float) (lx + diameter / 2),
                    (float) (ly + diameter / 3), new Color(27, 96, 65)));
            g.fill(new Ellipse2D.Double(lx - diameter / 2, ly - diameter / 2,
                    diameter, diameter * 0.83));
            g.setColor(new Color(181, 207, 123, 75));
            g.fill(new Ellipse2D.Double(lx - diameter * 0.20, ly - diameter * 0.24,
                    diameter * 0.24, diameter * 0.15));
        }
    }

    private void drawPalm(Graphics2D g, double x, double y, double scale) {
        g.setColor(new Color(31, 79, 58, 42));
        g.fill(new Ellipse2D.Double(x - 25 * scale, y - 8 * scale, 60 * scale, 19 * scale));
        g.setColor(new Color(128, 87, 52));
        g.setStroke(new BasicStroke((float) (7 * scale), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.drawLine((int) x, (int) y, (int) (x + 5 * scale), (int) (y - 54 * scale));
        g.setColor(new Color(227, 177, 100, 190));
        g.setStroke(new BasicStroke((float) (2 * scale)));
        g.drawLine((int) x, (int) (y - 6 * scale), (int) (x + 4 * scale), (int) (y - 47 * scale));
        for (int i = 0; i < 7; i++) {
            double angle = i * Math.PI * 2 / 7;
            Path2D frond = new Path2D.Double();
            frond.moveTo(x + 4 * scale, y - 51 * scale);
            frond.quadTo(x + Math.cos(angle) * 26 * scale, y - 78 * scale,
                    x + Math.cos(angle) * 49 * scale, y - 54 * scale + Math.sin(angle) * 23 * scale);
            g.setColor(i % 2 == 0 ? new Color(46, 125, 74) : new Color(73, 151, 86));
            g.setStroke(new BasicStroke((float) (5 * scale), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(frond);
        }
    }

    private void drawRock(Graphics2D g, Resource rock) {
        double x = rock.x;
        double y = rock.y;
        g.setColor(new Color(39, 65, 66, 53));
        g.fill(new Ellipse2D.Double(x - 25, y - 5, 53, 20));
        Path2D stone = new Path2D.Double();
        stone.moveTo(x - 24, y + 3);
        stone.lineTo(x - 19, y - 18 - rock.variation);
        stone.lineTo(x - 4, y - 31 - rock.variation);
        stone.lineTo(x + 15, y - 26);
        stone.lineTo(x + 26, y - 5);
        stone.lineTo(x + 19, y + 5);
        stone.closePath();
        g.setPaint(new GradientPaint((float) (x - 15), (float) (y - 26),
                new Color(202, 211, 207), (float) (x + 14), (float) (y + 3),
                new Color(94, 111, 116)));
        g.fill(stone);
        g.setColor(new Color(234, 239, 224, 185));
        g.setStroke(new BasicStroke(2));
        g.drawLine((int) (x - 14), (int) (y - 15), (int) (x - 4), (int) (y - 25));
        g.setColor(new Color(66, 83, 87, 125));
        g.drawLine((int) (x + 1), (int) (y - 19), (int) (x + 8), (int) (y - 7));
    }

    private void drawBush(Graphics2D g, Resource bush) {
        double x = bush.x;
        double y = bush.y;
        g.setColor(new Color(35, 75, 52, 48));
        g.fill(new Ellipse2D.Double(x - 23, y - 4, 48, 17));
        for (int i = 0; i < 5; i++) {
            double bx = x - 16 + i * 8;
            double by = y - 10 - (i % 2) * 5;
            g.setPaint(new GradientPaint((float) bx, (float) (by - 13),
                    new Color(119, 175, 91), (float) bx, (float) (by + 8),
                    new Color(45, 114, 68)));
            g.fill(new Ellipse2D.Double(bx - 9, by - 13, 19, 19));
            g.setColor(new Color(234, 244, 184, 115));
            g.fill(new Ellipse2D.Double(bx - 4, by - 9, 4, 3));
        }
        for (int i = 0; i < 4; i++) {
            int bx = (int) (x - 11 + i * 7);
            int by = (int) (y - 17 - i % 2 * 4);
            g.setColor(new Color(205, 59, 76));
            g.fill(new Ellipse2D.Double(bx, by, 5, 5));
            g.setColor(new Color(255, 194, 156));
            g.fill(new Ellipse2D.Double(bx + 1, by + 1, 2, 2));
        }
    }

    private void drawLogStump(Graphics2D g, Resource tree) {
        g.setColor(new Color(91, 63, 43));
        g.fill(new Ellipse2D.Double(tree.x - 11, tree.y - 3, 22, 10));
        g.setColor(new Color(197, 151, 94));
        g.fill(new Ellipse2D.Double(tree.x - 8, tree.y - 4, 16, 6));
    }

    private void drawPickedBush(Graphics2D g, Resource bush) {
        g.setColor(new Color(47, 106, 65));
        g.fill(new Ellipse2D.Double(bush.x - 10, bush.y - 5, 21, 12));
        g.setColor(new Color(177, 196, 128, 190));
        g.fill(new Ellipse2D.Double(bush.x - 3, bush.y - 5, 5, 3));
    }

    private void drawShelter(Graphics2D g, double x, double y) {
        g.setColor(new Color(36, 68, 54, 65));
        g.fill(new Ellipse2D.Double(x - 62, y - 2, 134, 38));
        Path2D roof = new Path2D.Double();
        roof.moveTo(x - 53, y + 7);
        roof.lineTo(x - 8, y - 53);
        roof.lineTo(x + 55, y + 7);
        roof.closePath();
        g.setPaint(new GradientPaint((float) (x - 15), (float) (y - 48),
                new Color(196, 144, 84), (float) (x + 32), (float) y,
                new Color(108, 73, 48)));
        g.fill(roof);
        g.setColor(new Color(249, 207, 134));
        g.setStroke(new BasicStroke(4, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.drawLine((int) (x - 54), (int) (y + 7), (int) (x - 8), (int) (y - 53));
        g.drawLine((int) (x - 8), (int) (y - 53), (int) (x + 56), (int) (y + 7));
        g.setColor(new Color(78, 64, 46));
        g.fill(new Rectangle2D.Double(x - 15, y - 11, 24, 20));
        g.setColor(new Color(235, 190, 113));
        g.fill(new Ellipse2D.Double(x + 29, y + 13, 15, 7));
    }

    private void drawPlayer(Graphics2D g) {
        double x = WORLD_X + (playerX - WORLD_X);
        double y = WORLD_Y + (playerY - WORLD_Y);
        double bob = Math.sin(playerBob) * 1.4;
        g.setColor(new Color(28, 62, 59, 70));
        g.fill(new Ellipse2D.Double(x - 16, y - 3, 35, 16));
        g.setColor(new Color(116, 73, 50));
        g.fill(new Ellipse2D.Double(x - 13, y - 2 + bob, 10, 12));
        g.fill(new Ellipse2D.Double(x + 3, y - 2 - bob, 10, 12));
        g.setPaint(new GradientPaint((float) (x - 11), (float) (y - 18),
                new Color(242, 173, 100), (float) (x + 11), (float) (y + 7),
                new Color(196, 106, 71)));
        g.fill(new Ellipse2D.Double(x - 12, y - 20 + bob, 25, 27));
        g.setColor(new Color(66, 104, 117));
        g.fillRoundRect((int) (x + 7), (int) (y - 12 + bob), 11, 16, 6, 6);
        g.setColor(new Color(241, 209, 157));
        g.fill(new Ellipse2D.Double(x - 7, y - 28 + bob, 15, 15));
        g.setColor(new Color(72, 54, 44));
        g.fill(new Ellipse2D.Double(x - 8, y - 30 + bob, 16, 8));
        g.setColor(new Color(41, 60, 60));
        g.fill(new Ellipse2D.Double(x + 2, y - 22 + bob, 2.5, 2.5));
    }

    private void drawWorldOverlay(Graphics2D g) {
        g.setColor(new Color(13, 37, 43, 42));
        g.fillRect(0, 0, VIEW_WIDTH, 56);
        drawText(g, "SALTWIND ISLAND", 24, 34, new Color(248, 243, 218), 15, true);
        drawText(g, "DAY 1   |   " + String.format("%02d", 6 + (int) (elapsed / 90) % 12)
                + ":" + String.format("%02d", (int) (elapsed * 0.65) % 60), 24, 52,
                new Color(223, 237, 222), 11, false);

        Resource nearest = null;
        double distance = 72;
        for (Resource resource : resources) {
            if (resource.gathered) continue;
            double d = Point2D.distance(playerX, playerY, resource.x, resource.y);
            if (d < distance) {
                distance = d;
                nearest = resource;
            }
        }
        if (nearest != null) {
            String prompt = "E   Gather " + nearest.type.label;
            int boxWidth = 210;
            int x = VIEW_WIDTH / 2 - boxWidth / 2;
            int y = VIEW_HEIGHT / 2 + 46;
            g.setColor(new Color(20, 40, 43, 206));
            g.fillRoundRect(x, y, boxWidth, 34, 15, 15);
            drawCentered(g, prompt, VIEW_WIDTH / 2, y + 22, Color.WHITE, 13, true);
        }

        if (!toast.isEmpty()) {
            int boxWidth = Math.min(760, Math.max(350, g.getFontMetrics(new Font("SansSerif", Font.PLAIN, 13))
                    .stringWidth(toast) + 52));
            int x = (VIEW_WIDTH - boxWidth) / 2;
            int y = VIEW_HEIGHT - 61;
            g.setColor(new Color(20, 40, 43, 200));
            g.fillRoundRect(x, y, boxWidth, 38, 17, 17);
            drawCentered(g, toast, VIEW_WIDTH / 2, y + 24, Color.WHITE, 13, false);
        }
    }

    private void drawHud(Graphics2D g) {
        Graphics2D hud = (Graphics2D) g.create(VIEW_WIDTH, 0, HUD_WIDTH, SCREEN_HEIGHT);
        hud.setPaint(new GradientPaint(0, 0, new Color(248, 245, 231),
                HUD_WIDTH, SCREEN_HEIGHT, new Color(229, 233, 211)));
        hud.fillRect(0, 0, HUD_WIDTH, SCREEN_HEIGHT);
        hud.setColor(new Color(91, 116, 91, 80));
        hud.fillRect(0, 0, 1, SCREEN_HEIGHT);

        drawText(hud, "FIELD NOTES", 26, 40, new Color(52, 81, 69), 11, true);
        drawText(hud, "The castaway", 26, 73, new Color(36, 59, 51), 24, true);
        drawText(hud, "A little ingenuity goes a long way.", 26, 98,
                new Color(105, 122, 102), 12, false);

        drawMeter(hud, "HEALTH", health, new Color(197, 89, 76), 26, 137);
        drawMeter(hud, "HUNGER", hunger, new Color(226, 155, 72), 26, 190);
        drawMeter(hud, "HYDRATION", hydration, new Color(61, 150, 178), 26, 243);

        drawText(hud, "YOUR PACK", 26, 315, new Color(52, 81, 69), 11, true);
        drawInventoryItem(hud, "WOOD", inventory[0], new Color(145, 99, 60), 26, 341);
        drawInventoryItem(hud, "STONE", inventory[1], new Color(122, 139, 142), 26, 397);
        drawInventoryItem(hud, "WILD FRUIT", inventory[2], new Color(192, 75, 91), 26, 453);
        drawText(hud, "Press Q to eat berries", 45, 493, new Color(102, 119, 102), 11, false);

        card(hud, 20, 523, 280, 137, new Color(241, 235, 207));
        drawText(hud, "YOUR FIRST NIGHT", 38, 548, new Color(57, 84, 66), 11, true);
        drawText(hud, "Make a simple shelter", 38, 574, new Color(43, 64, 52), 16, true);
        int[] needed = {8, 4, 5};
        String[] names = {"wood", "stone", "fruit"};
        int[] have = inventory;
        StringBuilder supplies = new StringBuilder();
        for (int i = 0; i < needed.length; i++) {
            if (i > 0) supplies.append("   ");
            supplies.append(Math.min(have[i], needed[i])).append("/").append(needed[i])
                    .append(" ").append(names[i]);
        }
        drawText(hud, supplies.toString(), 38, 600, new Color(94, 111, 89), 11, false);
        drawText(hud, "Press C when your pack is ready", 38, 632,
                Double.isNaN(shelterX) ? new Color(83, 117, 79) : new Color(69, 132, 94), 11, true);
        if (!Double.isNaN(shelterX)) {
            drawText(hud, "Shelter complete", 38, 650, new Color(61, 126, 91), 11, true);
        }

        drawText(hud, "WASD / arrows  -  move", 26, 696, new Color(84, 102, 91), 11, false);
        drawText(hud, "E  gather     Q  eat     C  build", 26, 717, new Color(84, 102, 91), 11, false);
        drawText(hud, "A quiet place, a fresh start.", 26, 746, new Color(121, 137, 116), 11, false);
        hud.dispose();
    }

    private void drawMeter(Graphics2D g, String title, double value, Color fill, int x, int y) {
        drawText(g, title, x, y, new Color(94, 110, 97), 10, true);
        drawText(g, Math.round(value) + "%", HUD_WIDTH - 46, y, new Color(67, 83, 73), 10, true);
        g.setColor(new Color(204, 211, 193));
        g.fillRoundRect(x, y + 10, HUD_WIDTH - 52, 9, 8, 8);
        g.setColor(fill);
        g.fillRoundRect(x, y + 10, (int) ((HUD_WIDTH - 52) * value / 100), 9, 8, 8);
    }

    private void drawInventoryItem(Graphics2D g, String label, int amount, Color color, int x, int y) {
        card(g, x, y, HUD_WIDTH - 52, 45, new Color(248, 248, 237));
        g.setColor(color);
        g.fillRoundRect(x + 12, y + 10, 25, 25, 8, 8);
        g.setColor(new Color(255, 255, 255, 130));
        g.fillOval(x + 18, y + 15, 7, 5);
        drawText(g, label, x + 49, y + 28, new Color(70, 87, 75), 11, true);
        drawText(g, String.valueOf(amount), HUD_WIDTH - 51, y + 29,
                new Color(46, 69, 55), 17, true);
    }

    private void card(Graphics2D g, int x, int y, int width, int height, Color color) {
        g.setColor(new Color(66, 80, 61, 24));
        g.fillRoundRect(x + 1, y + 3, width, height, 17, 17);
        g.setColor(color);
        g.fillRoundRect(x, y, width, height, 17, 17);
    }

    private void drawText(Graphics2D g, String text, int x, int y, Color color, int size, boolean bold) {
        g.setFont(new Font("SansSerif", bold ? Font.BOLD : Font.PLAIN, size));
        g.setColor(color);
        g.drawString(text, x, y);
    }

    private void drawCentered(Graphics2D g, String text, int centerX, int y,
                              Color color, int size, boolean bold) {
        g.setFont(new Font("SansSerif", bold ? Font.BOLD : Font.PLAIN, size));
        FontMetrics metrics = g.getFontMetrics();
        g.setColor(color);
        g.drawString(text, centerX - metrics.stringWidth(text) / 2, y);
    }

    @Override
    public void keyPressed(KeyEvent event) {
        int code = event.getKeyCode();
        boolean alreadyDown = keys.contains(code);
        keys.add(code);
        if (alreadyDown) return;
        if (code == KeyEvent.VK_E) gather();
        if (code == KeyEvent.VK_Q) eatFruit();
        if (code == KeyEvent.VK_C) buildShelter();
    }

    @Override
    public void keyReleased(KeyEvent event) {
        keys.remove(event.getKeyCode());
    }

    @Override
    public void keyTyped(KeyEvent event) { }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            JFrame frame = new JFrame("Saltwind Island - A Survival Story");
            island game = new island();
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            frame.setResizable(false);
            frame.setContentPane(game);
            frame.pack();
            frame.setLocationRelativeTo(null);
            frame.setVisible(true);
            game.requestFocusInWindow();
        });
    }
}