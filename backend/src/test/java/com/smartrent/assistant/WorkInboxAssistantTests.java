package com.smartrent.assistant;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartrent.assistant.application.WorkInboxAssistant;
import com.smartrent.aiintegration.application.*;
import com.smartrent.coordination.application.WorkInbox;
import com.smartrent.identity.application.Actor;
import com.smartrent.identity.domain.AccountRole;
import com.smartrent.shared.application.SyntheticRuntimePolicy;
import com.smartrent.shared.api.ApiFailure;
import java.time.LocalDate;
import java.util.*;
import org.junit.jupiter.api.Test;

class WorkInboxAssistantTests {
  final WorkInbox inbox=mock(WorkInbox.class); final AiGateway ai=mock(AiGateway.class);
  final SyntheticRuntimePolicy policy=mock(SyntheticRuntimePolicy.class);
  final Actor owner=new Actor(UUID.randomUUID(),AccountRole.LANDLORD);
  WorkInboxAssistant service(){return new WorkInboxAssistant(inbox,ai,policy,new ObjectMapper().findAndRegisterModules());}
  @Test void summarizesTwentyFromWholeScopedSnapshotWithExactCountsAndServerLinks() {
    var items=java.util.stream.IntStream.range(0,25).mapToObj(i -> {
      var id=UUID.randomUUID();return new WorkInbox.Item("invoice:"+id+":pay","invoice",id,"Theo dõi khoản còn phải thu","LANDLORD",LocalDate.parse("2026-11-01").plusDays(i),"/cases/invoice/"+id);
    }).toList();
    when(inbox.snapshot(owner)).thenReturn(items);
    when(ai.advice(eq(owner.id()),anyString(),anyString())).thenReturn(new AiProvider.CaseAdvice("REVIEW_INVOICE",List.of(),List.of(),false,
        "{{fact:total}}; {{fact:analyzed}}.","",List.of(),List.of("Mở hồ sơ để kiểm tra."),List.of("total","analyzed")));
    var result=service().preview(owner);
    assertThat(result).containsEntry("total",25).containsEntry("analyzed",20).containsEntry("context_is_partial",true);
    assertThat((List<?>)result.get("items")).hasSize(20);
    assertThat(((Map<?,?>)result.get("counts")).get("invoice")).isEqualTo(25L);
    assertThat(result.get("summary").toString()).contains("25","20");
    when(ai.advice(eq(owner.id()),anyString(),anyString())).thenReturn(new AiProvider.CaseAdvice("ACKNOWLEDGE",List.of(),List.of(),false,
        "{{fact:hidden}}","",List.of(),List.of(),List.of("hidden")));
    assertThat(service().preview(owner)).containsEntry("state","INVALID").containsEntry("summary","");
  }
  @Test void tenantDeniedBeforeReadsOrProviderAndEmptyInboxMakesNoProviderCall() {
    assertThatThrownBy(()->service().preview(new Actor(UUID.randomUUID(),AccountRole.TENANT))).isInstanceOf(ApiFailure.class);
    verifyNoInteractions(inbox,ai,policy);
    when(inbox.snapshot(owner)).thenReturn(List.of());
    assertThat(service().preview(owner)).containsEntry("total",0).containsEntry("state","AVAILABLE");
    verifyNoInteractions(ai);
  }
  @Test void unavailableProviderKeepsSnapshotAndNoWrites() {
    var id=UUID.randomUUID();when(inbox.snapshot(owner)).thenReturn(List.of(new WorkInbox.Item("contract:"+id+":sign","contract",id,"Kiểm tra hợp đồng","LANDLORD",LocalDate.now(),"/cases/contract/"+id)));
    when(ai.advice(any(),any(),any())).thenThrow(new AiUnavailable());
    assertThat(service().preview(owner)).containsEntry("state","UNAVAILABLE").containsEntry("total",1);
    verify(inbox).snapshot(owner);verifyNoMoreInteractions(inbox);
  }
  @Test void paginatedSourceVersionCoversChangesBeyondTheFirstTwenty() {
    var items=new ArrayList<WorkInbox.Item>();
    for(int i=0;i<21;i++) {
      var id=UUID.randomUUID();
      items.add(new WorkInbox.Item("invoice:"+id+":pay","invoice",id,"Theo dõi khoản còn phải thu","LANDLORD",LocalDate.parse("2026-11-01").plusDays(i),"/cases/invoice/"+id));
    }
    when(inbox.snapshot(owner)).thenAnswer(invocation -> List.copyOf(items));
    when(inbox.list(owner,1,20)).thenCallRealMethod();
    var initial=inbox.list(owner,1,20);
    assertThat(initial).containsKey("source_version");
    var last=items.get(20);
    items.set(20,new WorkInbox.Item(last.key(),last.sourceType(),last.sourceId(),last.title(),last.nextActor(),last.dueDate().plusDays(1),last.url()));
    var changed=inbox.list(owner,1,20);
    assertThat(changed.get("items")).isEqualTo(initial.get("items"));
    assertThat(changed.get("total")).isEqualTo(initial.get("total"));
    assertThat(changed.get("source_version")).isNotEqualTo(initial.get("source_version"));
  }
}
