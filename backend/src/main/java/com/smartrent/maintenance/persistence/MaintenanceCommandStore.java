package com.smartrent.maintenance.persistence;

import jakarta.persistence.*;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

@Repository
@Profile("!foundation-test")
public class MaintenanceCommandStore {
  @PersistenceContext EntityManager em;

  public String digest(UUID id, UUID actor, UUID key) {
    var r =
        em.createNativeQuery(
                "SELECT request_digest FROM maintenance_commands WHERE request_id=:id AND"
                    + " actor_id=:a AND submission_key=:key")
            .setParameter("id", id)
            .setParameter("a", actor)
            .setParameter("key", key)
            .getResultList();
    return r.isEmpty() ? null : (String) r.getFirst();
  }

  public void add(UUID id, UUID actor, UUID key, String digest) {
    em.createNativeQuery(
            "INSERT INTO maintenance_commands(request_id,actor_id,submission_key,request_digest)"
                + " VALUES(:id,:a,:key,:d)")
        .setParameter("id", id)
        .setParameter("a", actor)
        .setParameter("key", key)
        .setParameter("d", digest)
        .executeUpdate();
  }
}
