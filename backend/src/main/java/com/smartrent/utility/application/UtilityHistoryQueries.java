package com.smartrent.utility.application;

import com.smartrent.contract.application.ContractAccess;
import com.smartrent.identity.application.Actor;
import com.smartrent.utility.domain.UtilityRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service @Profile("!foundation-test")
public class UtilityHistoryQueries {
  public record Reading(LocalDate billingPeriod, LocalDate recordedDate,
      BigDecimal oldElectricity, BigDecimal newElectricity, BigDecimal oldWater, BigDecimal newWater,
      BigDecimal electricityRate, BigDecimal waterRate) {}
  private final UtilityRepository repo;
  private final ContractAccess contracts;
  public UtilityHistoryQueries(UtilityRepository repo, ContractAccess contracts) {
    this.repo=repo;this.contracts=contracts;
  }
  @Transactional(readOnly=true)
  public List<Reading> between(Actor actor,UUID contract,LocalDate from,LocalDate through) {
    contracts.visible(contract,actor);
    return repo.findReadingsBetween(contract,from,through).stream().map(r->new Reading(
        r.billingPeriod,r.recordedDate,r.oldElectricityKwh,r.newElectricityKwh,r.oldWaterM3,
        r.newWaterM3,r.electricityRate,r.waterRate)).toList();
  }
}
