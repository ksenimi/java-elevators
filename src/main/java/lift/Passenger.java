package lift;

/** Направление известно при вызове, кнопка назначения нажимается при посадке. */
final class Passenger {
    final int from, direction, weight;
    private final int target;
    int created, number, car, boarded = -1, arrived = -1;

    Passenger(int created, int from, int target, int weight) {
        this.created = created;
        this.from = from;
        this.target = target;
        this.direction = Integer.compare(target, from);
        this.weight = weight;
    }

    int destination() {
        if (boarded < 0) throw new IllegalStateException("Пассажир ещё не в кабине");
        return target;
    }

    Passenger forecast(int floors) {
        // Для ожидающего пассажира известна только сторона поездки.
        int edge = direction > 0 ? floors : 1;
        int predicted = from + direction * ((Math.abs(edge - from) + 1) / 2);
        Passenger copy = new Passenger(created, from, boarded < 0 ? predicted : destination(), weight);
        copy.boarded = boarded;
        return copy;
    }
}
