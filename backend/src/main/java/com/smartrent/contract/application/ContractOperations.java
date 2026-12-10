package com.smartrent.contract.application;

import com.smartrent.contract.domain.*;
import com.smartrent.contract.persistence.ContractOperationStore;
import com.smartrent.identity.application.Actor;
import com.smartrent.inventory.application.InventoryService;
import com.smartrent.payment.application.ContractDebtQueries;
import com.smartrent.room.application.RoomAccess;
import com.smartrent.shared.api.*;
import com.smartrent.shared.application.*;
import com.smartrent.tenant.application.TenantAccess;
import com.smartrent.utility.application.UtilityBillingQueries;
import java.time.*;
import java.util.*;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Profile("!foundation-test")
public class ContractOperations {
  private final com.smartrent.tenant.application.ContractResidents residents;
  private final ContractOperationStore db;
  private final ContractOperationQueries queries;
  private final ContractAccess access;
  private final ContractService contracts;
  private final ContractRepository repo;
  private final InventoryService inventory;
  private final ContractDebtQueries debt;
  private final UtilityBillingQueries utilities;
  private final TenantAccess tenants;
  private final RoomAccess rooms;
  private final ApplicationEventPublisher events;
  private final Clock clock;

  public ContractOperations(
      ContractOperationStore d,
      ContractOperationQueries q,
      ContractAccess a,
      ContractService c,
      ContractRepository r,
      InventoryService i,
      ContractDebtQueries b,
      UtilityBillingQueries u,
      TenantAccess t,
      RoomAccess rooms,
      ApplicationEventPublisher e,
      Clock clock,
      com.smartrent.tenant.application.ContractResidents residents) {
    this.residents = residents;
    db = d;
    queries = q;
    access = a;
    contracts = c;
    repo = r;
    inventory = i;
    debt = b;
    utilities = u;
    tenants = t;
    this.rooms = rooms;
    events = e;
    this.clock = clock;
  }

  private void notice(Contract c, Actor a) {
    events.publishEvent(
        new BusinessNotice(
            a.landlord() ? tenants.user(c.tenantProfileId) : access.owner(c.id),
            "CONTRACT_EVENT",
            "contract",
            c.id));
  }

  private void version(Map<String, Object> x, Long rev) {
    if (x == null || rev == null || ((Number) x.get("revision")).longValue() != rev)
      throw ApiFailure.conflict();
  }

  @Transactional(readOnly = true)
  public Map<String, Object> view(Actor a, UUID id) {
    access.visible(id, a);
    var result = new LinkedHashMap<String, Object>();
    var renewal = queries.renewal(id);
    if (renewal != null) {
      renewal = new LinkedHashMap<>(renewal);
      var next = access.visible((UUID) renewal.get("successor_id"), a);
      long held = ((Number) renewal.get("transfer_amount")).longValue(),
          required = next.depositAmount == null ? 0 : next.depositAmount;
      renewal.put("successor_status", next.status);
      renewal.put("can_confirm_transfer",
          renewal.get("tenant_confirmed_at") == null && readyForTransferConsent(next));
      renewal.put("successor_deposit", required);
      renewal.put("successor_rent", next.monthlyRent);
      renewal.put("transferred_amount", Math.min(held, required));
      renewal.put("top_up_amount", Math.max(0, required - held));
      renewal.put("refund_amount", Math.max(0, held - required));
    }
    result.put("renewal", renewal);
    result.put("checkout", queries.checkout(id));
    result.put(
        "checkout_history",
        db.rows(
            "SELECT * FROM contract_checkouts WHERE contract_id=:id ORDER BY revision DESC",
            "id",
            id));
    result.put("deposit_transfers", inventory.transferHistory(a, id));
    return result;
  }

  @Transactional
  public Map<String, Object> renew(Actor a, UUID id, LocalDate end, Long rent, Long deposit) {
    var c = access.lockOwned(id, a);
    var checkout = queries.checkout(id);
    if (!c.status.equals("ACTIVE") || queries.renewal(id) != null
        || checkout != null && !"SUPERSEDED".equals(checkout.get("state")))
      throw ApiFailure.state();
    if (rent == null || deposit == null) throw ApiFailure.invalid();
    var next =
        contracts.create(
            a,
            c.tenantProfileId,
            c.roomId,
            c.endDate.plusDays(1),
            end,
            "DRAFT",
            rent,
            deposit,
            c.paymentDay,
            c.terms);
    var d = inventory.getDepositByContract(a, id);
    long held = d != null && d.status.equals("HELD") ? d.amount : 0;
    db.execute(
        "INSERT INTO contract_renewals(previous_id,successor_id,transfer_amount,previous_end)"
            + " VALUES(:p,:s,:amount,:end)",
        "p",
        id,
        "s",
        next.id,
        "amount",
        held,
        "end",
        c.endDate);
    notice(c, a);
    return view(a, id);
  }

