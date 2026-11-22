package com.smartrent.contract.application;

import com.smartrent.contract.domain.Contract;
import com.smartrent.contract.persistence.ContractOperationStore;
import com.smartrent.shared.api.ApiFailure;
import java.time.*;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Profile("!foundation-test")
public class ContractOperationQueries {
  private final ContractOperationStore db;

  public ContractOperationQueries(ContractOperationStore d) {
    db = d;
  }

  @Transactional(readOnly = true)
  public Map<String, Object> checkout(UUID id) {
    var r =
        db.rows(
            "SELECT * FROM contract_checkouts WHERE contract_id=:id ORDER BY revision DESC LIMIT 1",
            "id",
            id);
    return r.isEmpty() ? null : r.getFirst();
  }

  @Transactional(readOnly = true)
  public Map<String, Object> renewal(UUID id) {
    var r =
        db.rows(
            "SELECT * FROM contract_renewals WHERE previous_id=:id OR successor_id=:id", "id", id);
    return r.isEmpty() ? null : r.getFirst();
  }

  @Transactional(readOnly = true)
  public LocalDate billingEnd(Contract c) {
    var x = checkout(c.id);
    if (x != null && Set.of("AGREED", "COMPLETED").contains(x.get("state")))
      return ((java.sql.Date) x.get("checkout_date")).toLocalDate();
    return c.endDate;
  }

  @Transactional(readOnly = true)
  public void ensureDepositResolution(UUID contract, long refund, long deduction) {
    var x = checkout(contract);
    if (x == null
        || !x.get("state").equals("AGREED")
        || ((Number) x.get("refund_amount")).longValue() != refund
        || ((Number) x.get("deduction_amount")).longValue() != deduction)
      throw new ApiFailure(
          422,
          "CHECKOUT_CONFIRMATION_REQUIRED",
          "Hai bên cần xác nhận đúng phương án tiền cọc trước khi quyết toán.");
  }

  @Transactional(readOnly = true)
  public void ensureEnded(Contract c) {
    var r = renewal(c.id);
    if (r != null && c.id.equals(r.get("previous_id")) && r.get("applied_at") != null) return;
    var x = checkout(c.id);
    if (x == null || !"COMPLETED".equals(x.get("state")))
      throw new ApiFailure(
          422, "CHECKOUT_CONFIRMATION_REQUIRED", "Hai bên cần xác nhận biên bản trả phòng.");
  }
}
