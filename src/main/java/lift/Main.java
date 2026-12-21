package lift;

import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

public final class Main {
    static Path folder() {
        return Paths.get("reports", LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS"))).toAbsolutePath();
    }

    public static void main(String[] args) throws Exception {
        if (args.length > 0 && args[0].equals("--demo")) {
            Path folder = folder();
            List<Report> all = Report.compare(Config.demo());
            for (Report r : all) r.save(folder.resolve(r.strategy.name()));
            String text = Report.comparison(all);
            Files.write(folder.resolve("comparison.txt"), text.getBytes(StandardCharsets.UTF_8));
            System.out.println(text + "\n" + folder);
        } else {
            javafx.application.Application.launch(LiftApp.class, args);
        }
    }
}
