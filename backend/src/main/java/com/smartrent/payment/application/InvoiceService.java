package com.smartrent.payment.application;

import com.smartrent.contract.application.ContractAccess;
import com.smartrent.identity.application.Actor;
import com.smartrent.payment.persistence.InvoiceStore;
import com.smartrent.shared.api.*;
import com.smartrent.shared.application.BusinessNotice;
import com.smartrent.tenant.application.TenantAccess;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.*;
import java.util.*;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Profile("!foundation-test")
public class InvoiceService {
  public record Item(
      String category,
      String description,
      Long amount,
      java.math.BigDecimal quantity,
      java.math.BigDecimal unitRate) {}

  public record Allocation(UUID itemId, Long amount) {}

  public record Receipt(
      UUID submissionKey,
      Long amount,
      LocalDate receivedDate,
      String method,
      String reference,
      List<Allocation> allocations) {}

  private final com.smartrent.utility.application.UtilityBillingQueries utilities;
  private final InvoiceStore db;
  private final ContractAccess contracts;
  private final TenantAccess tenants;
  private final Clock clock;
  private final com.smartrent.contract.application.ContractOperationQueries operations;
  private final ApplicationEventPublisher events;

  public InvoiceService(
      InvoiceStore db,
      com.smartrent.utility.application.UtilityBillingQueries utilities,
      ContractAccess contracts,
      TenantAccess tenants,
      Clock clock,
      ApplicationEventPublisher events,
      com.smartrent.contract.application.ContractOperationQueries operations) {
    this.operations = operations;
    this.db = db;
    this.utilities = utilities;
    this.contracts = contracts;
    this.tenants = tenants;
    this.clock = clock;
    this.events = events;
  }

  private long n(Object v) {
    return ((Number) v).longValue();
  }

  private String text(String v, int max) {
    if (v == null || v.isBlank() || v.length() > max) throw ApiFailure.invalid();
    return v.strip();
  }

  private Map<String, Object> invoice(UUID id, Actor a, boolean lock) {
    var rows =
        db.rows(
            "SELECT i.*,r.room_code,p.name AS property_name FROM invoices i JOIN contracts c ON"
                + " c.id=i.contract_id JOIN rooms r ON r.id=c.room_id JOIN properties p ON"
                + " p.id=r.property_id WHERE i.id=:id",
            "id",
            id);
    if (rows.isEmpty()) throw ApiFailure.missing();
    UUID c = (UUID) rows.getFirst().get("contract_id");
    if (lock) contracts.lockOwned(c, a);
    else {
      contracts.visible(c, a);
      if (!a.landlord() && "DRAFT".equals(rows.getFirst().get("issue_state")))
        throw ApiFailure.missing();
    }
    return lock
        ? db.rows("SELECT * FROM invoices WHERE id=:id FOR UPDATE", "id", id).getFirst()
        : rows.getFirst();
  }

  private void financialOpen(Map<String, Object> invoice) {
    var c = contracts.internal((UUID) invoice.get("contract_id"));
    if (Set.of("TERMINATED", "CANCELLED").contains(c.status))
      throw new ApiFailure(
          422, "CONTRACT_SETTLED", "Hợp đồng đã quyết toán; không tạo thêm biến động tài chính.");
  }

  private void revision(Map<String, Object> i, Long rev) {
    if (rev == null || rev != n(i.get("revision"))) throw ApiFailure.conflict();
  }

  private void notice(UUID contract, UUID invoice) {
    var c = contracts.internal(contract);
    events.publishEvent(
        new BusinessNotice(tenants.user(c.tenantProfileId), "PAYMENT_UPDATED", "invoice", invoice));
  }

