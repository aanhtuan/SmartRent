package com.smartrent.coordination.application;

import com.smartrent.contract.application.*;
import com.smartrent.identity.application.Actor;
import com.smartrent.maintenance.application.MaintenanceQueries;
import com.smartrent.payment.application.InvoiceService;
import com.smartrent.shared.api.*;
import com.smartrent.shared.application.CommandDigest;
import java.time.*;
import java.util.*;
import java.util.function.IntFunction;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

@Service
@Profile("!foundation-test")
public class WorkInbox {
  private final ContractService contracts;
  private final ContractOperationQueries operations;
  private final MaintenanceQueries maintenance;
  private final InvoiceService invoices;
  private final CaseService cases;
  private final Clock clock;

  public WorkInbox(
      ContractService c,
      ContractOperationQueries o,
      MaintenanceQueries m,
      InvoiceService i,
      CaseService cs,
      Clock cl) {
    contracts = c;
    operations = o;
    maintenance = m;
    invoices = i;
    cases = cs;
    clock = cl;
  }

  public record Item(
      String key,
      String sourceType,
      UUID sourceId,
      String title,
      String nextActor,
      LocalDate dueDate,
      String url) {}

  private <T> List<T> all(IntFunction<PageResponse<T>> query) {
    var result = new ArrayList<T>();
    for (int p = 1; p <= 1000; p++) {
      var b = query.apply(p).items();
      result.addAll(b);
      if (b.size() < 100) return result;
    }
    throw new ApiFailure(422, "INBOX_LIMIT", "Thu hẹp dữ liệu trước khi tải danh sách công việc.");
  }

  private void add(
      List<Item> out,
      String stage,
      String type,
      UUID id,
      String title,
      LocalDate due,
      String role) {
    out.add(
        new Item(
            type + ":" + id + ":" + stage,
            type,
            id,
            title,
            role,
            due,
            "/cases/" + type + "/" + id));
  }

