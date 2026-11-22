package com.smartrent.notification.application;
import com.smartrent.shared.application.ReminderSource;
import java.time.*;
import java.util.*;
import org.springframework.context.annotation.*;
import org.springframework.scheduling.annotation.*;
import org.springframework.stereotype.Service;
@Configuration
@EnableScheduling
@Profile("!foundation-test")
class ReminderSchedulingConfiguration {}
@Service
@Profile("!foundation-test")
public class ReminderScheduler {
 private final List<ReminderSource> sources;private final NotificationWriter writer;private final Clock clock;
 public ReminderScheduler(List<ReminderSource> sources,NotificationWriter writer,Clock clock){this.sources=sources;this.writer=writer;this.clock=clock;}
 @Scheduled(initialDelayString="${smartrent.reminders.initial-delay-ms:60000}",fixedDelayString="${smartrent.reminders.interval-ms:3600000}")
 public void check() {checkAt(LocalDate.now(clock));}
 public void checkAt(LocalDate today) {
  for(var source:sources) {UUID after=null;while(true){var batch=source.candidates(today,after,100);for(var candidate:batch)for(var recipient:candidate.recipients()) writer.remind(candidate,recipient);if(batch.size()<100)break;after=batch.getLast().sourceId();}}
 }
}
