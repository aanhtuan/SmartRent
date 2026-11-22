package com.smartrent.shared.application;
import java.time.LocalDate;
import java.util.*;
/** Public in-process query port; contains only the minimum notification context. */
public interface ReminderSource {
  record Candidate(UUID sourceId, String sourceType, String type, String stage,
      LocalDate anchor, List<UUID> recipients, String message) {}
  List<Candidate> candidates(LocalDate today, UUID afterId, int limit);
}
