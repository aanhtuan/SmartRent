package com.smartrent.room.application;

import com.smartrent.identity.application.Actor;
import com.smartrent.room.persistence.RentalStore;
import com.smartrent.shared.api.*;
import com.smartrent.shared.application.BusinessNotice;
import java.time.*;
import java.util.*;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Profile("!foundation-test")
public class RentalService {
  public record Listing(
      Boolean published,
      String title,
      Long depositAmount,
      String roomType,
      String amenities,
      String rules,
      String contact,
      Integer maxOccupants,
      Long electricityRate,
      Long waterRate,
      Long revision) {}

  public record Enquiry(
      UUID roomId,
      String kind,
      Instant proposedAt,
      LocalDate desiredStart,
      Integer occupants,
      String message,
      UUID submissionKey) {}

  private final RentalStore db;
  private final RoomAccess rooms;
  private final Clock clock;
  private final ApplicationEventPublisher events;

  public RentalService(
      RentalStore db, RoomAccess rooms, Clock clock, ApplicationEventPublisher events) {
    this.db = db;
    this.rooms = rooms;
    this.clock = clock;
    this.events = events;
  }

  private String text(String s, int max) {
    if (s == null || s.isBlank() || s.length() > max) throw ApiFailure.invalid();
    return s.strip();
  }

  private static final String PUBLIC =
      " FROM room_listings l JOIN rooms r ON r.id=l.room_id JOIN properties p ON p.id=r.property_id"
          + " WHERE l.published AND r.status='AVAILABLE' AND p.status='ACTIVE' AND r.monthly_rent"
          + " IS NOT NULL AND NOT EXISTS(SELECT 1 FROM contracts c WHERE c.room_id=r.id AND"
          + " c.status IN ('DRAFT','PENDING_CONFIRMATION','CONFIRMED','ACTIVE') AND"
          + " c.end_date>=:today)";
  private static final String FIELDS =
      "SELECT r.id,l.title,p.name AS"
          + " property_name,p.address,r.monthly_rent,r.area_m2,r.description,r.image_urls,l.deposit_amount,l.room_type,l.amenities,l.rules,l.contact,l.max_occupants,l.electricity_rate,l.water_rate";

  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> catalog(
      String q,
      Long min,
      Long max,
      java.math.BigDecimal area,
      String type,
      String amenity,
      int page,
      int size) {
    int offset = PageResponse.offset(page, size);
    if (q != null && q.length() > 200
        || min != null && min < 0
        || max != null && max < 0
        || min != null && max != null && min > max
        || area != null && area.signum() < 0
        || type != null && type.length() > 80
        || amenity != null && amenity.length() > 1000) throw ApiFailure.invalid();
    var rows =
        db.rows(
            FIELDS
                + PUBLIC
                + " AND (:q='' OR strpos(lower(l.title||' '||p.address||' '||p.name),lower(:q))>0)"
                + " AND (CAST(:min AS bigint) IS NULL OR r.monthly_rent>=CAST(:min AS bigint)) AND"
                + " (CAST(:max AS bigint) IS NULL OR r.monthly_rent<=CAST(:max AS bigint)) AND"
                + " (CAST(:area AS numeric) IS NULL OR r.area_m2>=CAST(:area AS numeric)) AND"
                + " (:type='' OR l.room_type=:type) AND (:amenity='' OR"
                + " strpos(lower(l.amenities),lower(:amenity))>0) ORDER BY r.created_at,r.id LIMIT"
                + " :size OFFSET :offset",
            "today",
            LocalDate.now(clock),
            "q",
            q == null ? "" : q,
            "min",
            min,
            "max",
            max,
            "area",
            area,
            "type",
            type == null ? "" : type,
            "amenity",
            amenity == null ? "" : amenity,
            "size",
            size,
            "offset",
            offset);
    return new PageResponse<>(rows, page, size);
  }

  @Transactional(readOnly = true)
  public Map<String, Object> detail(UUID id) {
    var rows = db.rows(FIELDS + PUBLIC + " AND r.id=:id", "today", LocalDate.now(clock), "id", id);
    if (rows.isEmpty()) throw ApiFailure.missing();
    return rows.getFirst();
  }

  @Transactional(readOnly = true)
  public Map<String, Object> listing(Actor a, UUID id) {
    rooms.owned(id, a);
    var rows = db.rows("SELECT * FROM room_listings WHERE room_id=:id", "id", id);
    return rows.isEmpty()
        ? Map.of("room_id", id, "published", false, "revision", 0)
        : rows.getFirst();
  }

