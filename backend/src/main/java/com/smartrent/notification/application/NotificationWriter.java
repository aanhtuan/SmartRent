package com.smartrent.notification.application;

import com.smartrent.notification.domain.*;
import com.smartrent.shared.application.BusinessNotice;
import java.time.Instant;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
@Profile("!foundation-test")
public class NotificationWriter {
  private final NotificationRepository repo;

  public NotificationWriter(NotificationRepository r) {
    repo = r;
  }

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public boolean remind(
      com.smartrent.shared.application.ReminderSource.Candidate c, UUID recipient) {
    String key =
        recipient + ":" + c.sourceType() + ":" + c.sourceId() + ":" + c.anchor() + ":" + c.stage();
    return repo.createOnce(
        new Notification(
            UUID.randomUUID(),
            recipient,
            c.type(),
            c.message(),
            null,
            Instant.now(),
            c.sourceType(),
            c.sourceId()),
        key);
  }

  @Transactional(propagation = Propagation.REQUIRED)
  public void write(BusinessNotice e) {
    repo.create(
        new Notification(
            UUID.randomUUID(),
            e.recipient(),
            e.type(),
            NotificationMessages.message(e.type()),
            null,
            Instant.now(),
            e.sourceType(),
            e.sourceId()));
  }
}
