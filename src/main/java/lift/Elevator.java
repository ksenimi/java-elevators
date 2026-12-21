package lift;

import java.util.*;

/** Состояние кабины изменяет только её рабочий поток во время движения.
 * Между шагами диспетчер читает состояние и пополняет список вызовов. */
final class Elevator {
    static final int DOOR_SECONDS = 2;
    final int id, limit;
    final List<Passenger> pickups = new ArrayList<>();
    final List<Passenger> inside = new ArrayList<>();
    final List<String> events = new ArrayList<>();
    int floor = 1, direction, doors, load, peak, stops, distance, delivered;
    boolean forecasting;

    Elevator(int id, int limit) {
        this.id = id;
        this.limit = limit;
    }

    boolean idle() {
        return doors == 0 && pickups.isEmpty() && inside.isEmpty();
    }

    void step(int now) {
        events.clear();
        if (doors > 0) {
            if (--doors > 0) return;
            checkWeight();
        }
        boolean stop = false;
        for (Iterator<Passenger> it = inside.iterator(); it.hasNext();) {
            Passenger p = it.next();
            if (p.destination() != floor) continue;
            it.remove();
            p.arrived = now;
            load -= p.weight;
            delivered++;
            stop = true;
            if (!forecasting) events.add("№" + p.number + " вышел на этаже " + floor);
        }

        // После высадки всех пассажиров первым обслуживаем самый старый вызов.
        // По пути к нему пустая кабина также может подобрать попутчика.
        if (inside.isEmpty()) {
            if (pickups.isEmpty()) direction = 0;
            else {
                Passenger first = pickups.get(0);
                direction = first.from == floor ? first.direction : Integer.compare(first.from, floor);
            }
        }
        for (Iterator<Passenger> it = pickups.iterator(); it.hasNext();) {
            Passenger p = it.next();
            if (p.from != floor || p.direction != direction || load + p.weight > limit) continue;
            it.remove();
            p.boarded = now;
            inside.add(p);
            load += p.weight;
            peak = Math.max(peak, load);
            stop = true;
            if (!forecasting) events.add("№" + p.number + " сел на этаже " + floor
                    + " → " + p.destination() + "  ·  " + load + " кг");
        }
        if (stop) {
            checkWeight();
            doors = DOOR_SECONDS;
            stops++;
        } else if (direction != 0) {
            floor += direction;
            distance++;
        }
    }

    private void checkWeight() {
        int sum = 0;
        for (Passenger p : inside) sum += p.weight;
        if (sum != load || sum > limit)
            throw new IllegalStateException("Нарушение загрузки лифта " + id);
    }

    /** Прогоняем копию маршрута до посадки кандидата. Реальная кабина не меняется. */
    int estimate(Passenger candidate, int floors) {
        Elevator copy = new Elevator(id, limit);
        copy.forecasting = true;
        copy.floor = floor;
        copy.direction = direction;
        copy.doors = doors;
        copy.load = load;
        for (Passenger p : inside) copy.inside.add(p.forecast(floors));
        for (Passenger p : pickups) copy.pickups.add(p.forecast(floors));
        Passenger probe = candidate.forecast(floors);
        copy.pickups.add(probe);
        int t = 0;
        while (probe.boarded < 0) copy.step(t++);
        return probe.boarded;
    }
}