  public List<Item> snapshot(Actor a) {
    var result = new ArrayList<Item>();
    String role = a.landlord() ? "LANDLORD" : "TENANT";
    LocalDate today = LocalDate.now(clock);
    for (var c : all(p -> contracts.list(a, null, null, p, 100))) {
      if (c.status.equals("DRAFT") && a.landlord())
        add(
            result,
            "draft",
            "contract",
            c.id,
            "Hoàn thiện và gửi hợp đồng xác nhận",
            c.startDate,
            role);
      if (c.status.equals("PENDING_CONFIRMATION")
          && (a.landlord() ? c.landlordSignedAt == null : c.tenantSignedAt == null))
        add(
            result,
            "sign",
            "contract",
            c.id,
            "Kiểm tra và ký xác nhận hợp đồng",
            c.startDate,
            role);
      if (c.status.equals("CONFIRMED"))
        add(
            result,
            "handover",
            "contract",
            c.id,
            "Kiểm tra cọc, xác nhận bàn giao và hiệu lực",
            c.startDate,
            role);
      if (Set.of("ACTIVE", "EXPIRED").contains(c.status)
          && !c.endDate.isAfter(today.plusDays(30))
          && operations.renewal(c.id) == null)
        add(
            result,
            "expiry",
            "contract",
            c.id,
            "Thống nhất gia hạn hoặc trả phòng",
            c.endDate,
            role);
      var renewal = operations.renewal(c.id);
      if (renewal != null
          && c.id.equals(renewal.get("previous_id"))
          && renewal.get("applied_at") == null) {
        boolean waitingTenant = renewal.get("tenant_confirmed_at") == null;
        if (waitingTenant != a.landlord())
          add(
              result,
              "renewal",
              "contract",
              c.id,
              waitingTenant
                  ? "Kiểm tra hợp đồng kế tiếp và phương án chuyển cọc"
                  : "Chốt kỳ cũ và đối soát chuyển cọc",
              c.endDate.plusDays(1),
              role);
      }
      var checkout = operations.checkout(c.id);
      if (checkout != null && !Set.of("COMPLETED", "SUPERSEDED").contains(checkout.get("state"))) {
        boolean waitingTenant = checkout.get("state").equals("PROPOSED");
        if (waitingTenant != a.landlord())
          add(
              result,
              "checkout",
              "contract",
              c.id,
              waitingTenant
                  ? "Kiểm tra và phản hồi biên bản trả phòng"
                  : "Đối soát và hoàn tất trả phòng",
              ((java.sql.Date) checkout.get("checkout_date")).toLocalDate(),
              role);
      }
    }
    for (var x : all(p -> invoices.list(a, p, 100))) {
      UUID id = (UUID) x.get("id");
      LocalDate due = ((java.sql.Date) x.get("due_date")).toLocalDate();
      if (a.landlord() && x.get("issue_state").equals("DRAFT"))
        add(result, "issue", "invoice", id, "Kiểm tra và phát hành hóa đơn", due, role);
      if (x.get("issue_state").equals("ISSUED") && ((Number) x.get("outstanding")).longValue() > 0)
        add(
            result,
            "pay",
            "invoice",
            id,
            a.landlord() ? "Theo dõi khoản còn phải thu" : "Thanh toán khoản còn nợ",
            due,
            role);
      if (a.landlord() && ((Number) x.get("refund_due")).longValue() > 0)
        add(result, "refund", "invoice", id, "Hoàn lại khoản đã thu dư", today, role);
      if (a.landlord()
          && ((List<?>) x.get("proofs"))
              .stream().map(proof -> (Map<?, ?>) proof)
              .anyMatch(p -> p.get("state").equals("PENDING")))
        add(result, "proof", "invoice", id, "Kiểm tra bằng chứng thanh toán", today, role);
    }
    for (var m : all(p -> maintenance.list(a, null, null, p, 100, null))) {
      String title = null;
      LocalDate due = today;
      if (a.landlord() && m.status.equals("PENDING"))
        title = "Tiếp nhận yêu cầu sửa chữa / phản ánh";
      if (a.landlord() && m.status.equals("PROCESSING")) title = "Cập nhật lịch và kết quả xử lý";
      if (m.status.equals("AWAITING_CONFIRMATION")) {
        if (!a.landlord()) title = "Xác nhận kết quả hoặc yêu cầu xử lý tiếp";
        else if (maintenance.awaitingSince(m).plusSeconds(172800).isBefore(clock.instant()))
          title = "Theo dõi kết quả chưa được xác nhận sau 48 giờ";
      }
      if (title != null) add(result, "handle", "maintenance_request", m.id, title, due, role);
    }
    for (var t : cases.upcoming(a)) {
      Object at = t.get("starts_at");
      Instant instant =
          at instanceof Instant i
              ? i
              : at instanceof OffsetDateTime o
                  ? o.toInstant()
                  : ((java.sql.Timestamp) at).toInstant();
      add(
          result,
          "appointment:" + t.get("id"),
          (String) t.get("source_type"),
          (UUID) t.get("source_id"),
          t.get("state").equals("PENDING")
              ? "Phản hồi lịch hẹn được đề xuất"
              : "Lịch hẹn đã thống nhất sắp tới",
          instant.atZone(clock.getZone()).toLocalDate(),
          role);
    }
    for (var t : cases.pending(a))
      add(
          result,
          "exchange",
          (String) t.get("source_type"),
          (UUID) t.get("source_id"),
          "Có trao đổi hoặc lịch hẹn cần xem",
          today,
          role);
    result.sort(Comparator.comparing(Item::dueDate).thenComparing(Item::key));
    return List.copyOf(result);
  }

  public Map<String,Object> list(Actor a, int page, int size) {
    int offset = PageResponse.offset(page, size);
    var result = snapshot(a);
    int from = Math.min(offset, result.size()), to = Math.min(from + size, result.size());
    return Map.of("items",result.subList(from,to),"page",page,"page_size",size,"total",result.size(),
        "source_version",CommandDigest.of(result.toString()));
  }
}
