package com.fiply.football.internal.sync;

import com.fiply.football.internal.domain.FixtureEvent;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.stream.Collectors;

@Component
public class ResultSignatureCalculator {

    public String compute(Integer goalsHome, Integer goalsAway, List<FixtureEvent> events) {
        String goals = events.stream()
                .filter(FixtureEvent::isScoringGoal)
                .map(event -> event.getPlayerApiId() + "-" + event.getAssistPlayerApiId())
                .sorted()
                .collect(Collectors.joining(","));
        long cards = events.stream().filter(FixtureEvent::isCard).count();
        String canonical = goalsHome + ":" + goalsAway + "|G:" + goals + "|C:" + cards;
        return sha256(canonical);
    }

    private String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }
}
