package com.smartrent.room.domain;

import java.time.*;
import java.util.UUID;

/** Internal domain data, never a JPA entity or an HTTP request. */
public class Room {
  public Integer maxOccupants;
  public UUID id;
  public UUID propertyId;
  public String roomCode;
  public String status;
  public Long monthlyRent;
  public java.math.BigDecimal areaM2;
  public String description;
  public String sourceUrl;
  public java.util.List<String> imageUrls = new java.util.ArrayList<>();
  public Instant createdAt;
  public Instant updatedAt;
}
