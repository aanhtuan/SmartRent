package com.smartrent.property.domain;

import java.util.List;
import java.util.UUID;

public interface PropertyChangeRepository {
  void append(PropertyChange change);

  List<PropertyChange> byProperty(UUID propertyId, int offset, int limit);
}
