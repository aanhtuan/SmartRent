package com.smartrent.inventory.application;

import com.smartrent.identity.application.Actor;
import com.smartrent.inventory.domain.Deposit;
import com.smartrent.inventory.domain.InventoryRepository;
import com.smartrent.inventory.domain.RoomAsset;
import com.smartrent.shared.api.ApiFailure;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@org.springframework.context.annotation.Profile("!foundation-test")
@Transactional
public class InventoryService {
  private final InventoryRepository repo;
  private final com.smartrent.contract.application.ContractOperationQueries operations;
  private final com.smartrent.inventory.persistence.DepositTransferStore transfers;

  private final com.smartrent.contract.application.ContractAccess contracts;
  private final com.smartrent.room.application.RoomAccess rooms;

  public InventoryService(
      InventoryRepository repo,
      com.smartrent.contract.application.ContractAccess contracts,
      com.smartrent.room.application.RoomAccess rooms,
      com.smartrent.contract.application.ContractOperationQueries operations,
      com.smartrent.inventory.persistence.DepositTransferStore transfers) {
    this.operations = operations;
    this.transfers = transfers;
    this.repo = repo;
    this.contracts = contracts;
    this.rooms = rooms;
  }

  @Transactional(readOnly = true)
  public UUID depositContract(Actor a, UUID id) {
    a.requireLandlord();
    var d = repo.findDepositById(id).orElseThrow(ApiFailure::missing);
    contracts.visible(d.contractId, a);
    return d.contractId;
  }

  public Deposit recordDeposit(Actor actor, UUID contractId, long amount) {
    actor.requireLandlord();
    if (contractId == null || amount < 0) throw ApiFailure.invalid();

    var contract = contracts.lockOwned(contractId, actor);
    if (contract.depositAmount != null && amount != contract.depositAmount)
      throw ApiFailure.invalid();
    var renewal = operations.renewal(contractId);
    if (renewal != null && contractId.equals(renewal.get("successor_id"))) throw ApiFailure.state();
    if (!java.util.Set.of("ACTIVE", "CONFIRMED", "PENDING_CONFIRMATION").contains(contract.status))
      throw ApiFailure.state();
    var existing = repo.findDepositByContractId(contractId);
    if (existing.isPresent()) {
      var d = existing.get();
      // Repeating the same receipt is idempotent; do not rewrite collected history.
      if (d.amount != amount || !"HELD".equals(d.status)) throw ApiFailure.conflict();
      return d;
    }

    var deposit =
        new Deposit(
            UUID.randomUUID(),
            contractId,
            amount,
            "HELD",
            0,
            0,
            null,
            Instant.now(),
            null,
            Instant.now(),
            Instant.now());
    return repo.saveDeposit(deposit);
  }

  public Deposit resolveDeposit(
      Actor actor,
      UUID depositId,
      long refundAmount,
      long deductionAmount,
      String deductionReason) {
    actor.requireLandlord();
    if (depositId == null || refundAmount < 0 || deductionAmount < 0) {
      throw ApiFailure.invalid();
    }

    var deposit =
        repo.findDepositById(depositId)
            .orElseThrow(() -> new ApiFailure(404, "NOT_FOUND", "Deposit record not found."));

    contracts.lockOwned(deposit.contractId, actor);
    deposit = repo.findDepositById(depositId).orElseThrow(ApiFailure::missing);
    if (!"HELD".equals(deposit.status)) {
      throw new ApiFailure(400, "ALREADY_RESOLVED", "Deposit has already been resolved.");
    }

    if (refundAmount > deposit.amount
        || deductionAmount > deposit.amount - refundAmount
        || refundAmount + deductionAmount != deposit.amount) {
      throw new ApiFailure(
          400, "EXCEEDS_DEPOSIT", "Refund and deduction must account for the full deposit amount.");
    }

    if (deductionAmount > 0
        && (deductionReason == null
            || deductionReason.isBlank()
            || deductionReason.length() > 1000)) throw ApiFailure.invalid();

    operations.ensureDepositResolution(deposit.contractId, refundAmount, deductionAmount);
    deposit.refundAmount = refundAmount;
    deposit.deductionAmount = deductionAmount;
    deposit.deductionReason = deductionReason;
    deposit.status = deductionAmount > 0 ? "DEDUCTED" : "REFUNDED";
    deposit.resolvedAt = Instant.now();

    return repo.saveDeposit(deposit);
  }

