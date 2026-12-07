package dispatch.text;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

@Component
class CentroidIndex {
    private record Row(String label, List<String> words) {}
    private static final Pattern WORD = Pattern.compile("[\\p{L}\\p{N}]+");
    private final Map<String, Double> idf = new HashMap<>();
    private final Map<String, Map<String, Double>> directions = new HashMap<>();

    CentroidIndex() throws IOException {
        var rows = new ArrayList<Row>();
        var documents = new HashMap<String, Integer>();
        try (var input = new ClassPathResource("examples.tsv").getInputStream();
             var lines = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8))) {
            for (String line : lines.lines().toList()) {
                var fields = line.split("\t", 2);
                var words = tokens(fields[1]);
                rows.add(new Row(fields[0], words));
                new HashSet<>(words).forEach(w -> documents.merge(w, 1, Integer::sum));
            }
        }
        documents.forEach((w, count) -> idf.put(w, 1 + Math.log((1.0 + rows.size()) / (1 + count))));
        for (Row row : rows) {
            var sum = directions.computeIfAbsent(row.label(), k -> new HashMap<>());
            vector(row.words()).forEach((w, weight) -> sum.merge(w, weight, Double::sum));
        }
        directions.values().forEach(CentroidIndex::normalize);
    }

    String closest(String phrase) {
        var input = vector(tokens(phrase));
        String answer = "neutral";
        double best = 0;
        for (var classVector : directions.entrySet()) {
            double dot = 0;
            for (var term : input.entrySet()) {
                dot += term.getValue() * classVector.getValue().getOrDefault(term.getKey(), 0.0);
            }
            if (dot > best + 1e-12) {
                answer = classVector.getKey();
                best = dot;
            } else if (Math.abs(dot - best) < 1e-12) {
                answer = "neutral";
            }
        }
        return answer;
    }

    private static List<String> tokens(String sentence) {
        return WORD.matcher(sentence.toLowerCase(Locale.ROOT)).results().map(MatchResult::group).toList();
    }

    private Map<String, Double> vector(List<String> words) {
        var v = new HashMap<String, Double>();
        for (String word : words) {
            if (idf.containsKey(word)) {
                v.merge(word, idf.get(word), Double::sum);
            }
        }
        normalize(v);
        return v;
    }

    private static void normalize(Map<String, Double> v) {
        double length = Math.sqrt(v.values().stream().mapToDouble(x -> x * x).sum());
        if (length > 0) {
            v.replaceAll((word, weight) -> weight / length);
        }
    }
}
