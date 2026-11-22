package com.smartrent.contract.application;

import com.smartrent.contract.domain.*;
import com.smartrent.identity.application.Actor;
import com.smartrent.room.application.RoomAccess;
import com.smartrent.shared.api.*;
import com.smartrent.shared.application.*;
import com.smartrent.tenant.application.TenantAccess;
import java.time.*;
import java.util.*;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Profile("!foundation-test")
public class ContractService {
  private final java.util.List<ContractSettlementGuard> settlement;
  private final ContractRepository repo;
  private final ContractAccess access;
  private final ContractQueries queries;
  private final RoomAccess rooms;
  private final TenantAccess tenants;
  private final ContractBillingGuard billing;
  private final Clock clock;
  private final ApplicationEventPublisher events;

  public ContractService(
      ContractRepository r,
      ContractAccess a,
      ContractQueries q,
      RoomAccess rooms,
      TenantAccess t,
      ContractBillingGuard b,
      Clock c,
      ApplicationEventPublisher e, java.util.List<ContractSettlementGuard> settlement) {
    this.settlement=settlement;
    repo = r;
    access = a;
    queries = q;
    this.rooms = rooms;
    tenants = t;
    billing = b;
    clock = c;
    events = e;
  }

  @Transactional(readOnly = true)
  public PageResponse<Contract> list(Actor a, UUID room, String status, int page, int size) {
    if (room != null) {
      if (a.landlord()) rooms.owned(room, a);
      else if (!repo.historicalRoom(room, a.id())) throw ApiFailure.missing();
    }
    if (status != null)
      Inputs.choice(
          status,
          "ACTIVE",
          "TERMINATED",
          "EXPIRED",
          "DRAFT",
          "PENDING_CONFIRMATION",
          "CONFIRMED",
          "CANCELLED");
    return new PageResponse<>(
        repo.visible(a.id(), a.landlord(), room, status, PageResponse.offset(page, size), size),
        page,
        size);
  }

  private void dates(LocalDate start, LocalDate end) {
    if (start == null || end == null || end.isBefore(start)) throw ApiFailure.invalid();
  }

  @Transactional
  public Contract create(
      Actor a, UUID tenant, UUID room, LocalDate start, LocalDate end, String status) {
    return create(a, tenant, room, start, end, status, null, null);
  }

  @Transactional
  public Contract create(
      Actor a,
      UUID tenant,
      UUID room,
      LocalDate start,
      LocalDate end,
      String status,
      Long rent,
      Long deposit) {
    return create(a,tenant,room,start,end,status,rent,deposit,null,null);
  }

  @Transactional
  public Contract create(Actor a,UUID tenant,UUID room,LocalDate start,LocalDate end,String status,Long rent,Long deposit,Integer paymentDay,String terms) {
    a.requireLandlord();
    if(paymentDay!=null&&(paymentDay<1||paymentDay>31)||terms!=null&&terms.length()>5000)throw ApiFailure.invalid();
    if (rent != null && (rent < 0 || rent > 1_000_000_000_000L)
        || deposit != null && (deposit < 0 || deposit > 1_000_000_000_000L))
      throw ApiFailure.invalid();
    dates(start, end);
    if (status != null && !status.equals("DRAFT")) throw ApiFailure.invalid();
    if (tenant == null || room == null) throw ApiFailure.invalid();
    rooms.lock(room, a);
    if (!rooms.active(room)) throw ApiFailure.state();
    tenants.managed(tenant, a);
    if (repo.overlaps(room, null, start, end)) throw ApiFailure.conflict();
    var c = new Contract();
    c.tenantProfileId = tenant;
    c.roomId = room;
    c.startDate = start;
    c.endDate = end;
    c.status = "DRAFT";
    c.paymentDay=paymentDay;c.terms=terms;
    c.monthlyRent = rent;
    c.depositAmount = deposit;
    c = repo.save(c);
    events.publishEvent(
        new BusinessNotice(tenants.user(tenant), "CONTRACT_EVENT", "contract", c.id));
    return c;
  }

  @Transactional
  public Contract update(Actor a, UUID id, LocalDate start, LocalDate end, String status) {
    var c = access.lockOwned(id, a);
    if (!c.status.equals("ACTIVE")) throw ApiFailure.state();
    if (start == null && end == null && status == null) throw ApiFailure.invalid();
    if (status != null) Inputs.choice(status, "ACTIVE", "TERMINATED");
    var today = LocalDate.now(clock);
    boolean terminate = "TERMINATED".equals(status);
    if(!terminate && !c.legacyActivation && !"DRAFT".equals(c.status) && (start!=null||end!=null))throw ApiFailure.state();
    if (terminate) {
      for(var guard:settlement)guard.ensureSettled(c);
      if (start != null) throw ApiFailure.invalid();
      if (!c.startDate.isAfter(today)) {
        var chosen = end == null ? today : end;
        if (chosen.isBefore(c.startDate) || chosen.isAfter(today) || chosen.isAfter(c.endDate))
          throw ApiFailure.state();
        c.endDate = chosen;
      } else if (end != null && !end.equals(c.endDate)) throw ApiFailure.state();
      c.status = "TERMINATED";
    } else {
      if (start != null) c.startDate = start;
      if (end != null) c.endDate = end;
      dates(c.startDate, c.endDate);
      billing.ensureDates(c.id, c.startDate, c.endDate);
      if (repo.overlaps(c.roomId, c.id, c.startDate, c.endDate)) throw ApiFailure.conflict();
    }
    c = repo.save(c);
    events.publishEvent(
        new BusinessNotice(a.landlord()?tenants.user(c.tenantProfileId):rooms.owner(c.roomId), "CONTRACT_EVENT", "contract", c.id));
    return c;
  }

  @Transactional
  public Contract sign(Actor a, UUID id, String signatureData) {
    if (id == null || signatureData == null || signatureData.isBlank()) throw ApiFailure.invalid();
    var visible = access.visible(id, a);
    rooms.lockForTenancy(visible.roomId);
    var c = repo.find(id, true);
    if (c == null) throw ApiFailure.missing();
    if (!c.legacyActivation && !"PENDING_CONFIRMATION".equals(c.status)) throw ApiFailure.state();
    if (signatureData.length() > 200000) throw ApiFailure.invalid();

    if (a.landlord()) {
      rooms.owned(c.roomId, a);
      if (!c.legacyActivation
          && c.landlordSignature != null
          && !c.landlordSignature.equals(signatureData)) throw ApiFailure.conflict();
      c.landlordSignature = signatureData;
      c.landlordSignedAt = Instant.now(clock);
    } else {
      var profileUserId = tenants.user(c.tenantProfileId);
      if (!a.id().equals(profileUserId)) {
        throw new ApiFailure(
            403, "FORBIDDEN", "Only the tenant or landlord can sign this contract.");
      }
      if (!c.legacyActivation
          && c.tenantSignature != null
          && !c.tenantSignature.equals(signatureData)) throw ApiFailure.conflict();
      c.tenantSignature = signatureData;
      c.tenantSignedAt = Instant.now(clock);
    }
    if (!c.legacyActivation && c.tenantSignedAt != null && c.landlordSignedAt != null)
      c.status = "CONFIRMED";
    c = repo.save(c);
    events.publishEvent(
        new BusinessNotice(a.landlord()?tenants.user(c.tenantProfileId):rooms.owner(c.roomId), "CONTRACT_EVENT", "contract", c.id));
    return c;
  }
}
