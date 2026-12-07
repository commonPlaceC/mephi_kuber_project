package dispatch.text;

import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@ConditionalOnProperty(name = "heap.exercise", havingValue = "true")
@RequestMapping("/lab/heap")
class HeapExercise {
    private static final int CHUNK = 128 * 1024;
    private static final double TARGET = 0.88;
    private final ArrayList<byte[]> retained = new ArrayList<>();

    @PostMapping("/hold")
    synchronized Map<String, Long> hold() {
        var memory = ManagementFactory.getMemoryMXBean();
        var max = memory.getHeapMemoryUsage().getMax();
        if (max > 160L * 1024 * 1024) {
            throw new IllegalStateException("Start the exercise replica with -Xmx96m");
        }
        // Force collection before sizing. A live array in retained survives the next scrape.
        System.gc();
        long target = (long) (max * TARGET);
        while (memory.getHeapMemoryUsage().getUsed() + CHUNK <= target) {
            retained.add(new byte[CHUNK]);
        }
        return status();
    }

    @PostMapping("/release")
    synchronized Map<String, Long> release() {
        retained.clear();
        System.gc();
        return status();
    }

    private Map<String, Long> status() {
        var usage = ManagementFactory.getMemoryMXBean().getHeapMemoryUsage();
        return Map.of("used", usage.getUsed(), "max", usage.getMax(),
                "retained", (long) retained.size() * CHUNK);
    }
}
