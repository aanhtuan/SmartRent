package com.smartrent.property.persistence;

import com.smartrent.property.domain.PropertyChange;
import com.smartrent.property.domain.PropertyChangeRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

@Repository
@Profile("!foundation-test")
class JpaPropertyChangeAdapter implements PropertyChangeRepository {
  @PersistenceContext EntityManager em;

  @Override
  public void append(PropertyChange change) {
    var record = new PropertyChangeRecord();
    record.id = UUID.randomUUID();
    record.propertyId = change.propertyId;
    record.changedByUserId = change.changedByUserId;
    record.changedByEmail = change.changedByEmail;
    record.nameBefore = oldValue(change, "name");
    record.nameAfter = newValue(change, "name");
    record.addressBefore = oldValue(change, "address");
    record.addressAfter = newValue(change, "address");
    record.statusBefore = oldValue(change, "status");
    record.statusAfter = newValue(change, "status");
    record.changedAt = Instant.now();
    em.persist(record);
    em.flush();
  }

  @Override
  public List<PropertyChange> byProperty(UUID propertyId, int offset, int limit) {
    return em.createQuery(
            "SELECT h FROM PropertyChangeRecord h WHERE h.propertyId = :propertyId"
                + " ORDER BY h.changedAt DESC, h.id DESC",
            PropertyChangeRecord.class)
        .setParameter("propertyId", propertyId)
        .setFirstResult(offset)
        .setMaxResults(limit)
        .getResultList()
        .stream()
        .map(this::model)
        .toList();
  }

  private PropertyChange model(PropertyChangeRecord record) {
    var change = new PropertyChange();
    change.id = record.id;
    change.propertyId = record.propertyId;
    change.changedByUserId = record.changedByUserId;
    change.changedByEmail = record.changedByEmail;
    change.changedAt = record.changedAt;
    add(change, "name", record.nameBefore, record.nameAfter);
    add(change, "address", record.addressBefore, record.addressAfter);
    add(change, "status", record.statusBefore, record.statusAfter);
    return change;
  }

  private static String oldValue(PropertyChange change, String field) {
    var fieldChange = change.changes.get(field);
    return fieldChange == null ? null : fieldChange.oldValue();
  }

  private static String newValue(PropertyChange change, String field) {
    var fieldChange = change.changes.get(field);
    return fieldChange == null ? null : fieldChange.newValue();
  }

  private static void add(
      PropertyChange change, String field, String oldValue, String newValue) {
    if (oldValue != null) {
      change.changes.put(field, new PropertyChange.FieldChange(oldValue, newValue));
    }
  }
}
