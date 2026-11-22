package com.smartrent.aiintegration.application;

import com.smartrent.aiintegration.domain.Classification;

public interface AiProvider {
  Classification classify(String minimizedDescription);

  Answer answer(String minimizedQuestion, String authorizedContext);

  default CaseAdvice advice(String question, String context) {
    throw new AiUnavailable();
  }

  record CaseAdvice(
      String intent,
      java.util.List<String> messageIds,
      java.util.List<String> contractQuotes,
      boolean requiresMoreInformation) {
    public CaseAdvice {
      if (!java.util.Set.of(
                  "ASK_CLARIFICATION",
                  "REVIEW_CONTRACT",
                  "REVIEW_INVOICE",
                  "REVIEW_MAINTENANCE",
                  "ARRANGE_APPOINTMENT",
                  "ACKNOWLEDGE")
              .contains(intent)
          || messageIds == null
          || messageIds.size() > 10
          || contractQuotes == null
          || contractQuotes.size() > 5
          || messageIds.stream().anyMatch(x -> x == null || x.length() != 36)
          || contractQuotes.stream().anyMatch(x -> x == null || x.isBlank() || x.length() > 500))
        throw new IllegalArgumentException("Invalid grounded advice.");
      messageIds = java.util.List.copyOf(messageIds);
      contractQuotes = java.util.List.copyOf(contractQuotes);
    }
  }

  record Answer(String answer, boolean requiresMoreInformation) {
    public Answer {
      if (answer == null || answer.isBlank() || answer.length() > 4000)
        throw new IllegalArgumentException("Invalid assistant output.");
    }
  }
}
