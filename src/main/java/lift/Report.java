package lift;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

final class Report {
    final Dispatcher strategy;
    final int count, duration, maxWait, stops, distance;
    final double meanWait, meanRide;
    final String summary, csv;

    Report(Simulation s) {
        strategy = s.strategy;
        count = s.accepted.size();
        duration = s.now;
        long waited = 0, travelled = 0;
        int worst = 0;
        StringBuilder rows = new StringBuilder("\uFEFF№;Лифт;Откуда;Куда;Вес_кг;Вызов_с;Посадка_с;Выход_с;Ожидание_с;Поездка_с\n");
        for (Passenger p : s.accepted) {
            if (p.arrived < p.boarded || p.boarded < p.created)
                throw new IllegalStateException("Незавершённая поездка №" + p.number);
            int wait = p.boarded - p.created, ride = p.arrived - p.boarded;
            waited += wait;
            travelled += ride;
            worst = Math.max(worst, wait);
            rows.append(p.number).append(';').append(p.car).append(';').append(p.from).append(';')
                .append(p.destination()).append(';').append(p.weight).append(';').append(p.created)
                .append(';').append(p.boarded).append(';').append(p.arrived).append(';')
                .append(wait).append(';').append(ride).append('\n');
        }
        csv = rows.toString();
        meanWait = (double) waited / Math.max(1, count);
        meanRide = (double) travelled / Math.max(1, count);
        maxWait = worst;
        stops = s.cars.stream().mapToInt(c -> c.stops).sum();
        distance = s.cars.stream().mapToInt(c -> c.distance).sum();
        StringBuilder text = new StringBuilder();
        try (Formatter f = new Formatter(text, Locale.forLanguageTag("ru"))) {
            f.format("ИТОГИ СИМУЛЯЦИИ   /   %s%n%n", strategy);
            f.format("Этажей — %d     Лифтов — %d     Время — %d с%n", s.config.floors, s.cars.size(), duration);
            f.format("Интервал — %d–%d с     Seed — %d%n", s.config.minDelay, s.config.maxDelay, s.config.seed);
            f.format("Автоматических вызовов — %d из %d     Ручных — %d%n%n", s.next, s.config.count, count - s.next);
            f.format("Принято и доставлено — %d%n", count);
            f.format("Ожидание в среднем — %.2f с     Максимум — %d с%n", meanWait, maxWait);
            f.format("Поездка в среднем — %.2f с%n", meanRide);
            f.format("Пройдено этажей — %d     Остановок — %d%n%n", distance, stops);
            f.format("Лифт    Доставлено    Этажей    Стопов    Пик / лимит, кг%n");
            for (Elevator c : s.cars)
                f.format("Л%-5d  %10d    %6d    %6d    %4d / %d%n", c.id, c.delivered, c.distance, c.stops, c.peak, c.limit);
        }
        summary = text.toString();
    }

    void save(Path folder) throws IOException {
        Files.createDirectories(folder);
        Files.write(folder.resolve("report.txt"), summary.getBytes(StandardCharsets.UTF_8));
        Files.write(folder.resolve("trips.csv"), csv.getBytes(StandardCharsets.UTF_8));
    }

    static List<Report> compare(Config c) throws InterruptedException {
        if (c.count == 0) throw new IllegalArgumentException("Для сравнения задайте хотя бы один автоматический вызов.");
        List<Report> results = new ArrayList<>();
        for (Dispatcher algorithm : Dispatcher.values())
            results.add(new Simulation(c, algorithm).run(null));
        return results;
    }

    static String comparison(List<Report> results) {
        StringBuilder table = new StringBuilder("Алгоритм                 Среднее   Максимум   Этажей   Стопов\n");
        for (Report r : results)
            table.append(String.format(Locale.forLanguageTag("ru"), "%-22s %7.2f с %7d с %8d %8d%n",
                    r.strategy, r.meanWait, r.maxWait, r.distance, r.stops));
        return table.toString();
    }
}