  private boolean readyForTransferConsent(Contract next) {
    return "CONFIRMED".equals(next.status)
        && next.landlordSignedAt != null && next.tenantSignedAt != null;
  }

  @Transactional
  public Map<String, Object> confirmRenewal(Actor a, UUID id, Long revision) {
    var c = access.visible(id, a);
    if (a.landlord())
      throw new ApiFailure(403, "FORBIDDEN", "Người thuê xác nhận phương án chuyển cọc.");
    rooms.lockForTenancy(c.roomId);
    var x = queries.renewal(id);
    if (x != null && x.get("tenant_confirmed_at") != null) return view(a, id);
    version(x, revision);
    var next = access.visible((UUID) x.get("successor_id"), a);
    if (!readyForTransferConsent(next))
      throw new ApiFailure(422, "RENEWAL_SIGNATURES_REQUIRED",
          "Hợp đồng kế tiếp cần được hai bên ký trước khi đồng ý phương án chuyển cọc.");
    db.execute(
        "UPDATE contract_renewals SET tenant_confirmed_at=CURRENT_TIMESTAMP,revision=revision+1"
            + " WHERE previous_id=:id",
        "id",
        x.get("previous_id"));
    notice(c, a);
    return view(a, id);
  }

  @Transactional
  public Map<String, Object> applyRenewal(Actor a, UUID id, Long revision, String reference) {
    var c = access.lockOwned(id, a);
    var x = queries.renewal(id);
    if (x != null && x.get("applied_at") != null) {
      var h = inventory.transferHistory(a, id);
      if (h.isEmpty() || !Objects.equals(reference, h.getFirst().get("money_reference")))
        throw ApiFailure.conflict();
      return view(a, id);
    }
    version(x, revision);
    if (!c.id.equals(x.get("previous_id"))
        || x.get("tenant_confirmed_at") == null
        || !c.endDate.equals(((java.sql.Date) x.get("previous_end")).toLocalDate())
        || !LocalDate.now(clock).isAfter(c.endDate)) throw ApiFailure.state();
    var next = access.lockOwned((UUID) x.get("successor_id"), a);
    if (!"CONFIRMED".equals(next.status)
        || next.tenantSignedAt == null
        || next.landlordSignedAt == null
        || !next.startDate.equals(c.endDate.plusDays(1))) throw ApiFailure.state();
    utilities.forInvoice(a, id, c.endDate.withDayOfMonth(1));
    debt.ensureClear(a, id, c.endDate);
    inventory.transferForRenewal(
        a,
        id,
        next.id,
        ((Number) x.get("transfer_amount")).longValue(),
        next.depositAmount,
        reference);
    db.execute(
        "UPDATE contract_renewals SET applied_at=CURRENT_TIMESTAMP,revision=revision+1 WHERE"
            + " previous_id=:id",
        "id",
        id);
    residents.continueForRenewal(a, id, next.id);
    c.status = "TERMINATED";
    repo.save(c);
    notice(c, a);
    notice(next, a);
    return view(a, id);
  }

  @Transactional
  public Map<String, Object> proposeCheckout(
      Actor a, UUID id, LocalDate date, long refund, long deduction, String note, Long revision) {
    var c = access.lockOwned(id, a);
    Inputs.text(note, 4000);
    if (!c.status.equals("ACTIVE")
        || queries.renewal(id) != null
        || date == null
        || date.isBefore(c.startDate)
        || date.isAfter(c.endDate)
        || refund < 0
        || deduction < 0) throw ApiFailure.state();
    var old = queries.checkout(id);
    if (old != null) {
      version(old, revision);
      if (old.get("state").equals("COMPLETED")) throw ApiFailure.state();
    } else if (revision == null || revision != 0) throw ApiFailure.conflict();
    var deposit = inventory.getDepositByContract(a, id);
    long held = deposit == null ? 0 : deposit.amount;
    if (deposit != null && !deposit.status.equals("HELD")
        || refund > held
        || deduction != held - refund) throw ApiFailure.invalid();
    if (c.depositAmount != null && c.depositAmount > 0 && deposit == null) throw ApiFailure.state();
    db.execute(
        "UPDATE contract_checkouts SET state='SUPERSEDED' WHERE contract_id=:id AND state IN"
            + " ('PROPOSED','AGREED','DISPUTED')",
        "id",
        id);
    long rev = old == null ? 0 : ((Number) old.get("revision")).longValue() + 1;
    db.execute(
        "INSERT INTO"
            + " contract_checkouts(id,contract_id,revision,checkout_date,refund_amount,deduction_amount,note)"
            + " VALUES(:id,:c,:r,:date,:refund,:deduct,:note)",
        "id",
        UUID.randomUUID(),
        "c",
        id,
        "r",
        rev,
        "date",
        date,
        "refund",
        refund,
        "deduct",
        deduction,
        "note",
        note);
    notice(c, a);
    return view(a, id);
  }

