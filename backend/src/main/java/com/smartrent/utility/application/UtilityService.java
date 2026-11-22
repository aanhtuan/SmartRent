package com.smartrent.utility.application;

import com.smartrent.contract.application.ContractAccess;
import com.smartrent.identity.application.Actor;
import com.smartrent.property.application.PropertyAccess;
import com.smartrent.room.application.RoomAccess;
import com.smartrent.shared.api.ApiFailure;
import com.smartrent.utility.domain.*;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Profile("!foundation-test")
public class UtilityService {
  private final UtilityRepository repo;
  private final PropertyAccess properties;
  private final RoomAccess rooms;
  private final ContractAccess contracts;

  public UtilityService(
      UtilityRepository repo,
      PropertyAccess properties,
      RoomAccess rooms,
      ContractAccess contracts) {
    this.repo = repo;
    this.properties = properties;
    this.rooms = rooms;
    this.contracts = contracts;
  }

  @Transactional(readOnly = true)
  public ServiceTariff getTariff(UUID propertyId, Actor actor) {
    actor.requireLandlord();
    properties.owned(propertyId, actor);
    var t = repo.findTariffByProperty(propertyId);
    if (t == null) {
      t = new ServiceTariff();
      t.propertyId = propertyId;
      t.electricityRate = BigDecimal.ZERO;
      t.waterRate = BigDecimal.ZERO;
      t.internetFee = BigDecimal.ZERO;
      t.garbageFee = BigDecimal.ZERO;
      t.otherFees = BigDecimal.ZERO;
    }
    return t;
  }

  @Transactional
  public ServiceTariff updateTariff(
      UUID propertyId,
      BigDecimal elecRate,
      BigDecimal waterRate,
      BigDecimal internetFee,
      BigDecimal garbageFee,
      BigDecimal otherFees,
      Actor actor) {
    properties.owned(propertyId, actor);

    if (elecRate == null
        || elecRate.compareTo(BigDecimal.ZERO) < 0
        || waterRate == null
        || waterRate.compareTo(BigDecimal.ZERO) < 0
        || internetFee == null
        || internetFee.compareTo(BigDecimal.ZERO) < 0
        || garbageFee == null
        || garbageFee.compareTo(BigDecimal.ZERO) < 0
        || otherFees == null
        || otherFees.compareTo(BigDecimal.ZERO) < 0) {
      throw ApiFailure.invalid();
    }

    var t = repo.findTariffByProperty(propertyId);
    if (t == null) {
      t = new ServiceTariff();
      t.propertyId = propertyId;
    }
    t.electricityRate = elecRate;
    t.waterRate = waterRate;
    t.internetFee = internetFee;
    t.garbageFee = garbageFee;
    t.otherFees = otherFees;
    return repo.saveTariff(t);
  }

  @Transactional(readOnly = true)
  public MeterReading getLatestReading(UUID roomId, Actor actor) {
    rooms.visible(roomId, actor);
    return repo.findLatestReadingByRoom(roomId);
  }

  @Transactional(readOnly = true)
  public List<MeterReading> getReadingsByContract(UUID contractId, Actor actor) {
    contracts.visible(contractId, actor);
    return repo.findReadingsByContract(contractId);
  }

  @Transactional
  public MeterReading recordReading(
      UUID roomId,
      UUID contractId,
      LocalDate billingPeriod,
      LocalDate recordedDate,
      BigDecimal oldElec,
      BigDecimal newElec,
      BigDecimal oldWater,
      BigDecimal newWater,
      Actor actor) {
    actor.requireLandlord();
    var room = rooms.lock(roomId, actor);
    var contract = contracts.visible(contractId, actor);

    if (!contract.roomId.equals(roomId)) {
      throw ApiFailure.invalid();
    }
    if (billingPeriod == null || billingPeriod.getDayOfMonth() != 1) {
      throw ApiFailure.invalid();
    }
    if (recordedDate == null) {
      throw ApiFailure.invalid();
    }
    if (oldElec == null
        || oldElec.compareTo(BigDecimal.ZERO) < 0
        || newElec == null
        || newElec.compareTo(oldElec) < 0) {
      throw ApiFailure.invalid();
    }
    if (oldWater == null
        || oldWater.compareTo(BigDecimal.ZERO) < 0
        || newWater == null
        || newWater.compareTo(oldWater) < 0) {
      throw ApiFailure.invalid();
    }

    var tariff = getTariff(room.propertyId, actor);
    var elecDelta = newElec.subtract(oldElec);
    var waterDelta = newWater.subtract(oldWater);

    var elecAmount = elecDelta.multiply(tariff.electricityRate).setScale(0, RoundingMode.HALF_UP);
    var waterAmount = waterDelta.multiply(tariff.waterRate).setScale(0, RoundingMode.HALF_UP);
    var servicesAmount =
        tariff
            .internetFee
            .add(tariff.garbageFee)
            .add(tariff.otherFees)
            .setScale(0, RoundingMode.HALF_UP);
    var total = elecAmount.add(waterAmount).add(servicesAmount);

    if (billingPeriod.isAfter(contract.endDate)
        || billingPeriod.plusMonths(1).minusDays(1).isBefore(contract.startDate))
      throw ApiFailure.state();
    var existing = repo.findReadingByContractAndPeriod(contractId, billingPeriod);
    if (existing != null) {
      if (existing.oldElectricityKwh.compareTo(oldElec) == 0
          && existing.newElectricityKwh.compareTo(newElec) == 0
          && existing.oldWaterM3.compareTo(oldWater) == 0
          && existing.newWaterM3.compareTo(newWater) == 0
          && existing.recordedDate.equals(recordedDate)) return existing;
      throw ApiFailure.conflict();
    }
    var previous = repo.findLatestReadingByRoom(roomId);
    if (previous != null
        && (!billingPeriod.isAfter(previous.billingPeriod)
            || oldElec.compareTo(previous.newElectricityKwh) != 0
            || oldWater.compareTo(previous.newWaterM3) != 0)) throw ApiFailure.state();
    var reading = new MeterReading();
    reading.propertyId = room.propertyId;
    reading.roomId = roomId;
    reading.contractId = contractId;
    reading.billingPeriod = billingPeriod;
    reading.electricityRate = tariff.electricityRate;
    reading.waterRate = tariff.waterRate;
    reading.internetFee = tariff.internetFee;
    reading.garbageFee = tariff.garbageFee;
    reading.otherFees = tariff.otherFees;
    reading.recordedBy = actor.id();
    reading.recordedDate = recordedDate;
    reading.oldElectricityKwh = oldElec;
    reading.newElectricityKwh = newElec;
    reading.oldWaterM3 = oldWater;
    reading.newWaterM3 = newWater;
    reading.electricityAmount = elecAmount;
    reading.waterAmount = waterAmount;
    reading.servicesAmount = servicesAmount;
    reading.totalUtilityAmount = total;

    return repo.saveReading(reading);
  }
}
