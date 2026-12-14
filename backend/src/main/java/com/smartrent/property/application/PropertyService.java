package com.smartrent.property.application;

import com.smartrent.identity.application.Actor;
import com.smartrent.identity.application.IdentityQueries;
import com.smartrent.property.domain.*;
import com.smartrent.room.application.RoomAccess;
import com.smartrent.shared.api.*;
import com.smartrent.shared.application.Inputs;
import java.time.Instant;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Profile("!foundation-test")
public class PropertyService {
  private final PropertyRepository repo;
  private final PropertyChangeRepository changes;
  private final PropertyAccess access;
  private final RoomAccess rooms;
  private final IdentityQueries identities;

  public PropertyService(
      PropertyRepository repo,
      PropertyChangeRepository changes,
      PropertyAccess access,
      RoomAccess rooms,
      IdentityQueries identities) {
    this.repo = repo;
    this.changes = changes;
    this.access = access;
    this.rooms = rooms;
    this.identities = identities;
  }

  @Transactional(readOnly = true)
  public PageResponse<Property> list(Actor a, int page, int size) {
    a.requireLandlord();
    return new PageResponse<>(
        repo.visible(a.id(), true, null, null, PageResponse.offset(page, size), size), page, size);
  }

  @Transactional
  public Property create(Actor a, String name, String address, String status) {
    a.requireLandlord();
    var p = new Property();
    p.ownerUserId = a.id();
    p.name = Inputs.text(name, 200);
    p.address = Inputs.text(address, 2000);
    p.status = status == null ? "ACTIVE" : Inputs.choice(status, "ACTIVE", "INACTIVE");
    return repo.save(p);
  }

  @Transactional(readOnly = true)
  public PageResponse<PropertyChange> history(Actor actor, UUID propertyId, int page, int size) {
    int offset = PageResponse.offset(page, size);
    access.owned(propertyId, actor);
    return new PageResponse<>(changes.byProperty(propertyId, offset, size), page, size);
  }

  @Transactional
  public Property update(Actor a, UUID id, String name, String address, String status) {
    var p = access.lock(id, a);
    if (name == null && address == null && status == null) throw ApiFailure.invalid();
    var fieldChanges = new LinkedHashMap<String, PropertyChange.FieldChange>();
    if (name != null) {
      String updatedName = Inputs.text(name, 200);
      if (!p.name.equals(updatedName)) {
        fieldChanges.put("name", new PropertyChange.FieldChange(p.name, updatedName));
        p.name = updatedName;
      }
    }
    if (address != null) {
      String updatedAddress = Inputs.text(address, 2000);
      if (!p.address.equals(updatedAddress)) {
        fieldChanges.put("address", new PropertyChange.FieldChange(p.address, updatedAddress));
        p.address = updatedAddress;
      }
    }
    if (status != null) {
      Inputs.choice(status, "ACTIVE", "INACTIVE");
      if (status.equals("INACTIVE")) rooms.lockPropertyRooms(id, a);
      if (!p.status.equals(status)) {
        fieldChanges.put("status", new PropertyChange.FieldChange(p.status, status));
        p.status = status;
      }
    }
    var updated = repo.save(p);
    if (!fieldChanges.isEmpty()) {
      var change = new PropertyChange();
      change.propertyId = id;
      change.changedByUserId = a.id();
      change.changedByEmail = identities.email(a.id());
      change.changedAt = Instant.now();
      change.changes.putAll(fieldChanges);
      changes.append(change);
    }
    return updated;
  }
}
