package com.smartrent.notification.application;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Service
@Profile("!foundation-test")
public class NotificationStreamService implements org.springframework.context.SmartLifecycle {
  private volatile boolean running = true;
  private static final Logger log = LoggerFactory.getLogger(NotificationStreamService.class);
  private static final Long EMITTER_TIMEOUT = 300_000L; // 5 minutes

  private final Map<UUID, List<SseEmitter>> userEmitters = new ConcurrentHashMap<>();

  public synchronized SseEmitter createEmitter(UUID userId) {
    if (!running) throw new com.smartrent.shared.api.ApiFailure(503, "UNAVAILABLE", "Notification stream is stopping.");
    var emitter = new SseEmitter(EMITTER_TIMEOUT);

    userEmitters.compute(userId, (id, list) -> {
      var active = list == null ? new CopyOnWriteArrayList<SseEmitter>() : list;
      if (active.size() >= 8) throw new com.smartrent.shared.api.ApiFailure(429, "RATE_LIMITED", "Too many notification connections.");
      active.add(emitter);
      return active;
    });

    emitter.onCompletion(() -> removeEmitter(userId, emitter));
    emitter.onTimeout(() -> { removeEmitter(userId, emitter); emitter.complete(); });
    emitter.onError(e -> removeEmitter(userId, emitter));

    try {
      emitter.send(
          SseEmitter.event()
              .name("connected")
              .data(Map.of("status", "connected", "userId", userId.toString())));
    } catch (IOException | IllegalStateException e) {
      log.debug("Failed to send initial SSE heartbeat to user {}", userId);
      removeEmitter(userId, emitter);
      emitter.complete();
    }

    return emitter;
  }

  public void broadcast(UUID userId, Object payload) {
    var emitters = userEmitters.get(userId);
    if (emitters == null || emitters.isEmpty()) return;

    for (var emitter : emitters) {
      try {
        emitter.send(SseEmitter.event().name("notification").data(payload));
      } catch (IOException | IllegalStateException e) {
        removeEmitter(userId, emitter);
      }
    }
  }

  private void removeEmitter(UUID userId, SseEmitter emitter) {
    userEmitters.computeIfPresent(userId, (id, list) -> {
      list.remove(emitter);
      return list.isEmpty() ? null : list;
    });
  }

  @org.springframework.transaction.event.TransactionalEventListener(phase = org.springframework.transaction.event.TransactionPhase.AFTER_COMMIT)
  public void onDisabled(com.smartrent.identity.application.AccountDisabled event) {
    disconnect(event.userId());
  }

  public void disconnect(UUID userId) {
    var emitters = userEmitters.remove(userId);
    if (emitters != null) for (var emitter : emitters) emitter.complete();
  }

  @jakarta.annotation.PreDestroy
  public synchronized void shutdown() {
    running = false;
    for (var user : List.copyOf(userEmitters.keySet())) disconnect(user);
  }

  // Stop before Boot's graceful web-server phase (MAX_VALUE - 1024), while
  // the servlet async infrastructure can still complete long-lived responses.
  @Override public int getPhase() { return Integer.MAX_VALUE; }
  @Override public boolean isRunning() { return running; }
  @Override public void start() { running = true; }
  @Override public void stop() { shutdown(); }
  @Override public void stop(Runnable callback) { try { shutdown(); } finally { callback.run(); } }

  public int getActiveEmitterCount(UUID userId) {
    var list = userEmitters.get(userId);
    return list == null ? 0 : list.size();
  }
}
