package com.smartrent.property.domain;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

public class PropertyChange {
  public UUID id;
  public UUID propertyId;
  public UUID changedByUserId;
  public String changedByEmail;
  public Instant changedAt;
  public Map<String, FieldChange> changes = new LinkedHashMap<>();

  public record FieldChange(String oldValue, String newValue) {}
}
