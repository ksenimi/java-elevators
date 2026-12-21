package lift;

import java.util.*;
import java.util.concurrent.Phaser;
import java.util.concurrent.atomic.AtomicReference;

/** Один запуск. Поток, вызвавший run(), становится диспетчером. */
final class Simulation {
    final Config config;
    final Dispatcher strategy;
    final List<Elevator> cars = new ArrayList<>();
    final List<Passenger> accepted = new ArrayList<>();
    final Deque<String> log = new ArrayDeque<>();
    private final List<Passenger> future;
    private final List<Passenger> waiting = new ArrayList<>();
    private final Queue<Passenger> manual = new ArrayDeque<>();
    private final Phaser phases;
    private final AtomicReference<Throwable> failure = new AtomicReference<>();
    private boolean closed;
    private volatile boolean finishInput;
    int now, next;

    Simulation(Config config, Dispatcher strategy) {
        this.config = config;
        this.strategy = strategy;
        future = config.generate();
        for (int kg : config.limits) cars.add(new Elevator(cars.size() + 1, kg));
        phases = new Phaser(cars.size() + 1);
    }

    synchronized void call(int from, int to, int weight) {
        if (closed || finishInput) throw new IllegalStateException("Приём вызовов завершён.");
        if (from < 1 || from > config.floors || to < 1 || to > config.floors || from == to)
            throw new IllegalArgumentException("Укажите два разных этажа здания.");
        if (weight < 1 || weight > config.maxLoad())
            throw new IllegalArgumentException("Вес должен быть от 1 до " + config.maxLoad() + " кг.");
        manual.add(new Passenger(0, from, to, weight));
    }

    synchronized void finish() {
        finishInput = true;
    }

    private synchronized void collect() {
        while (!manual.isEmpty()) accept(manual.remove());
        if (!finishInput && next < future.size() && future.get(next).created == now)
            accept(future.get(next++));
    }

    private void accept(Passenger p) {
        p.created = now;
        p.number = accepted.size() + 1;
        accepted.add(p);
        waiting.add(p);
    }

    private void event(String message) {
        log.addFirst(String.format(Locale.ROOT, "%02d:%02d   %s", now / 60, now % 60, message));
        if (log.size() > 80) log.removeLast();
    }

    private void assign() {
        for (Iterator<Passenger> it = waiting.iterator(); it.hasNext();) {
            Passenger p = it.next();
            Elevator car = strategy.choose(cars, p, config.floors);
            if (car == null) continue;
            car.pickups.add(p);
            p.car = car.id;
            it.remove();
            event("№" + p.number + "   " + p.from + (p.direction > 0 ? " ↑" : " ↓")
                    + "   ·   " + p.weight + " кг   →   Л" + car.id);
        }
    }

    private synchronized boolean done() {
        if (!finishInput && (config.count == 0 || next < future.size())) return false;
        if (!manual.isEmpty() || !waiting.isEmpty()) return false;
        for (Elevator car : cars) if (!car.idle()) return false;
        closed = true;
        return true;
    }

    private void work(Elevator car) {
        try {
            while (phases.arriveAndAwaitAdvance() >= 0) {
                car.step(now);
                if (phases.arriveAndAwaitAdvance() < 0) return;
            }
        } catch (Throwable ex) {
            failure.compareAndSet(null, ex);
            phases.forceTermination();
        }
    }

    interface Observer {
        void afterStep(Simulation model, boolean last) throws InterruptedException;
    }

    Report run(Observer observer) throws InterruptedException {
        List<Thread> workers = new ArrayList<>();
        try {
            for (Elevator car : cars) {
                Thread thread = new Thread(() -> work(car), "Elevator-" + car.id);
                thread.setDaemon(true);
                thread.start();
                workers.add(thread);
            }
            for (now = 0; ; now++) {
                if (Thread.interrupted()) throw new InterruptedException();
                collect();
                assign();
                // Первый барьер разрешает движение, второй ждёт окончания шага всех кабин.
                phases.arriveAndAwaitAdvance();
                phases.arriveAndAwaitAdvance();
                if (failure.get() != null) throw new IllegalStateException("Ошибка лифта", failure.get());
                for (Elevator car : cars)
                    for (String s : car.events) event("Л" + car.id + "   " + s);
                boolean last = done();
                if (observer != null) observer.afterStep(this, last);
                if (last) return new Report(this);
                // В пакетном режиме пропускаем пустые секунды между вызовами.
                if (observer == null && next < future.size() && waiting.isEmpty()
                        && cars.stream().allMatch(Elevator::idle))
                    now = future.get(next).created - 1;
            }
        } finally {
            phases.forceTermination();
            synchronized (this) { closed = true; }
            for (Thread t : workers) t.join();
        }
    }
}
