package com.smartrent.utility.application;

import com.smartrent.contract.application.ContractAccess;
import com.smartrent.identity.application.Actor;
import com.smartrent.shared.api.ApiFailure;
import com.smartrent.utility.domain.UtilityRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Public utility use case: invoices consume immutable, authorized rate snapshots. */
@Service
@Profile("!foundation-test")
public class UtilityBillingQueries {
  private final UtilityRepository readings;
  private final ContractAccess contracts;
  public UtilityBillingQueries(UtilityRepository readings, ContractAccess contracts) {
    this.readings = readings;
    this.contracts = contracts;
  }
  public record Snapshot(UUID readingId, BigDecimal electricityQuantity, BigDecimal electricityRate,
      BigDecimal electricityAmount, BigDecimal waterQuantity, BigDecimal waterRate,
      BigDecimal waterAmount, BigDecimal internetFee, BigDecimal garbageFee, BigDecimal otherFees) {}

  @Transactional(readOnly = true)
  public Snapshot forInvoice(Actor actor, UUID contract, LocalDate period) {
    actor.requireLandlord();
    contracts.visible(contract, actor);
    if (period == null || period.getDayOfMonth() != 1) throw ApiFailure.invalid();
    var r = readings.findReadingByContractAndPeriod(contract, period);
    if (r == null) throw new ApiFailure(422, "METER_READING_REQUIRED", "Save meter readings for this period before creating an invoice.");
    return new Snapshot(r.id, r.newElectricityKwh.subtract(r.oldElectricityKwh), r.electricityRate,
        r.electricityAmount, r.newWaterM3.subtract(r.oldWaterM3), r.waterRate, r.waterAmount,
        r.internetFee, r.garbageFee, r.otherFees);
  }
}
