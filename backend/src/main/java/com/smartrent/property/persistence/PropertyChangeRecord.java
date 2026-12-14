package com.smartrent.property.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "property_change_history")
class PropertyChangeRecord {
  @Id public UUID id;

  @Column(name = "property_id", nullable = false)
  public UUID propertyId;

  @Column(name = "changed_by_user_id", nullable = false)
  public UUID changedByUserId;

  @Column(name = "changed_by_email", nullable = false, length = 320)
  public String changedByEmail;

  @Column(name = "name_before", length = 200)
  public String nameBefore;

  @Column(name = "name_after", length = 200)
  public String nameAfter;

  @Column(name = "address_before", columnDefinition = "text")
  public String addressBefore;

  @Column(name = "address_after", columnDefinition = "text")
  public String addressAfter;

  @Column(name = "status_before", columnDefinition = "text")
  public String statusBefore;

  @Column(name = "status_after", columnDefinition = "text")
  public String statusAfter;

  @Column(name = "changed_at", nullable = false)
  public Instant changedAt;
}