  public void transferForRenewal(
      Actor actor, UUID previous, UUID successor, long agreed, long required, String reference) {
    actor.requireLandlord();
    contracts.lockOwned(previous, actor);
    contracts.lockOwned(successor, actor);
    var agreement = operations.renewal(previous);
    if (agreement == null
        || !successor.equals(agreement.get("successor_id"))
        || agreement.get("tenant_confirmed_at") == null
        || ((Number) agreement.get("transfer_amount")).longValue() != agreed)
      throw ApiFailure.state();
    if (!transfers
        .rows("SELECT id FROM deposit_transfers WHERE previous_contract_id=:id", "id", previous)
        .isEmpty()) return;
    com.smartrent.shared.application.Inputs.text(reference, 200);
    var old = repo.findDepositByContractId(previous).orElse(null);
    if (agreed > 0 && (old == null || !"HELD".equals(old.status) || old.amount != agreed))
      throw ApiFailure.conflict();
    if (repo.findDepositByContractId(successor).isPresent()) throw ApiFailure.conflict();
    long moved = Math.min(agreed, required),
        topUp = Math.max(0, required - agreed),
        refund = Math.max(0, agreed - required);
    if (old != null && "HELD".equals(old.status)) {
      old.status = "TRANSFERRED";
      old.refundAmount = refund;
      old.resolvedAt = Instant.now();
      repo.saveDeposit(old);
    }
    repo.saveDeposit(
        new Deposit(
            UUID.randomUUID(),
            successor,
            required,
            "HELD",
            0,
            0,
            null,
            Instant.now(),
            null,
            Instant.now(),
            Instant.now()));
    transfers.execute(
        "INSERT INTO"
            + " deposit_transfers(id,previous_contract_id,successor_contract_id,transferred_amount,top_up_amount,refund_amount,money_reference,recorded_by)"
            + " VALUES(:id,:p,:s,:m,:t,:r,:ref,:a)",
        "id",
        UUID.randomUUID(),
        "p",
        previous,
        "s",
        successor,
        "m",
        moved,
        "t",
        topUp,
        "r",
        refund,
        "ref",
        reference,
        "a",
        actor.id());
  }

  @Transactional(readOnly = true)
  public List<java.util.Map<String, Object>> transferHistory(Actor actor, UUID id) {
    contracts.visible(id, actor);
    return transfers.rows(
        "SELECT * FROM deposit_transfers WHERE previous_contract_id=:id OR"
            + " successor_contract_id=:id",
        "id",
        id);
  }

  @Transactional(readOnly = true)
  public Deposit getDepositByContract(Actor actor, UUID contractId) {
    if (contractId == null) throw ApiFailure.invalid();
    contracts.visible(contractId, actor);
    return repo.findDepositByContractId(contractId).orElse(null);
  }

  @Transactional(readOnly = true)
  public List<RoomAsset> listAssets(Actor actor, UUID roomId) {
    if (roomId == null) throw ApiFailure.invalid();
    rooms.visible(roomId, actor);
    return repo.findAssetsByRoomId(roomId);
  }

  public RoomAsset createAsset(
      Actor actor,
      UUID roomId,
      String name,
      String assetCode,
      String conditionStatus,
      String initialNotes) {
    actor.requireLandlord();
    if (roomId == null || name == null || name.isBlank()) throw ApiFailure.invalid();

    rooms.owned(roomId, actor);
    String condition =
        (conditionStatus == null || conditionStatus.isBlank()) ? "GOOD" : conditionStatus;
    var asset =
        new RoomAsset(
            UUID.randomUUID(),
            roomId,
            name.trim(),
            assetCode != null ? assetCode.trim() : null,
            condition,
            initialNotes,
            null,
            Instant.now(),
            Instant.now());
    return repo.saveAsset(asset);
  }

  public RoomAsset updateAsset(
      Actor actor,
      UUID assetId,
      String name,
      String assetCode,
      String conditionStatus,
      String initialNotes,
      String handoverNotes) {
    actor.requireLandlord();
    if (assetId == null) throw ApiFailure.invalid();

    var asset =
        repo.findAssetById(assetId)
            .orElseThrow(() -> new ApiFailure(404, "NOT_FOUND", "Asset not found."));

    rooms.owned(asset.roomId, actor);
    if (name != null && !name.isBlank()) asset.name = name.trim();
    if (assetCode != null) asset.assetCode = assetCode.trim();
    if (conditionStatus != null && !conditionStatus.isBlank())
      asset.conditionStatus = conditionStatus;
    if (initialNotes != null) asset.initialNotes = initialNotes;
    if (handoverNotes != null) asset.handoverNotes = handoverNotes;

    return repo.saveAsset(asset);
  }

  public void deleteAsset(Actor actor, UUID assetId) {
    actor.requireLandlord();
    if (assetId == null) throw ApiFailure.invalid();
    var asset = repo.findAssetById(assetId).orElseThrow(ApiFailure::missing);
    rooms.owned(asset.roomId, actor);
    repo.deleteAsset(assetId);
  }
}
