package com.smartrent.aiintegration.application;

import com.smartrent.aiintegration.domain.Classification;

public interface AiProvider {
  Classification classify(String minimizedDescription);

  Answer answer(String minimizedQuestion, String authorizedContext);

  default CaseAdvice advice(String question, String context) {
    throw new AiUnavailable();
  }

  default UtilityAdvice utilityAdvice(String authorizedContext) { throw new AiUnavailable(); }

  record UtilityAdvice(String summary,java.util.List<String> possibleCauses,java.util.List<String> checks,
      java.util.List<String> savingTips,java.util.List<String> evidencePeriods,boolean requiresMoreInformation) {
    public UtilityAdvice {
      if(summary==null || summary.isBlank() || summary.length()>1000) throw new IllegalArgumentException("Invalid summary");
      possibleCauses=bounded(possibleCauses); checks=bounded(checks); savingTips=bounded(savingTips);
      if(evidencePeriods==null || evidencePeriods.isEmpty() || evidencePeriods.size()>4
          || evidencePeriods.stream().anyMatch(p->p==null || !p.matches("[0-9]{4}-[0-9]{2}-01")))
        throw new IllegalArgumentException("Invalid evidence periods");
      evidencePeriods=java.util.List.copyOf(evidencePeriods);
    }
    private static java.util.List<String> bounded(java.util.List<String> values) {
      if(values==null || values.size()>5 || values.stream().anyMatch(s->s==null || s.isBlank() || s.length()>300))
        throw new IllegalArgumentException("Invalid utility advice");
      return java.util.List.copyOf(values);
    }
  }

  record CaseAdvice(
      String intent, java.util.List<String> messageIds, java.util.List<String> contractQuotes,
      boolean requiresMoreInformation, String summary, String draftReply,
      java.util.List<String> missingInformation, java.util.List<String> nextSteps,
      java.util.List<String> factIds) {
    public CaseAdvice(String intent, java.util.List<String> messages, java.util.List<String> quotes, boolean missing) {
      this(intent, messages, quotes, missing, "", "", java.util.List.of(), java.util.List.of(), java.util.List.of());
    }
    public CaseAdvice {
      if (intent == null || !java.util.Set.of("ASK_CLARIFICATION", "REVIEW_CONTRACT", "REVIEW_INVOICE",
              "REVIEW_MAINTENANCE", "ARRANGE_APPOINTMENT", "ACKNOWLEDGE").contains(intent)
          || summary == null || summary.length() > 2000 || draftReply == null || draftReply.length() > 3000)
        throw new IllegalArgumentException("Invalid grounded advice");
      messageIds = bounded(messageIds, 10, 36);
      if (messageIds.stream().anyMatch(x -> !x.matches("[a-fA-F0-9-]{36}"))) throw new IllegalArgumentException();
      contractQuotes = bounded(contractQuotes, 5, 500);
      missingInformation = bounded(missingInformation, 5, 200);
      nextSteps = bounded(nextSteps, 5, 300);
      factIds = bounded(factIds, 40, 100);
    }
    private static java.util.List<String> bounded(java.util.List<String> values, int count, int length) {
      if (values == null || values.size() > count || values.stream().anyMatch(x -> x == null || x.isBlank() || x.length() > length))
        throw new IllegalArgumentException("Invalid grounded advice list");
      return java.util.List.copyOf(values);
    }
  }

  record Answer(String answer, boolean requiresMoreInformation) {
    public Answer {
      if (answer == null || answer.isBlank() || answer.length() > 4000)
        throw new IllegalArgumentException("Invalid assistant output.");
    }
  }
}
