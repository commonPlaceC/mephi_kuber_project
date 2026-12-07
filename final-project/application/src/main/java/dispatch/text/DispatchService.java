package dispatch.text;

import java.util.Map;
import io.micrometer.tracing.Tracer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@SpringBootApplication
public class DispatchService {
    public static void main(String[] args) {
        SpringApplication.run(DispatchService.class, args);
    }
}

@RestController
class TextResource {
    private static final Logger LOG = LoggerFactory.getLogger(TextResource.class);
    private final CentroidIndex index;
    private final Tracer tracer;
    private final String replica = System.getenv().getOrDefault("HOSTNAME", "local");

    TextResource(CentroidIndex index, Tracer tracer) {
        this.index = index;
        this.tracer = tracer;
    }

    @GetMapping("/api/sentiment")
    ResponseEntity<Map<String, String>> classify(@RequestParam String text) {
        if (text.isBlank() || text.length() > 4096) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Expected 1 to 4096 characters");
        }
        String label = index.closest(text);
        var log = LOG.atInfo().addKeyValue("event", "classification")
                .addKeyValue("sentiment", label).addKeyValue("replica", replica);
        var span = tracer.currentSpan();
        if (span != null) {
            span.tag("dispatch.sentiment", label);
        }
        log.log("dispatch.classified");
        return ResponseEntity.ok().header("X-Replica", replica).body(Map.of("sentiment", label));
    }
}
