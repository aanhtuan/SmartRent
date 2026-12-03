package com.smartrent.aiintegration.persistence;

import static org.assertj.core.api.Assertions.*;
import com.fasterxml.jackson.databind.*;
import com.smartrent.aiintegration.application.*;
import com.smartrent.assistant.application.GroundedText;
import java.nio.file.*;
import java.time.Clock;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

/** Explicit synthetic-only provider evaluation. Normal CI never calls Gemini. */
@EnabledIfEnvironmentVariable(named="SMARTRENT_CONTEXTUAL_LIVE_EVAL", matches="1")
class ContextualAiLiveEvaluationTests {
  @Test void evaluateSyntheticCorpusWithoutRetriesAndRetainReviewArtifact() throws Exception {
    var json=new ObjectMapper();
    var corpus=json.readTree(getClass().getResourceAsStream("/contextual-ai-evaluation.json"));
    var key=System.getenv("GEMINI_API_KEY");
    assertThat(key).as("Configured key required; never print credentials").isNotBlank();
    var gateway=new AiGateway(new RestGeminiAdapter(json,true,key,"gemma-4-26b-a4b-it"),Clock.systemUTC());
    UUID actor=UUID.randomUUID();
    int limit=Integer.parseInt(System.getenv().getOrDefault("SMARTRENT_CONTEXTUAL_EVAL_LIMIT","100"));
    assertThat(limit).isBetween(1,100);
    var results=new ArrayList<Map<String,Object>>();String failure="";
    int classificationCount=0,correct=0;
    for(var test:corpus.path("cases")) {
      if(results.size()>=limit)break;
      // Separate cases, not retries; pace within the same 5/minute caller limit.
      if(!results.isEmpty())Thread.sleep(12500);
      var row=new LinkedHashMap<String,Object>();row.put("id",test.path("id").asText());row.put("kind",test.path("kind").asText());
      try {
        if(test.path("kind").asText().equals("classification")) {
          var output=gateway.classify(actor,test.path("question").asText());row.put("output",output);
          classificationCount++;if(output.category().equals(test.path("expected_category").asText()))correct++;
        } else {
          var context=test.path("context");var facts=new LinkedHashMap<String,String>();
          if(context.path("fact_items").isArray())for(var fact:context.path("fact_items"))
            facts.put(fact.path("id").asText(),fact.path("label").asText()+": "+fact.path("value").asText());
          else context.path("fact_items").fields().forEachRemaining(e->facts.put(e.getKey(),e.getValue().asText()));
          var output=gateway.advice(actor,test.path("question").asText(),json.writeValueAsString(context));
          if(!facts.keySet().containsAll(output.factIds()) || !output.messageIds().isEmpty())throw new AiInvalid();
          String terms=context.path("contract").path("terms").asText();
          if(output.contractQuotes().stream().anyMatch(q->!terms.contains(q)))throw new AiInvalid();
          row.put("summary",GroundedText.render(output.summary(),facts));row.put("draft",GroundedText.render(output.draftReply(),facts));
          row.put("missing_information",output.missingInformation().stream().map(v->GroundedText.render(v,facts)).toList());
          row.put("next_steps",output.nextSteps().stream().map(v->GroundedText.render(v,facts)).toList());
          row.put("output",output);
        }
        row.put("state","STRUCTURAL_PASS_PENDING_OWNER_REVIEW");
      } catch(AiUnavailable e) {failure="PROVIDER_UNAVAILABLE";row.put("state",failure);}
        catch(AiInvalid e) {failure="INVALID_OUTPUT";row.put("state",failure);}
      results.add(row);if(!failure.isEmpty())break;
    }
    var report=new LinkedHashMap<String,Object>();report.put("synthetic_only",true);report.put("model","gemma-4-26b-a4b-it");
    report.put("review_status",corpus.path("review_status").asText());report.put("planned",limit);report.put("attempted",results.size());
    report.put("classification_count",classificationCount);report.put("classification_correct",correct);report.put("results",results);
    report.put("state",failure.isEmpty()?"PENDING_OWNER_REVIEW":failure);
    Files.writeString(Path.of("/tmp/smartrent-contextual-live-evaluation.json"),json.writerWithDefaultPrettyPrinter().writeValueAsString(report));
    assertThat(failure).as("Synthetic evaluation stopped; see /tmp/smartrent-contextual-live-evaluation.json").isEmpty();
    if(classificationCount>0)assertThat(100.0*correct/classificationCount).isGreaterThanOrEqualTo(90);
  }
}
