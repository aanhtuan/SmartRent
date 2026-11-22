package com.smartrent.room.application;

import com.smartrent.identity.application.Actor;
import com.smartrent.property.application.PropertyAccess;
import com.smartrent.room.domain.*;
import com.smartrent.shared.api.*;
import com.smartrent.shared.application.Inputs;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Profile("!foundation-test")
public class RoomService {
  private final RoomCapacityQueries capacity;
  private final RoomRepository repo;
  private final RoomAccess access;
  private final PropertyAccess properties;
  private final RoomLifecycleGuard guard;

  public RoomService(
      RoomRepository repo, RoomAccess access, PropertyAccess properties, RoomLifecycleGuard guard, RoomCapacityQueries capacity) {
    this.capacity=capacity;
    this.repo = repo;
    this.access = access;
    this.properties = properties;
    this.guard = guard;
  }

  @Transactional(readOnly = true)
  public PageResponse<Room> list(Actor a, UUID property, int page, int size) {
    properties.owned(property, a);
    return new PageResponse<>(
        repo.visible(a.id(), true, property, null, PageResponse.offset(page, size), size),
        page,
        size);
  }

  @Transactional
  public Room create(Actor a, UUID property, String code) {
    var p = properties.lock(property, a);
    if (!p.status.equals("ACTIVE")) throw ApiFailure.state();
    var r = new Room();
    r.propertyId = property;
    r.roomCode = Inputs.text(code, 80).strip();
    r.status = "AVAILABLE";
    return repo.save(r);
  }

  @Transactional
  public Room details(Actor actor, UUID id, Long rent, java.math.BigDecimal area, String description, String source, java.util.List<String> images, Integer maxOccupants) {
    actor.requireLandlord();
    var room=access.lock(id,actor);
    if(rent!=null && (rent<0 || rent>1_000_000_000_000L)) throw ApiFailure.invalid();
    if(area!=null && (area.signum()<=0 || area.compareTo(new java.math.BigDecimal("999999.99"))>0)) throw ApiFailure.invalid();
    if(description!=null && description.length()>4000 || source!=null && (source.length()>600 || !source.startsWith("https://"))) throw ApiFailure.invalid();
    if(images!=null && (images.size()>30 || images.stream().anyMatch(s->s==null || !s.matches("/demo/roovea/[A-Za-z0-9_./-]+") || s.contains("..")))) throw ApiFailure.invalid();
    if(maxOccupants!=null&&maxOccupants<=0)throw ApiFailure.invalid();
    if(maxOccupants!=null && maxOccupants<capacity.requiredCapacity(id))throw new ApiFailure(422,"ROOM_CAPACITY","Occupants exceed the proposed room capacity.");
    room.maxOccupants=maxOccupants;
    room.monthlyRent=rent; room.areaM2=area; room.description=description; room.sourceUrl=source;
    room.imageUrls=images==null?java.util.List.of():java.util.List.copyOf(images);
    return repo.save(room);
  }

  @Transactional
  public Room update(Actor a, UUID id, String code, String status) {
    a.requireLandlord();
    var r = access.lock(id, a);
    if (code == null && status == null) throw ApiFailure.invalid();
    if (code != null) r.roomCode = Inputs.text(code, 80).strip();
    if (status != null) {
      Inputs.choice(status, "AVAILABLE", "INACTIVE", "MAINTENANCE");
      if(status.equals("MAINTENANCE")&&guard.occupied(id))throw ApiFailure.state();
      if (status.equals("INACTIVE")) guard.ensureDeactivationAllowed(id);
      if (status.equals("AVAILABLE") && guard.occupied(id)) throw ApiFailure.state();
      if (status.equals("AVAILABLE") && !properties.internal(r.propertyId).status.equals("ACTIVE"))
        throw ApiFailure.state();
      r.status = status;
    }
    return repo.save(r);
  }
}
