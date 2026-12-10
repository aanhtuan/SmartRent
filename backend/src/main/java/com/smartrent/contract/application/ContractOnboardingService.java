package com.smartrent.contract.application;

import com.smartrent.contract.domain.*;
import com.smartrent.identity.application.Actor;
import com.smartrent.inventory.application.InventoryService;
import com.smartrent.room.application.RoomAccess;
import com.smartrent.shared.api.ApiFailure;
import com.smartrent.shared.application.BusinessNotice;
import com.smartrent.tenant.application.TenantAccess;
import java.time.*;
import java.util.*;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Profile("!foundation-test")
public class ContractOnboardingService {
  private final ContractRepository repo;
  private final ContractAccess access;
  private final InventoryService inventory;
  private final RoomAccess rooms;
  private final TenantAccess tenants;
  private final Clock clock;
  private final ApplicationEventPublisher events;

  public ContractOnboardingService(
      ContractRepository repo,
      ContractAccess access,
      InventoryService inventory,
      RoomAccess rooms,
      TenantAccess tenants,
      Clock clock,
      ApplicationEventPublisher events) {
    this.repo = repo;
    this.access = access;
    this.inventory = inventory;
    this.rooms = rooms;
    this.tenants = tenants;
    this.clock = clock;
    this.events = events;
  }

  @Transactional
  public Contract action(Actor a, UUID id, String action) {
    var visible = access.visible(id, a);
    rooms.lockForTenancy(visible.roomId);
    var c = repo.find(id, true);
    if (c.legacyActivation) throw ApiFailure.state();
    if ("ACTIVATE".equals(action) && "ACTIVE".equals(c.status)) {
      a.requireLandlord();
      return c;
    }
    switch (action == null ? "" : action) {
      case "REQUEST_CONFIRMATION" -> {
        a.requireLandlord();
        if (!"DRAFT".equals(c.status) || c.monthlyRent == null || c.depositAmount == null)
          throw ApiFailure.state();
        c.status = "PENDING_CONFIRMATION";
      }
      case "CANCEL" -> {
        a.requireLandlord();
        if (!Set.of("DRAFT", "PENDING_CONFIRMATION", "CONFIRMED").contains(c.status)
            || c.landlordHandoverAt != null
            || c.tenantHandoverAt != null) throw ApiFailure.state();
        var d = inventory.getDepositByContract(a, id);
        if (d != null && "HELD".equals(d.status) && d.amount > 0) throw ApiFailure.state();
        c.status = "CANCELLED";
      }
      case "CONFIRM_HANDOVER" -> {
        requireHandoverReady(a, c);
        if (a.landlord()) {
          if (c.landlordHandoverAt == null) c.landlordHandoverAt = Instant.now(clock);
        } else if (c.tenantHandoverAt == null) c.tenantHandoverAt = Instant.now(clock);
      }
      case "ACTIVATE" -> {
        a.requireLandlord();
        var d = inventory.getDepositByContract(a, id);
        if (!"CONFIRMED".equals(c.status)
            || c.tenantSignedAt == null
            || c.landlordSignedAt == null
            || c.landlordHandoverAt == null
            || c.tenantHandoverAt == null
            || c.depositAmount == null
            || c.depositAmount > 0
                && (d == null || !"HELD".equals(d.status) || d.amount < c.depositAmount)
            || LocalDate.now(clock).isBefore(c.startDate)
            || LocalDate.now(clock).isAfter(c.endDate)
            || !rooms.active(c.roomId)) throw ApiFailure.state();
        if (repo.overlaps(c.roomId, c.id, c.startDate, c.endDate)) throw ApiFailure.conflict();
        c.status = "ACTIVE";
        c.activationAt = Instant.now(clock);
      }
      default -> throw ApiFailure.invalid();
    }
    c = repo.save(c);
    events.publishEvent(
        new BusinessNotice(a.landlord()?tenants.user(c.tenantProfileId):rooms.owner(c.roomId), "CONTRACT_EVENT", "contract", c.id));
    return c;
  }

  private void requireHandoverReady(Actor actor, Contract contract) {
    if (!"CONFIRMED".equals(contract.status))
      throw new ApiFailure(422, "HANDOVER_SIGNATURES_REQUIRED",
          "Cần hai bên ký xác nhận hợp đồng trước khi bàn giao hoặc nhận phòng.");
    var today = LocalDate.now(clock);
    if (today.isBefore(contract.startDate))
      throw new ApiFailure(422, "HANDOVER_NOT_STARTED",
          "Chưa đến ngày bắt đầu hợp đồng. Chỉ xác nhận bàn giao hoặc nhận phòng từ ngày "
              + contract.startDate.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")) + ".");
    if (today.isAfter(contract.endDate))
      throw new ApiFailure(422, "HANDOVER_CONTRACT_ENDED",
          "Hợp đồng đã hết hạn, không thể xác nhận bàn giao hoặc nhận phòng.");
    var deposit = inventory.getDepositByContract(actor, contract.id);
    if (contract.depositAmount == null || contract.depositAmount > 0
        && (deposit == null || !"HELD".equals(deposit.status) || deposit.amount < contract.depositAmount))
      throw new ApiFailure(422, "HANDOVER_DEPOSIT_REQUIRED",
          "Chủ trọ cần ghi nhận đủ tiền cọc thực nhận theo hợp đồng trước khi hai bên xác nhận bàn giao hoặc nhận phòng.");
  }
}
