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
