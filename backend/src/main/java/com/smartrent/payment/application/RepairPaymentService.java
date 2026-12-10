package com.smartrent.payment.application;

import com.smartrent.identity.application.Actor;
import com.smartrent.maintenance.application.RepairSettlementAccess;
import com.smartrent.maintenance.application.RepairSettlementAccess.*;
import com.smartrent.payment.persistence.RepairPaymentStore;
import com.smartrent.shared.api.*;
import com.smartrent.shared.application.*;
import java.time.Instant;
import java.util.*;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
@Profile("!foundation-test")
public class RepairPaymentService {
  private final RepairSettlementAccess maintenance;
  private final RepairPaymentStore store;
  private final ApplicationEventPublisher events;
  public RepairPaymentService(RepairSettlementAccess maintenance,RepairPaymentStore store,ApplicationEventPublisher events) {
    this.maintenance=maintenance;this.store=store;this.events=events;
  }
  public record Receipt(long amount,String transferReference,String note,Instant paidAt) {}
  public record View(UUID reportId,UUID requestId,Long amount,UUID paymentQrMediaId,
      String workDescription,Instant createdAt,String status,long revision,Feedback tenantFeedback,Receipt receipt) {}
  private View view(Quote q) {
    var paid=store.find(q.reportId());
    return new View(q.reportId(),q.requestId(),q.amount(),q.paymentQrMediaId(),q.workDescription(),q.createdAt(),
        paid==null?q.status():"PAID",q.revision(),q.tenantFeedback(),paid==null?null:
            new Receipt(paid.amount(),paid.transferReference(),paid.note(),paid.paidAt()));
  }
  @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
  public PageResponse<View> forRequest(Actor actor,UUID id,int page,int size) {
    var quotes=maintenance.forRequest(actor,id,page,size);
    return new PageResponse<>(quotes.items().stream().map(this::view).toList(),page,size);
  }
  @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
  public PageResponse<View> forTechnician(Actor actor,int page,int size) {
    var quotes=maintenance.forTechnician(actor,page,size);
    return new PageResponse<>(quotes.items().stream().map(this::view).toList(),page,size);
  }
  @Transactional
  public View confirm(Actor actor,UUID id,UUID report,Long revision,UUID key,String reference,String note,Boolean confirmed) {
    actor.requireLandlord();
    if(key==null || revision==null || !Boolean.TRUE.equals(confirmed))throw ApiFailure.invalid();
    Inputs.text(reference,200);if(note!=null && note.length()>1000)throw ApiFailure.invalid();
    var q=maintenance.lockForPayment(actor,id,report);
    String digest=CommandDigest.of(id,report,revision,reference,note,confirmed);
    var replay=store.receipt(actor.id(),key);
    if(replay!=null) {
      if(!replay.requestDigest().equals(digest))throw ApiFailure.conflict();
      return view(q);
    }
    if(store.find(report)!=null)throw new ApiFailure(409,"ALREADY_PAID","Khoản sửa chữa này đã được ghi nhận thanh toán. Tải lại hồ sơ.");
    if(q.revision()!=revision)throw ApiFailure.conflict();
    if(!q.status().equals("READY_TO_PAY"))throw new ApiFailure(422,"REPAIR_NOT_PAYABLE",
        "Chỉ ghi nhận thanh toán sau khi người thuê xác nhận đạt cho đúng báo cáo sửa chữa này.");
    store.insert(report,id,actor.id(),q.technicianUserId(),q.amount(),reference,note,key,digest);
    events.publishEvent(new BusinessNotice(q.technicianUserId(),"REPAIR_PAYMENT_RECORDED","maintenance_request",id));
    events.publishEvent(new BusinessNotice(actor.id(),"REPAIR_PAYMENT_RECORDED","maintenance_request",id));
    return view(q);
  }
}
