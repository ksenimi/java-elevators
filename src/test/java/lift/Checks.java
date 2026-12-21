package lift;

import java.util.*;

public final class Checks {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static void rejected(Runnable action) {
        try {
            action.run();
            throw new AssertionError("Ожидался отказ");
        } catch (IllegalArgumentException expected) { }
    }

    static void validation() {
        rejected(() -> new Config(1, new int[]{90}, 5, 1, 2, 1));
        rejected(() -> new Config(4, new int[]{90}, 5, 2, 1, 1));
        Simulation s = new Simulation(Config.demo(), Dispatcher.ETA);
        rejected(() -> s.call(1, 1, 60));
        rejected(() -> s.call(1, 13, 60));
        rejected(() -> s.call(1, 5, 501));
        rejected(() -> s.call(1, 5, -1));
        Passenger p = new Passenger(1, 2, 3, 60);
        try {
            p.destination();
            throw new AssertionError("Цель раскрыта до посадки");
        } catch (IllegalStateException expected) { }
    }

    static void routing() throws Exception {
        Simulation s = new Simulation(new Config(10, new int[]{150}, 0, 1, 1, 1), Dispatcher.ETA);
        s.call(1, 9, 80);
        s.call(3, 6, 70);
        s.call(4, 2, 50);
        s.call(5, 8, 60);
        s.finish();
        Report r = s.run(null);
        List<Passenger> p = s.accepted;
        check(p.get(0).boarded == 0 && p.get(1).boarded == 4, "Попутная остановка");
        check(p.get(2).boarded > p.get(0).arrived, "Посадка против движения");
        check(p.get(3).boarded > p.get(1).arrived, "Повторная подача после перегруза");
        check(r.count == 4 && s.cars.get(0).peak == 150, "Лимит веса");
    }

    static void selection() {
        Elevator moving = new Elevator(1, 300);
        Elevator free = new Elevator(2, 300);
        moving.pickups.add(new Passenger(0, 1, 9, 80));
        moving.step(0);
        free.floor = 8;
        Passenger next = new Passenger(1, 3, 6, 60);
        check(Dispatcher.ETA.choose(Arrays.asList(moving, free), next, 10) == moving,
                "Не выбран попутный лифт");
        check(moving.floor == 1 && moving.load == 80 && next.boarded < 0, "Прогноз испортил состояние");
    }

    static void closing() throws Exception {
        Simulation s = new Simulation(new Config(8, new int[]{50, 100}, 50, 1, 3, 3), Dispatcher.ETA);
        Report r = s.run((model, last) -> {
            if (model.now == 0) {
                model.call(2, 8, 90);
                model.finish();
            }
        });
        check(r.count == 2 && s.accepted.get(1).car == 2, "Завершение с потерей вызовов");
        Simulation empty = new Simulation(new Config(2, new int[]{40}, 0, 1, 1, 0), Dispatcher.LOOK);
        empty.finish();
        check(empty.run(null).meanWait == 0, "Пустой отчёт");
    }

    static void flow() throws Exception {
        Config c = new Config(15, new int[]{90, 150, 210}, 400, 1, 3, 100);
        for (Dispatcher d : Dispatcher.values()) {
            Simulation s = new Simulation(c, d);
            Report r = s.run((model, last) -> {
                check(model.now < 50000, "Зависание");
                for (Elevator car : model.cars) {
                    check(car.floor >= 1 && car.floor <= c.floors, "Выезд за границы");
                    check(car.load >= 0 && car.load <= car.limit, "Перегруз");
                    check(car.inside.stream().mapToInt(p -> p.weight).sum() == car.load, "Баланс веса");
                }
            });
            check(r.count == c.count && s.cars.stream().mapToInt(a -> a.delivered).sum() == c.count,
                    "Потерянные пассажиры");
            int prev = -1;
            for (Passenger p : s.accepted) {
                check(p.created - prev >= 1 && p.created - prev <= 3, "Интервал");
                check(p.boarded >= p.created && p.arrived > p.boarded, "Хронология");
                prev = p.created;
            }
            check(r.csv.equals(new Simulation(c, d).run(null).csv), "Воспроизводимость " + d);
        }
        check(Thread.getAllStackTraces().keySet().stream().noneMatch(t ->
                t.isAlive() && t.getName().startsWith("Elevator-")), "Рабочие потоки остались запущены");
    }

    public static void main(String[] args) throws Exception {
        validation();
        routing();
        selection();
        closing();
        flow();
        System.out.println("OK: 5 test groups, 3 strategies, 2400 generated trips");
    }
}
