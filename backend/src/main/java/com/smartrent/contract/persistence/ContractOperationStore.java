package com.smartrent.contract.persistence;

import jakarta.persistence.*;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

/** Module-owned persistence. All calls participate in the application service transaction. */
@Repository
@Profile("!foundation-test")
public class ContractOperationStore {
  @PersistenceContext EntityManager em;

  public List<Map<String, Object>> rows(String sql, Object... args) {
    var q = em.createNativeQuery(sql, jakarta.persistence.Tuple.class);
    for (int i = 0; i < args.length; i += 2) q.setParameter((String) args[i], args[i + 1]);
    List<?> result = q.getResultList();
    return result.stream()
        .map(Tuple.class::cast)
        .map(
            t -> {
              Map<String, Object> row = new LinkedHashMap<>();
              for (var e : t.getElements()) row.put(e.getAlias(), t.get(e));
              return row;
            })
        .toList();
  }

  public void execute(String sql, Object... args) {
    var q = em.createNativeQuery(sql);
    for (int i = 0; i < args.length; i += 2) q.setParameter((String) args[i], args[i + 1]);
    q.executeUpdate();
  }
}