  @Transactional(readOnly = true)
  public Map<String, Object> report(Actor a, LocalDate month) {
    a.requireLandlord();
    if (month == null || month.getDayOfMonth() != 1) throw ApiFailure.invalid();
    var cash =
        db.rows(
            "SELECT COALESCE(sum(x.amount),0) AS received FROM invoice_receipts x JOIN invoices i"
                + " ON i.id=x.invoice_id JOIN contracts c ON c.id=i.contract_id JOIN rooms r ON"
                + " r.id=c.room_id JOIN properties p ON p.id=r.property_id WHERE"
                + " p.owner_user_id=:actor AND x.reversed_at IS NULL AND x.received_date>=:start"
                + " AND x.received_date<:end",
            "actor",
            a.id(),
            "start",
            month,
            "end",
            month.plusMonths(1));
    var debt =
        db.rows(
            "SELECT x.category,sum(GREATEST(x.amount-x.paid,0)) AS outstanding FROM"
                + " invoice_item_balances x JOIN invoices i ON i.id=x.invoice_id JOIN contracts c"
                + " ON c.id=i.contract_id JOIN rooms r ON r.id=c.room_id JOIN properties p ON"
                + " p.id=r.property_id WHERE p.owner_user_id=:actor AND i.issue_state='ISSUED'"
                + " GROUP BY x.category ORDER BY x.category",
            "actor",
            a.id());
    long refunded =
        ((Number)
                db.rows(
                        "SELECT COALESCE(sum(f.amount),0) AS amount FROM invoice_refunds f JOIN"
                            + " invoices i ON i.id=f.invoice_id JOIN contracts c ON"
                            + " c.id=i.contract_id JOIN rooms r ON r.id=c.room_id JOIN properties p"
                            + " ON p.id=r.property_id WHERE p.owner_user_id=:a AND"
                            + " f.refunded_date>=:s AND f.refunded_date<:e",
                        "a",
                        a.id(),
                        "s",
                        month,
                        "e",
                        month.plusMonths(1))
                    .getFirst()
                    .get("amount"))
            .longValue();
    return Map.of(
        "month",
        month,
        "received",
        n(cash.getFirst().get("received")) - refunded,
        "debt_by_category",
        debt,
        "legacy_note",
        "Legacy total-only invoices are reported separately; their received dates and fee"
            + " breakdowns are unknown.");
  }

  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> list(Actor a, int page, int size) {
    return list(a, page, size, null, null, null);
  }

  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> list(
      Actor a, int page, int size, LocalDate period, String state, String category) {
    int offset = PageResponse.offset(page, size);
    if (period != null && period.getDayOfMonth() != 1) throw ApiFailure.invalid();
    if (state != null && !Set.of("DRAFT", "ISSUED", "VOID", "OUTSTANDING", "PAID").contains(state))
      throw ApiFailure.invalid();
    if (category != null
        && !Set.of(
                "RENT",
                "ELECTRICITY",
                "WATER",
                "INTERNET",
                "PARKING",
                "GARBAGE",
                "OTHER",
                "ADJUSTMENT")
            .contains(category)) throw ApiFailure.invalid();
    String debt =
        "EXISTS (SELECT 1 FROM invoice_item_balances x WHERE x.invoice_id=i.id AND x.amount>x.paid";
    String sql =
        "SELECT i.id FROM invoices i JOIN contracts c ON c.id=i.contract_id JOIN rooms r ON"
            + " r.id=c.room_id JOIN properties p ON p.id=r.property_id JOIN tenant_profiles t ON"
            + " t.id=c.tenant_profile_id WHERE ((:landlord AND p.owner_user_id=:actor) OR (NOT"
            + " :landlord AND t.user_id=:actor AND i.issue_state<>'DRAFT'))";
    var args =
        new ArrayList<Object>(
            List.of("landlord", a.landlord(), "actor", a.id(), "limit", size, "offset", offset));
    if (period != null) {
      sql += " AND i.billing_period=:period";
      args.add("period");
      args.add(period);
    }
    if (state != null) {
      if (state.equals("OUTSTANDING")) sql += " AND i.issue_state='ISSUED' AND " + debt + ")";
      else if (state.equals("PAID")) sql += " AND i.issue_state='ISSUED' AND NOT " + debt + ")";
      else {
        sql += " AND i.issue_state=:state";
        args.add("state");
        args.add(state);
      }
    }
    if (category != null) {
      sql += " AND i.issue_state='ISSUED' AND " + debt + " AND x.category=:category)";
      args.add("category");
      args.add(category);
    }
    sql += " ORDER BY i.created_at DESC,i.id LIMIT :limit OFFSET :offset";
    var rows = db.rows(sql, args.toArray());
    return new PageResponse<>(
        rows.stream().map(r -> view((UUID) r.get("id"), a)).toList(), page, size);
  }