  @Transactional
  public Map<String, Object> publish(Actor a, UUID id, Listing b) {
    a.requireLandlord();
    var room = rooms.lock(id, a);
    if (b == null
        || b.published() == null
        || b.depositAmount() == null
        || b.depositAmount() < 0
        || b.depositAmount() > 9999999999L
        || b.maxOccupants() == null
        || b.maxOccupants() < 1
        || b.maxOccupants() > 50
        || b.electricityRate() == null
        || b.electricityRate() < 0
        || b.electricityRate() > 9999999999L
        || b.waterRate() == null
        || b.waterRate() < 0
        || b.waterRate() > 9999999999L) throw ApiFailure.invalid();
    text(b.title(), 200);
    text(b.roomType(), 80);
    text(b.amenities(), 1000);
    text(b.rules(), 2000);
    text(b.contact(), 300);
    var old = listing(a, id);
    if (b.revision() == null || b.revision() != ((Number) old.get("revision")).longValue())
      throw ApiFailure.conflict();
    if (b.published()
        && (!rooms.active(id)
            || !"AVAILABLE".equals(rooms.status(room))
            || room.monthlyRent == null)) throw ApiFailure.state();
    db.execute(
        "INSERT INTO"
            + " room_listings(room_id,published,title,deposit_amount,room_type,amenities,rules,contact,max_occupants,electricity_rate,water_rate,revision)"
            + " VALUES(:id,:pub,:title,:deposit,:type,:amenities,:rules,:contact,:max,:elec,:water,1)"
            + " ON CONFLICT(room_id) DO UPDATE SET"
            + " published=EXCLUDED.published,title=EXCLUDED.title,deposit_amount=EXCLUDED.deposit_amount,room_type=EXCLUDED.room_type,amenities=EXCLUDED.amenities,rules=EXCLUDED.rules,contact=EXCLUDED.contact,max_occupants=EXCLUDED.max_occupants,electricity_rate=EXCLUDED.electricity_rate,water_rate=EXCLUDED.water_rate,revision=room_listings.revision+1,updated_at=CURRENT_TIMESTAMP",
        "id",
        id,
        "pub",
        b.published(),
        "title",
        b.title(),
        "deposit",
        b.depositAmount(),
        "type",
        b.roomType(),
        "amenities",
        b.amenities(),
        "rules",
        b.rules(),
        "contact",
        b.contact(),
        "max",
        b.maxOccupants(),
        "elec",
        b.electricityRate(),
        "water",
        b.waterRate());
    return listing(a, id);
  }

  @Transactional
  public Map<String, Object> submit(Actor a, Enquiry b) {
    if (a.landlord()
        || b == null
        || b.roomId() == null
        || b.submissionKey() == null
        || !Set.of("VIEWING", "RENTAL").contains(b.kind() == null ? "" : b.kind()))
      throw ApiFailure.invalid();
    text(b.message(), 2000);
    // Lock room before dedup check to serialize concurrent clicks for this room.
    rooms.lockForTenancy(b.roomId());
    var old =
        db.rows(
            "SELECT * FROM rental_enquiries WHERE applicant_id=:actor AND submission_key=:key",
            "actor",
            a.id(),
            "key",
            b.submissionKey());
    if (!old.isEmpty()) {
      var x = old.getFirst();
      if (!b.roomId().equals(x.get("room_id"))
          || !b.kind().equals(x.get("kind"))
          || !b.message().equals(x.get("message"))
          || !Objects.equals(
              b.proposedAt(),
              x.get("proposed_at") == null
                  ? null
                  : ((java.sql.Timestamp) x.get("proposed_at")).toInstant())
          || !Objects.equals(
              b.desiredStart(),
              x.get("desired_start") == null
                  ? null
                  : ((java.sql.Date) x.get("desired_start")).toLocalDate())
          || !Objects.equals(b.occupants(), x.get("occupants"))) throw ApiFailure.conflict();
      return x;
    }
    var listing = detail(b.roomId());
    if ("VIEWING".equals(b.kind())) {
      if (b.proposedAt() == null || !b.proposedAt().isAfter(Instant.now(clock)))
        throw ApiFailure.invalid();
    } else if (b.desiredStart() == null
        || b.desiredStart().isBefore(LocalDate.now(clock))
        || b.occupants() == null
        || b.occupants() < 1
        || b.occupants() > ((Number) listing.get("max_occupants")).intValue())
      throw ApiFailure.invalid();
    UUID id = UUID.randomUUID();
    db.execute(
        "INSERT INTO"
            + " rental_enquiries(id,room_id,applicant_id,kind,proposed_at,desired_start,occupants,message,submission_key)"
            + " VALUES(:id,:room,:actor,:kind,:at,:start,:occupants,:message,:key)",
        "id",
        id,
        "room",
        b.roomId(),
        "actor",
        a.id(),
        "kind",
        b.kind(),
        "at",
        b.proposedAt(),
        "start",
        b.desiredStart(),
        "occupants",
        b.occupants(),
        "message",
        b.message(),
        "key",
        b.submissionKey());
    history(id, a, "PENDING", null);
    events.publishEvent(
        new BusinessNotice(rooms.owner(b.roomId()), "RENTAL_ENQUIRY", "rental_enquiry", id));
    return get(a, id);
  }

