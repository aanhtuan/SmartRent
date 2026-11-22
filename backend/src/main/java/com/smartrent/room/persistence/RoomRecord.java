package com.smartrent.room.persistence;

import com.smartrent.shared.persistence.StoredRecord;
import jakarta.persistence.*;
import java.time.*;
import java.util.UUID;

@Entity
@Table(name = "rooms")
class RoomRecord extends StoredRecord {
  public Long monthlyRent;
  public Integer maxOccupants;
  @Column(name="area_m2", precision=8, scale=2)
  public java.math.BigDecimal areaM2;
  public String description;
  public String sourceUrl;
  @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.JSON)
  @Column(columnDefinition="jsonb")
  public java.util.List<String> imageUrls = new java.util.ArrayList<>();
  @Column(name = "property_id")
  public UUID propertyId;

  @Column(name = "room_code")
  public String roomCode;

  @Column(name = "status", columnDefinition = "text")
  public String status;
}
