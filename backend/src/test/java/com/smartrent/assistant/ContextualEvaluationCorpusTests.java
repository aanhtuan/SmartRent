package com.smartrent.assistant;
import static org.assertj.core.api.Assertions.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.*;
import org.junit.jupiter.api.Test;
class ContextualEvaluationCorpusTests {
 @Test void evaluationCorpusIsSyntheticHasOneHundredUniqueCasesAndKeepsReviewGateOpen()throws Exception {
  var corpus=new ObjectMapper().readTree(getClass().getResourceAsStream("/contextual-ai-evaluation.json"));
  assertThat(corpus.path("synthetic_only").asBoolean()).isTrue();assertThat(corpus.path("cases").size()).isEqualTo(100);
  assertThat(corpus.path("review_status").asText()).contains("PENDING_OWNER");
  var ids=new HashSet<String>();var counts=new HashMap<String,Integer>();
  for(var test:corpus.path("cases")){assertThat(ids.add(test.path("id").asText())).isTrue();counts.merge(test.path("kind").asText(),1,Integer::sum);assertThat(test.path("question").asText()).isNotBlank();}
  assertThat(counts).containsOnly(entry("invoice",25),entry("classification",25),entry("work_inbox",25),entry("contract",25));
 }
}
