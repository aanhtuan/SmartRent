package com.smartrent.contract.application;

import com.smartrent.contract.persistence.ContractOperationStore;
import com.smartrent.identity.application.Actor;
import com.smartrent.shared.api.ApiFailure;
import com.smartrent.shared.application.CommandDigest;
import java.util.*;
import java.util.function.Supplier;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Profile("!foundation-test")
public class ContractOperationCommands {
  private final com.smartrent.room.application.RoomAccess rooms;
  private final ContractAccess access;
  private final ContractOperationStore db;
  private final ContractOperations operations;

  public ContractOperationCommands(
      ContractAccess a,
      ContractOperationStore d,
      ContractOperations o,
      com.smartrent.room.application.RoomAccess rooms) {
    this.rooms = rooms;
    access = a;
    db = d;
    operations = o;
  }

  @Transactional
  public Object execute(
      Actor actor, UUID id, String action, UUID key, List<?> values, Supplier<Object> work) {
    var c = access.visible(id, actor);
    rooms.lockForTenancy(c.roomId);
    if (key == null) throw ApiFailure.invalid();
    String digest = CommandDigest.of(action, values);
    var old =
        db.rows(
            "SELECT action,request_digest FROM contract_operation_commands WHERE contract_id=:id"
                + " AND actor_id=:a AND submission_key=:key",
            "id",
            id,
            "a",
            actor.id(),
            "key",
            key);
    if (!old.isEmpty()) {
      if (!action.equals(old.getFirst().get("action"))
          || !digest.equals(old.getFirst().get("request_digest"))) throw ApiFailure.conflict();
      return operations.view(actor, id);
    }
    var result = work.get();
    db.execute(
        "INSERT INTO"
            + " contract_operation_commands(contract_id,actor_id,submission_key,action,request_digest)"
            + " VALUES(:id,:a,:key,:action,:digest)",
        "id",
        id,
        "a",
        actor.id(),
        "key",
        key,
        "action",
        action,
        "digest",
        digest);
    return result;
  }
}
