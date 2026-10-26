package com.fiply.football.internal.sync;

import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.locks.ReentrantLock;

class MediaRequestPacer implements ClientHttpRequestInterceptor {

    private final Duration minInterval;
    private final ReentrantLock lock = new ReentrantLock(true);
    private Instant nextSlot = Instant.EPOCH;

    MediaRequestPacer(Duration minInterval) {
        this.minInterval = minInterval;
    }

    @Override
    public ClientHttpResponse intercept(HttpRequest request, byte[] body, ClientHttpRequestExecution execution)
            throws IOException {
        Instant wakeAt;
        lock.lock();
        try {
            Instant now = Instant.now();
            Instant slot = nextSlot.isAfter(now) ? nextSlot : now;
            nextSlot = slot.plus(minInterval);
            wakeAt = slot;
        } finally {
            lock.unlock();
        }
        Duration wait = Duration.between(Instant.now(), wakeAt);
        if (wait.isPositive()) {
            try {
                Thread.sleep(wait);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IOException("Interrupted while pacing media downloads", e);
            }
        }
        return execution.execute(request, body);
    }
}