  @Transactional(readOnly = true)
  public Map<String, Object> view(UUID id, Actor a) {
    var i = new LinkedHashMap<>(invoice(id, a, false));
    var items =
        db.rows(
            "SELECT * FROM invoice_item_balances WHERE invoice_id=:id ORDER BY category,id",
            "id",
            id);
    long total = 0, paid = 0, outstanding = 0, refundDue = 0;
    for (var item : items) {
      total += n(item.get("amount"));
      paid += n(item.get("paid"));
      long owed = Math.max(0, n(item.get("amount")) - n(item.get("paid"))),
          refund = Math.max(0, n(item.get("paid")) - n(item.get("amount")));
      outstanding += owed;
      refundDue += refund;
      item.put("outstanding", owed);
      item.put("refund_due", refund);
    }
    i.put("items", items);
    i.put("total", total);
    i.put("paid", paid);
    i.put("outstanding", outstanding);
    i.put("refund_due", refundDue);
    i.put("payment_state", outstanding == 0 ? "PAID" : paid == 0 ? "UNPAID" : "PARTIAL");
    i.put(
        "adjustments",
        db.rows(
            "SELECT id,item_id,delta,reason,created_at FROM invoice_adjustments WHERE"
                + " invoice_id=:id ORDER BY created_at,id",
            "id",
            id));
    i.put(
        "refunds",
        db.rows(
            "SELECT id,item_id,amount,refunded_date,reference,created_at FROM invoice_refunds WHERE"
                + " invoice_id=:id ORDER BY created_at,id",
            "id",
            id));
    var due = (java.sql.Date) i.get("due_date");
    i.put(
        "overdue",
        "ISSUED".equals(i.get("issue_state"))
            && outstanding > 0
            && due.toLocalDate().isBefore(LocalDate.now(clock)));
    i.put(
        "receipts",
        db.rows(
            "SELECT"
                + " id,amount,received_date,method,reference,confirmed_at,reversed_at,reversal_reason"
                + " FROM invoice_receipts WHERE invoice_id=:id ORDER BY confirmed_at,id",
            "id",
            id));
    i.put(
        "proofs",
        db.rows(
            "SELECT id,note,state,response,created_at FROM invoice_proofs WHERE invoice_id=:id"
                + " ORDER BY created_at,id",
            "id",
            id));
    return i;
  }

  @Transactional
  public Map<String, Object> createFromReading(
      Actor actor, UUID contract, LocalDate period, LocalDate due, String reason) {
    actor.requireLandlord();
    if (contract == null) throw ApiFailure.invalid();
    var c = contracts.lockOwned(contract, actor);
    if (c.monthlyRent == null || c.monthlyRent < 0)
      throw new ApiFailure(422, "RENT_REQUIRED", "Set the agreed contract rent before invoicing.");
    var r = utilities.forInvoice(actor, contract, period);
    var items = new ArrayList<Item>();
    var rent = RentProration.quote(c.monthlyRent, period, c.startDate, operations.billingEnd(c));
    if (rent.amount() > 0)
      items.add(
          new Item(
              "RENT",
              "Tiền phòng "
                  + rent.from()
                  + " – "
                  + rent.through()
                  + " ("
                  + rent.days()
                  + "/"
                  + rent.monthDays()
                  + " ngày)",
              rent.amount(),
              null,
              null));
    if (reason == null || reason.isBlank())
      reason = "Tiền thuê tính theo ngày thực tế, gồm ngày nhận và trả; HALF_UP đến đồng.";
    addSnapshotItem(
        items,
        "ELECTRICITY",
        "Tiền điện",
        r.electricityAmount(),
        r.electricityQuantity(),
        r.electricityRate());
    addSnapshotItem(items, "WATER", "Tiền nước", r.waterAmount(), r.waterQuantity(), r.waterRate());
    addSnapshotItem(items, "INTERNET", "Internet", r.internetFee(), null, null);
    addSnapshotItem(items, "GARBAGE", "Phí vệ sinh", r.garbageFee(), null, null);
    addSnapshotItem(items, "OTHER", "Phí dịch vụ khác", r.otherFees(), null, null);
    return create(actor, contract, period, due, items, reason);
  }