  private String scope() {
    return " FROM rental_enquiries e JOIN rooms r ON r.id=e.room_id JOIN properties p ON"
               + " p.id=r.property_id WHERE ((:landlord AND p.owner_user_id=:actor) OR (NOT"
               + " :landlord AND e.applicant_id=:actor))";
  }

  @Transactional(readOnly = true)
  public PageResponse<Map<String, Object>> enquiries(Actor a, int page, int size) {
    var rows =
        db.rows(
            "SELECT e.*,r.room_code"
                + scope()
                + " ORDER BY e.created_at DESC,e.id LIMIT :size OFFSET :offset",
            "actor",
            a.id(),
            "landlord",
            a.landlord(),
            "size",
            size,
            "offset",
            PageResponse.offset(page, size));
    return new PageResponse<>(rows, page, size);
  }

  @Transactional(readOnly = true)
  public Map<String, Object> get(Actor a, UUID id) {
    var rows =
        db.rows(
            "SELECT e.*,r.room_code" + scope() + " AND e.id=:id",
            "actor",
            a.id(),
            "landlord",
            a.landlord(),
            "id",
            id);
    if (rows.isEmpty()) throw ApiFailure.missing();
    var x = rows.getFirst();
    x.put(
        "history",
        db.rows(
            "SELECT status,response,created_at FROM rental_enquiry_history WHERE enquiry_id=:id"
                + " ORDER BY created_at,id",
            "id",
            id));
    return x;
  }

  private void history(UUID id, Actor a, String status, String response) {
    db.execute(
        "INSERT INTO rental_enquiry_history(id,enquiry_id,actor_id,status,response)"
            + " VALUES(:id,:e,:actor,:s,:r)",
        "id",
        UUID.randomUUID(),
        "e",
        id,
        "actor",
        a.id(),
        "s",
        status,
        "r",
        response);
  }

  @Transactional
  public Map<String, Object> decide(
      Actor a, UUID id, Long revision, String status, String response, Instant proposedAt) {
    var seen = get(a, id);
    UUID room = (UUID) seen.get("room_id");
    rooms.lockForTenancy(room);
    var x = db.rows("SELECT * FROM rental_enquiries WHERE id=:id FOR UPDATE", "id", id).getFirst();
    if (revision == null || revision != ((Number) x.get("revision")).longValue())
      throw ApiFailure.conflict();
    String from = (String) x.get("status"), kind = (String) x.get("kind");
    if (a.landlord()) {
      text(response, 2000);
      boolean allowed =
          "VIEWING".equals(kind)
              ? ("PENDING".equals(from)
                      && Set.of("CONFIRMED", "CANCELLED").contains(status == null ? "" : status)
                  || "CONFIRMED".equals(from)
                      && Set.of("COMPLETED", "NO_SHOW", "CANCELLED")
                          .contains(status == null ? "" : status))
              : (Set.of("PENDING", "NEEDS_INFORMATION").contains(from)
                  && Set.of("NEEDS_INFORMATION", "ACCEPTED", "REJECTED")
                      .contains(status == null ? "" : status));
      if (!allowed) throw ApiFailure.state();
    } else if (!"CANCELLED".equals(status)
        || !Set.of("PENDING", "NEEDS_INFORMATION").contains(from)
        || proposedAt != null) throw ApiFailure.state();
    if (proposedAt != null && (!"VIEWING".equals(kind) || !proposedAt.isAfter(Instant.now(clock))))
      throw ApiFailure.invalid();
    db.execute(
        "UPDATE rental_enquiries SET"
            + " status=:s,response=:r,proposed_at=COALESCE(:at,proposed_at),revision=revision+1,updated_at=CURRENT_TIMESTAMP"
            + " WHERE id=:id",
        "s",
        status,
        "r",
        response,
        "at",
        proposedAt,
        "id",
        id);
    history(id, a, status, response);
    events.publishEvent(
        new BusinessNotice(
            a.landlord() ? (UUID) x.get("applicant_id") : rooms.owner(room),
            "RENTAL_ENQUIRY",
            "rental_enquiry",
            id));
    return get(a, id);
  }
}