  @Transactional
  public Map<String, Object> withdrawCheckout(Actor a, UUID id, Long revision) {
    var c = access.lockOwned(id, a);
    var checkout = queries.checkout(id);
    version(checkout, revision);
    if (!c.status.equals("ACTIVE")
        || !Set.of("PROPOSED", "DISPUTED").contains(checkout.get("state")))
      throw new ApiFailure(422, "CHECKOUT_WITHDRAWAL_NOT_ALLOWED",
          "Chỉ rút được biên bản chưa được hai bên đồng ý.");
    db.execute("UPDATE contract_checkouts SET state='SUPERSEDED',revision=revision+1 WHERE id=:id",
        "id", checkout.get("id"));
    notice(c, a);
    return view(a, id);
  }

  @Transactional
  public Map<String, Object> respondCheckout(
      Actor a, UUID id, Long revision, boolean accept, String response) {
    var c = access.visible(id, a);
    if (a.landlord()) throw new ApiFailure(403, "FORBIDDEN", "Người thuê xác nhận biên bản.");
    rooms.lockForTenancy(c.roomId);
    var x = queries.checkout(id);
    version(x, revision);
    String state = accept ? "AGREED" : "DISPUTED";
    if (x.get("state").equals(state)) {
      if (!Objects.equals(response, x.get("tenant_response"))) throw ApiFailure.conflict();
      return view(a, id);
    }
    if (!x.get("state").equals("PROPOSED")) throw ApiFailure.state();
    Inputs.text(response, 1000);
    db.execute(
        "UPDATE contract_checkouts SET state=:s,tenant_response=:response,tenant_confirmed_at=CASE"
            + " WHEN :accept THEN CURRENT_TIMESTAMP ELSE NULL END WHERE id=:id",
        "s",
        state,
        "response",
        response,
        "accept",
        accept,
        "id",
        x.get("id"));
    notice(c, a);
    return view(a, id);
  }

  @Transactional
  public Map<String, Object> finishCheckout(Actor a, UUID id, Long revision, String reference) {
    var c = access.lockOwned(id, a);
    var x = queries.checkout(id);
    version(x, revision);
    if (x.get("state").equals("COMPLETED")) {
      if (!Objects.equals(reference, x.get("money_reference"))) throw ApiFailure.conflict();
      return view(a, id);
    }
    if (!x.get("state").equals("AGREED")) throw ApiFailure.state();
    Inputs.text(reference, 200);
    LocalDate date = ((java.sql.Date) x.get("checkout_date")).toLocalDate();
    if (date.isAfter(LocalDate.now(clock))) throw ApiFailure.state();
    utilities.forInvoice(a, id, date.withDayOfMonth(1));
    debt.ensureClear(a, id, date);
    var d = inventory.getDepositByContract(a, id);
    if (d != null && d.status.equals("HELD"))
      inventory.resolveDeposit(
          a,
          d.id,
          ((Number) x.get("refund_amount")).longValue(),
          ((Number) x.get("deduction_amount")).longValue(),
          ((String) x.get("note")).substring(0, Math.min(1000, ((String) x.get("note")).length())));
    db.execute(
        "UPDATE contract_checkouts SET"
            + " state='COMPLETED',completed_at=CURRENT_TIMESTAMP,money_reference=:ref WHERE id=:id",
        "ref",
        reference,
        "id",
        x.get("id"));
    residents.closeForCheckout(a, id, date);
    contracts.update(a, id, null, date, "TERMINATED");
    notice(c, a);
    return view(a, id);
  }
}