  @Transactional(readOnly = true)
  public RentProration.Quote rentQuote(Actor a, UUID contract, LocalDate period) {
    var c = contracts.visible(contract, a);
    if (c.monthlyRent == null) throw ApiFailure.state();
    return RentProration.quote(c.monthlyRent, period, c.startDate, operations.billingEnd(c));
  }

  private void addSnapshotItem(
      List<Item> items,
      String category,
      String description,
      java.math.BigDecimal amount,
      java.math.BigDecimal quantity,
      java.math.BigDecimal rate) {
    if (amount == null) throw ApiFailure.state();
    long rounded;
    try {
      rounded = amount.setScale(0, java.math.RoundingMode.HALF_UP).longValueExact();
    } catch (ArithmeticException ex) {
      throw ApiFailure.invalid();
    }
    if (rounded < 0) throw ApiFailure.invalid();
    if (rounded > 0) items.add(new Item(category, description, rounded, quantity, rate));
  }

  @Transactional
  public Map<String, Object> create(
      Actor a, UUID contract, LocalDate period, LocalDate due, List<Item> items, String reason) {
    a.requireLandlord();
    if (contract == null
        || period == null
        || due == null
        || period.getDayOfMonth() != 1
        || due.isBefore(period)
        || items == null
        || items.isEmpty()
        || items.size() > 30) throw ApiFailure.invalid();
    var c = contracts.lockOwned(contract, a);
    if (Set.of("TERMINATED", "CANCELLED").contains(c.status)) throw ApiFailure.state();
    if (period.isAfter(c.endDate) || period.plusMonths(1).minusDays(1).isBefore(c.startDate))
      throw ApiFailure.state();
    if (!db.rows(
            "SELECT id FROM payments WHERE contract_id=:c AND billing_period=:p",
            "c",
            contract,
            "p",
            period)
        .isEmpty()) throw ApiFailure.conflict();
    if (items.stream().filter(x -> x != null && "RENT".equals(x.category())).count() > 1)
      throw ApiFailure.invalid();
    long total = 0;
    for (var x : items) {
      if (x == null
          || !Set.of(
                  "RENT",
                  "ELECTRICITY",
                  "WATER",
                  "INTERNET",
                  "PARKING",
                  "GARBAGE",
                  "OTHER",
                  "ADJUSTMENT")
              .contains(x.category())
          || x.amount() == null
          || x.amount() <= 0
          || x.amount() > 9999999999L) throw ApiFailure.invalid();
      text(x.description(), 300);
      if ("RENT".equals(x.category())
          && c.monthlyRent != null
          && x.amount()
              != RentProration.quote(c.monthlyRent, period, c.startDate, operations.billingEnd(c))
                  .amount())
        throw new ApiFailure(
            422,
            "RENT_PRORATION_MISMATCH",
            "Tiền phòng phải khớp số ngày thuê thực tế; dùng điều chỉnh có lịch sử nếu cần sửa"
                + " sai.");
      total = Math.addExact(total, x.amount());
      if (x.quantity() != null && x.quantity().signum() < 0
          || x.unitRate() != null && x.unitRate().signum() < 0) throw ApiFailure.invalid();
      if ("ADJUSTMENT".equals(x.category())) text(reason, 1000);
    }
    if (total > 9999999999L) throw ApiFailure.invalid();
    boolean partial =
        (period.equals(c.startDate.withDayOfMonth(1)) && c.startDate.getDayOfMonth() != 1)
            || (period.equals(c.endDate.withDayOfMonth(1))
                && c.endDate.getDayOfMonth() != c.endDate.lengthOfMonth());
    if (partial && (reason == null || reason.isBlank()))
      reason = "Tiền phòng tính theo ngày thực tế gồm ngày nhận và trả, làm tròn HALF_UP.";
    UUID id = UUID.randomUUID();
    db.execute(
        "INSERT INTO invoices(id,contract_id,billing_period,due_date,adjustment_reason)"
            + " VALUES(:id,:c,:p,:d,:reason)",
        "id",
        id,
        "c",
        contract,
        "p",
        period,
        "d",
        due,
        "reason",
        reason);
    for (var x : items)
      db.execute(
          "INSERT INTO invoice_items(id,invoice_id,category,description,amount,quantity,unit_rate)"
              + " VALUES(:id,:i,:c,:d,:a,:q,:u)",
          "id",
          UUID.randomUUID(),
          "i",
          id,
          "c",
          x.category(),
          "d",
          x.description().strip(),
          "a",
          x.amount(),
          "q",
          x.quantity(),
          "u",
          x.unitRate());
    return view(id, a);
  }

