package com.smartrent.notification.application;

import com.smartrent.notification.domain.*;
import com.smartrent.shared.application.BusinessNotice;
import java.time.Instant;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import org.springframework.transaction.event.*;

@Service @Profile("!foundation-test")
public class UtilityAlertNotifications {
  public record Stored(BusinessNotice notice) {}
  private final NotificationRepository repo;
  private final ApplicationEventPublisher events;
  private final NotificationService notifications;
  public UtilityAlertNotifications(NotificationRepository repo,ApplicationEventPublisher events,NotificationService notifications) {
    this.repo=repo;this.events=events;this.notifications=notifications;
  }
  @Transactional(propagation=Propagation.MANDATORY)
  public void once(UUID recipient,UUID invoice) {
    var notice=new BusinessNotice(recipient,"UTILITY_USAGE_ALERT","invoice",invoice);
    if(repo.createOnce(new Notification(UUID.randomUUID(),recipient,notice.type(),NotificationMessages.message(notice.type()),
        null,Instant.now(),"invoice",invoice),"utility-usage-v1:"+recipient+":"+invoice))
      events.publishEvent(new Stored(notice));
  }
  @TransactionalEventListener(phase=TransactionPhase.AFTER_COMMIT)
  public void signal(Stored stored) { notifications.onNotice(stored.notice()); }
}
