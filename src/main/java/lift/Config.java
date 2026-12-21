package lift;

import java.util.*;

/** Все интервалы измеряются в секундах модельного времени. */
public final class Config {
    final int floors, count, minDelay, maxDelay;
    final int[] limits;
    final long seed;

    public Config(int floors, int[] limits, int count, int minDelay, int maxDelay, long seed) {
        if (floors < 2 || floors > 100)
            throw new IllegalArgumentException("Число этажей от 2 до 100.");
        if (limits.length < 1 || limits.length > 12)
            throw new IllegalArgumentException("Число лифтов от 1 до 12.");
        for (int kg : limits)
            if (kg < 40 || kg > 5000)
                throw new IllegalArgumentException("Грузоподъёмность каждого лифта от 40 до 5000 кг.");
        if (count < 0 || count > 10000)
            throw new IllegalArgumentException("Число вызовов от 0 до 10 000.");
        if (minDelay < 1 || maxDelay < minDelay || maxDelay > 600)
            throw new IllegalArgumentException("Интервалы от 1 до 600 с. Минимум не может превышать максимум.");
        this.floors = floors;
        this.limits = limits.clone();
        this.count = count;
        this.minDelay = minDelay;
        this.maxDelay = maxDelay;
        this.seed = seed;
    }

    static Config demo() {
        return new Config(12, new int[]{320, 400, 500}, 40, 1, 4, 42);
    }

    int maxLoad() {
        return Arrays.stream(limits).max().getAsInt();
    }

    List<Passenger> generate() {
        Random random = new Random(seed);
        List<Passenger> calls = new ArrayList<>();
        int time = 0;
        int maxWeight = Math.min(120, maxLoad());
        for (int i = 0; i < count; i++) {
            if (i > 0) time += minDelay + random.nextInt(maxDelay - minDelay + 1);
            int from = 1 + random.nextInt(floors);
            int to = 1 + random.nextInt(floors - 1);
            if (to >= from) to++;
            calls.add(new Passenger(time, from, to, 40 + random.nextInt(maxWeight - 39)));
        }
        return calls;
    }
}
