package com.smartrent.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

import com.smartrent.notification.application.*;
import com.smartrent.notification.domain.NotificationRepository;
import com.smartrent.shared.application.BusinessNotice;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

class NotificationSseTests {
  private NotificationStreamService streamService;
  private NotificationRepository repo;
  private NotificationWriter writer;

  @BeforeEach
  void setUp() {
    streamService = new NotificationStreamService();
    repo = mock(NotificationRepository.class);
    writer = mock(NotificationWriter.class);
  }

  @Test
  void registersSseEmitterAndTracksCount() {
    UUID userId = UUID.randomUUID();

    assertThat(streamService.getActiveEmitterCount(userId)).isEqualTo(0);

    SseEmitter emitter = streamService.createEmitter(userId);

    assertThat(emitter).isNotNull();
    assertThat(streamService.getActiveEmitterCount(userId)).isEqualTo(1);
  }

  @Test
  void broadcastReachesRegisteredUser() {
    UUID userId = UUID.randomUUID();
    streamService.createEmitter(userId);

    // Broadcast notice
    streamService.broadcast(userId, "sample payload");

    assertThat(streamService.getActiveEmitterCount(userId)).isEqualTo(1);
  }

  @Test
  void onNoticeDispatchesBroadcastAndWritesPersistence() {
    UUID recipientId = UUID.randomUUID();
    UUID sourceId = UUID.randomUUID();
    BusinessNotice notice = new BusinessNotice(recipientId, "PAYMENT_RECEIVED", "payment", sourceId);

    NotificationStreamService mockStream = mock(NotificationStreamService.class);
    NotificationService svc = new NotificationService(repo, writer, mockStream);

    svc.persistNotice(notice);
    svc.onNotice(notice);

    verify(writer).write(notice);
    verify(mockStream).broadcast(eq(recipientId), any());
  }
  @Test void boundsConnectionsAndReleasesSlotsOnDisconnectAndShutdown() {
    UUID user=UUID.randomUUID(),other=UUID.randomUUID();
    for(int i=0;i<8;i++)streamService.createEmitter(user);
    org.assertj.core.api.Assertions.assertThatThrownBy(()->streamService.createEmitter(user))
        .isInstanceOf(com.smartrent.shared.api.ApiFailure.class);
    streamService.createEmitter(other);
    streamService.onDisabled(new com.smartrent.identity.application.AccountDisabled(user));
    assertThat(streamService.getActiveEmitterCount(user)).isZero();
    assertThat(streamService.getActiveEmitterCount(other)).isEqualTo(1);
    streamService.createEmitter(user);
    var callback=mock(Runnable.class);
    streamService.stop(callback);
    verify(callback).run();
    assertThat(streamService.isRunning()).isFalse();
    org.assertj.core.api.Assertions.assertThatThrownBy(()->streamService.createEmitter(user))
        .isInstanceOf(com.smartrent.shared.api.ApiFailure.class);
    assertThat(streamService.getActiveEmitterCount(user)).isZero();
    assertThat(streamService.getActiveEmitterCount(other)).isZero();
  }

  @Test void failedNetworkWriteRemovesDeadConnectionWithoutBlockingOtherUsers() throws Exception {
    UUID user=UUID.randomUUID(),other=UUID.randomUUID();
    var broken=mock(SseEmitter.class);
    doThrow(new java.io.IOException("client disconnected")).when(broken).send(any(SseEmitter.SseEventBuilder.class));
    @SuppressWarnings("unchecked") var emitters=(java.util.Map<UUID,java.util.List<SseEmitter>>)
        org.springframework.test.util.ReflectionTestUtils.getField(streamService,"userEmitters");
    emitters.put(user,new java.util.concurrent.CopyOnWriteArrayList<>(java.util.List.of(broken)));
    streamService.createEmitter(other);
    streamService.broadcast(user,"update");
    assertThat(streamService.getActiveEmitterCount(user)).isZero();
    assertThat(streamService.getActiveEmitterCount(other)).isEqualTo(1);
  }
}
