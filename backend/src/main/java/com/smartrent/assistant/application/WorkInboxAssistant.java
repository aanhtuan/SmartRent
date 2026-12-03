package com.smartrent.assistant.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartrent.aiintegration.application.*;
import com.smartrent.coordination.application.WorkInbox;
import com.smartrent.identity.application.Actor;
import com.smartrent.shared.api.ApiFailure;
import com.smartrent.shared.application.CommandDigest;
import com.smartrent.shared.application.SyntheticRuntimePolicy;
import java.time.*;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

@Service @Profile("!foundation-test")
public class WorkInboxAssistant {
  private final WorkInbox inbox;
  private final AiGateway ai;
  private final SyntheticRuntimePolicy policy;
  private final ObjectMapper json;
  public WorkInboxAssistant(WorkInbox inbox, AiGateway ai, SyntheticRuntimePolicy policy, ObjectMapper json) {
    this.inbox=inbox;this.ai=ai;this.policy=policy;this.json=json;
  }
  public Map<String,Object> preview(Actor actor) {
    actor.requireLandlord();
    policy.requireProviderAccess();
    var all = inbox.snapshot(actor);
    var selected = all.stream().limit(20).toList();
    var counts = new TreeMap<String,Long>();
    all.forEach(item -> counts.merge(group(item),1L,Long::sum));
    var facts = new LinkedHashMap<String,String>();
    facts.put("total", "Tổng số việc: " + all.size());
    facts.put("analyzed", "Số việc trong ngữ cảnh phân tích: " + selected.size());
    counts.forEach((key, count) -> facts.put("count_"+key, "Số việc nhóm " + key + ": " + count));
    var contextItems = new ArrayList<Map<String,Object>>();
    for (int i=0;i<selected.size();i++) {
      var item=selected.get(i);String ref="item_"+i;
      facts.put(ref, item.title()+" · Mốc theo dõi: "+item.dueDate());
      contextItems.add(Map.of("id",ref,"title",item.title(),"group",group(item),"tracking_date",item.dueDate()));
    }
    var out = new LinkedHashMap<String,Object>();
    String state="AVAILABLE", summary=""; List<String> missing=List.of(), steps=List.of();
    if (!selected.isEmpty()) try {
      var context=Map.of("source_type","work_inbox","fact_items",facts,"items",contextItems,"context_is_partial",all.size()>20);
      var result=ai.advice(actor.id(),"Tóm tắt công việc theo nhóm, giữ nguyên phạm vi và thứ tự. Mốc theo dõi không nhất thiết là hạn thanh toán.",json.writeValueAsString(context));
      if (!result.messageIds().isEmpty() || !result.contractQuotes().isEmpty() || !facts.keySet().containsAll(result.factIds())) throw new AiInvalid();
      summary=GroundedText.render(result.summary(),facts);
      if(summary.isBlank()) summary=facts.get("total")+". "+facts.get("analyzed")+".";
      missing=result.missingInformation().stream().map(v->GroundedText.render(v,facts)).toList();
      steps=result.nextSteps().stream().map(v->GroundedText.render(v,facts)).toList();
    } catch(AiInvalid e) {state="INVALID";summary="";missing=List.of();steps=List.of();}
      catch(AiUnavailable e) {state="UNAVAILABLE";}
      catch(ApiFailure e) {if(e.status()!=429)throw e;state="RATE_LIMITED";}
      catch(com.fasterxml.jackson.core.JsonProcessingException e) {throw new IllegalStateException("Cannot build inbox snapshot");}
    if (selected.isEmpty()) summary="Chưa có việc cần xử lý trong phạm vi của bạn.";
    out.put("state",state);out.put("summary",summary);out.put("missing_information",missing);out.put("next_steps",steps);
    out.put("items",selected);out.put("total",all.size());out.put("analyzed",selected.size());out.put("counts",counts);
    out.put("context_is_partial",all.size()>20);out.put("source_version",CommandDigest.of(all.toString()));
    out.put("model","gemma-4-26b-a4b-it");out.put("prompt_version","contextual-v3");out.put("expires_at",Instant.now().plusSeconds(600));
    return out;
  }
  private static String group(WorkInbox.Item item) {
    if (item.key().contains(":appointment:") || item.key().endsWith(":exchange")) return "coordination";
    return item.sourceType();
  }
}