  @Transactional
  public Map<String, Object> issue(Actor a, UUID id, Long rev) {
    var i = invoice(id, a, true);
    revision(i, rev);
    if (!"DRAFT".equals(i.get("issue_state"))) throw ApiFailure.state();
    financialOpen(i);
    db.execute(
        "UPDATE invoices SET issue_state='ISSUED',issued_at=CURRENT_TIMESTAMP,revision=revision+1"
            + " WHERE id=:id",
        "id",
        id);
    notice((UUID) i.get("contract_id"), id);
    events.publishEvent(new com.smartrent.shared.application.InvoiceIssued(a, (UUID)i.get("contract_id"), id, ((java.sql.Date)i.get("billing_period")).toLocalDate()));
    return view(id, a);
  }

  private String digest(Receipt b) {
    try {
      var canonical =
          b.amount()
              + "|"
              + b.receivedDate()
              + "|"
              + b.method()
              + "|"
              + b.reference()
              + "|"
              + b.allocations().stream().sorted(Comparator.comparing(Allocation::itemId)).toList();
      return HexFormat.of()
          .formatHex(
              MessageDigest.getInstance("SHA-256")
                  .digest(canonical.getBytes(StandardCharsets.UTF_8)));
    } catch (java.security.NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  @Transactional
  public Map<String, Object> receive(Actor a, UUID id, Receipt b) {
    var i = invoice(id, a, true);
    if (b == null
        || b.submissionKey() == null
        || b.amount() == null
        || b.amount() <= 0
        || b.amount() > 9999999999L
        || b.receivedDate() == null
        || b.receivedDate().isAfter(LocalDate.now(clock))
        || b.allocations() == null
        || b.allocations().isEmpty()
        || b.allocations().size() > 30
        || !Set.of("CASH", "BANK_TRANSFER").contains(b.method() == null ? "" : b.method()))
      throw ApiFailure.invalid();
    text(b.reference(), 200);
    if (b.allocations().stream()
        .anyMatch(
            x ->
                x == null
                    || x.itemId() == null
                    || x.amount() == null
                    || x.amount() <= 0
                    || x.amount() > 9999999999L)) throw ApiFailure.invalid();
    var hash = digest(b);
    var existing =
        db.rows(
            "SELECT request_digest FROM invoice_receipts WHERE invoice_id=:id AND"
                + " submission_key=:key",
            "id",
            id,
            "key",
            b.submissionKey());
    if (!existing.isEmpty()) {
      if (!hash.equals(existing.getFirst().get("request_digest"))) throw ApiFailure.conflict();
      return view(id, a);
    }
    if (!"ISSUED".equals(i.get("issue_state"))) throw ApiFailure.state();
    financialOpen(i);
    var details = view(id, a);
    var items = (List<?>) details.get("items");
    Map<UUID, Long> debt = new HashMap<>();
    for (var item : items) {
      var x = (Map<?, ?>) item;
      debt.put((UUID) x.get("id"), n(x.get("outstanding")));
    }
    Set<UUID> seen = new HashSet<>();
    long sum = 0;
    for (var x : b.allocations()) {
      if (!seen.add(x.itemId())
          || !debt.containsKey(x.itemId())
          || x.amount() > debt.get(x.itemId())) throw ApiFailure.invalid();
      sum = Math.addExact(sum, x.amount());
    }
    if (sum != b.amount()) throw ApiFailure.invalid();
    UUID receipt = UUID.randomUUID();
    db.execute(
        "INSERT INTO"
            + " invoice_receipts(id,invoice_id,submission_key,request_digest,amount,received_date,method,reference,confirmed_by)"
            + " VALUES(:r,:i,:key,:hash,:amount,:date,:method,:ref,:actor)",
        "r",
        receipt,
        "i",
        id,
        "key",
        b.submissionKey(),
        "hash",
        hash,
        "amount",
        b.amount(),
        "date",
        b.receivedDate(),
        "method",
        b.method(),
        "ref",
        b.reference(),
        "actor",
        a.id());
    for (var x : b.allocations())
      db.execute(
          "INSERT INTO receipt_allocations(receipt_id,item_id,amount) VALUES(:r,:i,:a)",
          "r",
          receipt,
          "i",
          x.itemId(),
          "a",
          x.amount());
    db.execute("UPDATE invoices SET revision=revision+1 WHERE id=:id", "id", id);
    notice((UUID) i.get("contract_id"), id);
    return view(id, a);
  }

  @Transactional
  public Map<String, Object> reverse(Actor a, UUID id, UUID receipt, String reason, Long rev) {
    var i = invoice(id, a, true);
    revision(i, rev);
    financialOpen(i);
    if (!db.rows("SELECT id FROM invoice_refunds WHERE invoice_id=:id LIMIT 1", "id", id).isEmpty())
      throw new ApiFailure(
          422,
          "REFUND_HISTORY_EXISTS",
          "Không đảo phiếu sau khi đã hoàn tiền; cần đối soát riêng.");
    reason = text(reason, 1000);
    var rows =
        db.rows(
            "SELECT id FROM invoice_receipts WHERE id=:r AND invoice_id=:i AND reversed_at IS NULL",
            "r",
            receipt,
            "i",
            id);
    if (rows.isEmpty()) throw ApiFailure.state();
    db.execute(
        "UPDATE invoice_receipts SET reversed_at=CURRENT_TIMESTAMP,reversal_reason=:reason WHERE"
            + " id=:r",
        "reason",
        reason,
        "r",
        receipt);
    db.execute("UPDATE invoices SET revision=revision+1 WHERE id=:id", "id", id);
    notice((UUID) i.get("contract_id"), id);
    return view(id, a);
  }

  @Transactional
  public Map<String, Object> adjust(
      Actor a, UUID id, UUID item, UUID key, long delta, String reason, Long rev) {
    var i = invoice(id, a, true);
    text(reason, 1000);
    if (key == null || item == null || delta == 0 || delta < -9999999999L || delta > 9999999999L)
      throw ApiFailure.invalid();
    var old =
        db.rows(
            "SELECT item_id,delta,reason FROM invoice_adjustments WHERE invoice_id=:id AND"
                + " submission_key=:key",
            "id",
            id,
            "key",
            key);
    if (!old.isEmpty()) {
      var x = old.getFirst();
      if (!item.equals(x.get("item_id"))
          || n(x.get("delta")) != delta
          || !reason.equals(x.get("reason"))) throw ApiFailure.conflict();
      return view(id, a);
    }
    revision(i, rev);
    financialOpen(i);
    if (!i.get("issue_state").equals("ISSUED")) throw ApiFailure.state();
    var rows =
        db.rows(
            "SELECT amount FROM invoice_item_balances WHERE id=:item AND invoice_id=:id",
            "item",
            item,
            "id",
            id);
    if (rows.isEmpty()) throw ApiFailure.missing();
    long amount = n(rows.getFirst().get("amount")) + delta;
    if (amount < 0 || amount > 9999999999L) throw ApiFailure.invalid();
    db.execute(
        "INSERT INTO"
            + " invoice_adjustments(id,invoice_id,item_id,submission_key,delta,reason,recorded_by)"
            + " VALUES(:id,:i,:item,:key,:delta,:reason,:a)",
        "id",
        UUID.randomUUID(),
        "i",
        id,
        "item",
        item,
        "key",
        key,
        "delta",
        delta,
        "reason",
        reason,
        "a",
        a.id());
    db.execute("UPDATE invoices SET revision=revision+1 WHERE id=:id", "id", id);
    notice((UUID) i.get("contract_id"), id);
    return view(id, a);
  }

  @Transactional
  public Map<String, Object> refund(
      Actor a,
      UUID id,
      UUID item,
      UUID key,
      long amount,
      LocalDate date,
      String reference,
      Long rev) {
    var i = invoice(id, a, true);
    text(reference, 200);
    if (item == null
        || key == null
        || amount <= 0
        || date == null
        || date.isAfter(LocalDate.now(clock))) throw ApiFailure.invalid();
    var old =
        db.rows(
            "SELECT item_id,amount,refunded_date,reference FROM invoice_refunds WHERE"
                + " invoice_id=:id AND submission_key=:key",
            "id",
            id,
            "key",
            key);
    if (!old.isEmpty()) {
      var x = old.getFirst();
      if (!item.equals(x.get("item_id"))
          || n(x.get("amount")) != amount
          || !date.equals(((java.sql.Date) x.get("refunded_date")).toLocalDate())
          || !reference.equals(x.get("reference"))) throw ApiFailure.conflict();
      return view(id, a);
    }
    revision(i, rev);
    financialOpen(i);
    if (!i.get("issue_state").equals("ISSUED")) throw ApiFailure.state();
    var rows =
        db.rows(
            "SELECT GREATEST(paid-amount,0) AS refundable FROM invoice_item_balances WHERE id=:item"
                + " AND invoice_id=:id",
            "item",
            item,
            "id",
            id);
    if (rows.isEmpty()) throw ApiFailure.missing();
    if (amount > n(rows.getFirst().get("refundable"))) throw ApiFailure.invalid();
    db.execute(
        "INSERT INTO"
            + " invoice_refunds(id,invoice_id,item_id,submission_key,amount,refunded_date,reference,recorded_by)"
            + " VALUES(:id,:i,:item,:key,:amount,:date,:ref,:a)",
        "id",
        UUID.randomUUID(),
        "i",
        id,
        "item",
        item,
        "key",
        key,
        "amount",
        amount,
        "date",
        date,
        "ref",
        reference,
        "a",
        a.id());
    db.execute("UPDATE invoices SET revision=revision+1 WHERE id=:id", "id", id);
    notice((UUID) i.get("contract_id"), id);
    return view(id, a);
  }

  @Transactional
  public Map<String, Object> proof(Actor a, UUID id, UUID key, String note) {
    var i = invoice(id, a, false);
    if (a.landlord() || key == null) throw ApiFailure.invalid();
    note = text(note, 1000);
    db.rows("SELECT id FROM invoices WHERE id=:id FOR UPDATE", "id", id);
    if (!"ISSUED".equals(i.get("issue_state"))) throw ApiFailure.state();
    var old =
        db.rows(
            "SELECT note FROM invoice_proofs WHERE invoice_id=:id AND submission_key=:key",
            "id",
            id,
            "key",
            key);
    if (!old.isEmpty()) {
      if (!note.equals(old.getFirst().get("note"))) throw ApiFailure.conflict();
      return view(id, a);
    }
    db.execute(
        "INSERT INTO invoice_proofs(id,invoice_id,submitted_by,submission_key,note)"
            + " VALUES(:id,:i,:actor,:key,:note)",
        "id",
        UUID.randomUUID(),
        "i",
        id,
        "actor",
        a.id(),
        "key",
        key,
        "note",
        note);
    events.publishEvent(
        new BusinessNotice(
            contracts.owner((UUID) i.get("contract_id")), "PAYMENT_UPDATED", "invoice", id));
    return view(id, a);
  }

  @Transactional
  public Map<String, Object> review(Actor a, UUID id, UUID proof, String state, String response) {
    var i = invoice(id, a, true);
    if (!Set.of("REVIEWED", "REJECTED").contains(state == null ? "" : state))
      throw ApiFailure.invalid();
    text(response, 1000);
    var rows =
        db.rows(
            "SELECT id FROM invoice_proofs WHERE id=:p AND invoice_id=:i AND state='PENDING' FOR"
                + " UPDATE",
            "p",
            proof,
            "i",
            id);
    if (rows.isEmpty()) throw ApiFailure.state();
    db.execute(
        "UPDATE invoice_proofs SET state=:state,response=:response WHERE id=:p",
        "state",
        state,
        "response",
        response,
        "p",
        proof);
    notice((UUID) i.get("contract_id"), id);
    return view(id, a);
  }
}
