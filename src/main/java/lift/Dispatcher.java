package lift;

import java.util.List;

enum Dispatcher {
    ETA("По времени подачи"), LOOK("По направлению"), NEAREST("Ближайший лифт");

    private static final int MAX_PENDING = 8;
    private final String label;

    Dispatcher(String label) { this.label = label; }

    @Override public String toString() { return label; }

    Elevator choose(List<Elevator> cars, Passenger p, int floors) {
        Elevator best = null;
        int min = Integer.MAX_VALUE;
        for (Elevator car : cars) {
            if (p.weight > car.limit || car.pickups.size() >= MAX_PENDING) continue;
            int score = score(car, p, floors);
            if (best == null || score < min || (score == min && car.pickups.size() < best.pickups.size())) {
                best = car;
                min = score;
            }
        }
        return best;
    }

    private int score(Elevator car, Passenger p, int floors) {
        if (this == ETA) return car.estimate(p, floors);

        int delta = p.from - car.floor;
        int distance = Math.abs(delta);
        if (this == NEAREST) return distance;

        boolean onWay = car.direction == p.direction && delta * car.direction >= 0
                && car.load + p.weight <= car.limit;
        if (onWay) return distance;

        // Расстояние всегда меньше числа этажей, поэтому приоритет группы важнее близости.
        return distance + (car.idle() ? floors : 2 * floors);
    }
}
