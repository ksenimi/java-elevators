package lift;

import javafx.animation.*;
import javafx.beans.property.*;
import javafx.geometry.VPos;
import javafx.scene.canvas.*;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.text.*;
import javafx.util.Duration;
import java.util.*;

/** Рисование выполняется в потоке JavaFX по снимку завершённого шага. */
final class Building extends Region {
    static final class Frame {
        final int floors, time;
        final int[] levels, kg, limits, direction, up, down, doors;
        final String log;
        int waiting, riding, done;
        double mean;

        Frame(Simulation s) {
            floors = s.config.floors;
            time = s.now;
            int n = s.cars.size();
            levels = new int[n];
            limits = s.config.limits.clone();
            kg = new int[n];
            direction = new int[n];
            doors = new int[n];
            up = new int[floors + 1];
            down = new int[floors + 1];
            for (int i = 0; i < n; i++) {
                Elevator c = s.cars.get(i);
                levels[i] = c.floor;
                kg[i] = c.load;
                direction[i] = c.direction;
                doors[i] = c.doors;
                riding += c.inside.size();
                done += c.delivered;
            }
            long sum = 0;
            for (Passenger p : s.accepted) {
                if (p.boarded < 0) {
                    if (p.direction > 0) up[p.from]++;
                    else down[p.from]++;
                    waiting++;
                } else sum += p.boarded - p.created;
            }
            mean = sum / (double) Math.max(1, riding + done);
            log = String.join("\n", s.log);
        }
    }

    private final Canvas canvas = new Canvas();
    private final DoubleProperty progress = new SimpleDoubleProperty(1);
    private final Timeline motion = new Timeline();
    private Frame current, previous;

    Building() {
        getChildren().add(canvas);
        progress.addListener((v, a, b) -> draw());
    }

    void update(Frame frame, int millis) {
        motion.stop();
        previous = millis == 0 ? frame : current;
        current = frame;
        setMinSize(Math.max(440, 150 + frame.levels.length * 82), 80 + frame.floors * 29);
        if (millis > 0 && previous != null) {
            progress.set(0);
            motion.getKeyFrames().setAll(new KeyFrame(Duration.millis(millis * .91),
                    new KeyValue(progress, 1, Interpolator.EASE_BOTH)));
            motion.play();
        } else progress.set(1);
        draw();
    }

    @Override protected void layoutChildren() {
        canvas.setWidth(getWidth());
        canvas.setHeight(getHeight());
        draw();
    }

    private void label(GraphicsContext g, String text, double x, double y, String color, int size) {
        g.setFill(Color.web(color));
        g.setFont(Font.font("Segoe UI", FontWeight.SEMI_BOLD, size));
        g.fillText(text, x, y);
    }

    private void box(GraphicsContext g, double x, double y, double w, double h, double r, String color) {
        g.setFill(Color.web(color));
        g.fillRoundRect(x, y, w, h, r, r);
    }

    private void draw() {
        Frame f = current;
        double w = canvas.getWidth(), h = canvas.getHeight();
        if (f == null || w < 1 || h < 1) return;
        GraphicsContext g = canvas.getGraphicsContext2D();
        g.setTextAlign(TextAlignment.CENTER);
        g.setTextBaseline(VPos.CENTER);
        box(g, 0, 0, w, h, 0, "#10233b");
        double col = (w - 150) / f.levels.length, row = (h - 80) / f.floors;
        String muted = "#9db4cd";
        label(g, "ЭТАЖ", 31, 21, muted, 10);
        label(g, "ОЖИДАЮТ", w - 47, 21, muted, 10);
        for (int j = 1; j <= f.floors; j++) {
            double y = 40 + (f.floors - j + .5) * row;
            box(g, 14, y + row / 2, w - 28, 1, 0, "#273e56");
            label(g, "" + j, 31, y, "#cad8e9", 13);
            if (f.up[j] > 0) label(g, "↑ " + f.up[j], w - 70, y, "#57ebc3", 14);
            if (f.down[j] > 0) label(g, "↓ " + f.down[j], w - 27, y, "#ffbd71", 14);
            if (f.up[j] + f.down[j] == 0) label(g, "·", w - 47, y, "#526d87", 16);
        }
        for (int i = 0; i < f.levels.length; i++) {
            double x = 56 + (i + .5) * col;
            double bw = Math.min(82, col * .74), bh = Math.min(54, row - 4);
            box(g, x - bw / 2 - 5, 39, bw + 10, h - 78, 10, "#0b192c");
            box(g, x - 1, 42, 2, h - 84, 0, "#263e57");
            label(g, "ЛИФТ " + (i + 1), x, 20, "#dce9fa", 12);
            double level = previous == null ? f.levels[i]
                    : previous.levels[i] + (f.levels[i] - previous.levels[i]) * progress.get();
            double y = 40 + (f.floors - level + .5) * row;
            boolean open = f.doors[i] > 0;
            String color = open ? "#50e4bd" : "#71adff";
            box(g, x - bw / 2, y - bh / 2, bw, bh, 9, color);
            double gap = open ? bw * .70 : 2;
            box(g, x - gap / 2, y - bh / 2 + 2, gap, bh - 4, 3, open ? "#154d4a" : "#5895e8");
            String arrow = f.direction[i] == 0 ? "" : f.direction[i] > 0 ? " ↑" : " ↓";
            label(g, f.levels[i] + arrow, x, y, open ? "#eafff8" : "#081f38", 14);
            label(g, f.kg[i] + " / " + f.limits[i] + " кг", x, h - 21, "#e1ecff", col < 110 ? 11 : 13);
            box(g, x - bw / 2, h - 9, bw, 3, 3, "#314b63");
            box(g, x - bw / 2, h - 9, bw * f.kg[i] / f.limits[i], 3, 3, color);
        }
    }
}
