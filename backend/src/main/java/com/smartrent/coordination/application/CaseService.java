package com.smartrent.coordination.application;

import com.smartrent.coordination.persistence.CaseStore;
import com.smartrent.identity.application.Actor;
import com.smartrent.shared.api.*;
import com.smartrent.shared.application.*;
import java.time.*;
import java.util.*;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Profile("!foundation-test")
public class CaseService {
  private final CaseStore db;
  private final CaseAccess access;
  private final ApplicationEventPublisher events;
  private final Clock clock;

  public CaseService(CaseStore d, CaseAccess a, ApplicationEventPublisher e, Clock c) {
    db = d;
    access = a;
    events = e;
    clock = c;
  }

  private Map<String, Object> thread(Actor actor, String type, UUID id) {
    var participants = access.visible(actor, type, id);
    UUID candidate = UUID.randomUUID();
    db.execute(
        "INSERT INTO"
            + " case_threads(id,source_type,source_id,contract_id,invoice_id,maintenance_id,landlord_id,tenant_id)"
            + " VALUES(:t,:type,:id,:c,:i,:m,:landlord,:tenant) ON CONFLICT(source_type,source_id)"
            + " DO NOTHING",
        "landlord",
        participants.landlord(),
        "tenant",
        participants.tenant(),
        "t",
        candidate,
        "type",
        type,
        "id",
        id,
        "c",
        type.equals("contract") ? id : null,
        "i",
        type.equals("invoice") ? id : null,
        "m",
        type.equals("maintenance_request") ? id : null);
    return db.rows(
            "SELECT * FROM case_threads WHERE source_type=:type AND source_id=:id FOR UPDATE",
            "type",
            type,
            "id",
            id)
        .getFirst();
  }

  private Instant instant(Object x) {
    if (x instanceof Instant i) return i;
    if (x instanceof java.time.OffsetDateTime o) return o.toInstant();
    return ((java.sql.Timestamp) x).toInstant();
  }

  @Transactional
  public void markRead(Actor a, String type, UUID id, Long revision) {
    access.visible(a, type, id);
    var t = thread(a, type, id);
    version(t, revision);
    db.execute(
        "INSERT INTO case_reads(thread_id,reader_id,revision) VALUES(:t,:a,:r) ON"
            + " CONFLICT(thread_id,reader_id) DO UPDATE SET revision=EXCLUDED.revision",
        "t",
        t.get("id"),
        "a",
        a.id(),
        "r",
        revision);
  }

  @Transactional(readOnly = true)
  public List<Map<String, Object>> pending(Actor a) {
    var rows =
        db.rows(
            "SELECT t.source_type,t.source_id,t.id,t.revision FROM case_threads t WHERE"
                + " (t.landlord_id=:a OR t.tenant_id=:a) AND t.revision>COALESCE((SELECT r.revision"
                + " FROM case_reads r WHERE r.thread_id=t.id AND r.reader_id=:a),0) ORDER BY t.id",
            "a",
            a.id());
    return rows.stream()
        .filter(
            x -> {
              try {
                access.visible(a, (String) x.get("source_type"), (UUID) x.get("source_id"));
                return true;
              } catch (ApiFailure e) {
                if (e.status() == 404) return false;
                throw e;
              }
            })
        .toList();
  }

  private void version(Map<String, Object> t, Long rev) {
    if (rev == null || rev != ((Number) t.get("revision")).longValue()) throw ApiFailure.conflict();
  }

  private void notice(Actor a, String type, UUID id) {
    events.publishEvent(
        new BusinessNotice(access.visible(a, type, id).other(a), "CASE_UPDATED", type, id));
  }

  private void bump(UUID id, UUID actor) {
    db.execute("UPDATE case_threads SET revision=revision+1 WHERE id=:id", "id", id);
    db.execute(
        "INSERT INTO case_reads(thread_id,reader_id,revision) SELECT id,:a,revision FROM"
            + " case_threads WHERE id=:id ON CONFLICT(thread_id,reader_id) DO UPDATE SET"
            + " revision=EXCLUDED.revision",
        "a",
        actor,
        "id",
        id);
  }

  @Transactional(readOnly = true)
  public List<Map<String, Object>> upcoming(Actor a) {
    return db
        .rows(
            "SELECT t.source_type,t.source_id,p.id,p.starts_at,p.ends_at,p.state FROM"
                + " case_appointments p JOIN case_threads t ON t.id=p.thread_id WHERE"
                + " (t.landlord_id=:a OR t.tenant_id=:a) AND p.ends_at>:now AND (p.state='ACCEPTED'"
                + " OR p.state='PENDING' AND p.author_id<>:a) ORDER BY p.starts_at,p.id",
            "a",
            a.id(),
            "now",
            clock.instant())
        .stream()
        .filter(
            x -> {
              try {
                access.visible(a, (String) x.get("source_type"), (UUID) x.get("source_id"));
                return true;
              } catch (ApiFailure e) {
                if (e.status() == 404) return false;
                throw e;
              }
            })
        .toList();
  }

  @Transactional(readOnly = true)
  public Map<String, Object> view(Actor a, String type, UUID id, int page, int size) {
    var participants = access.visible(a, type, id);
    int offset = PageResponse.offset(page, size);
    var ts =
        db.rows(
            "SELECT id,revision FROM case_threads WHERE source_type=:type AND source_id=:id",
            "type",
            type,
            "id",
            id);
    if (ts.isEmpty())
      return Map.of(
          "revision",
          0,
          "messages",
          List.of(),
          "appointments",
          List.of(),
          "other_user_id",
          participants.other(a));
    UUID t = (UUID) ts.getFirst().get("id");
    var out = new LinkedHashMap<String, Object>(ts.getFirst());
    out.put(
        "messages",
        db.rows(
            "SELECT id,author_id,body,created_at FROM case_messages WHERE thread_id=:t ORDER BY"
                + " created_at DESC,id DESC LIMIT :n OFFSET :o",
            "t",
            t,
            "n",
            size,
            "o",
            offset));
    out.put(
        "appointments",
        db.rows(
            "SELECT * FROM case_appointments WHERE thread_id=:t ORDER BY created_at DESC,id DESC"
                + " LIMIT 100",
            "t",
            t));
    out.put("other_user_id", participants.other(a));
    return out;
  }

  @Transactional
  public Map<String, Object> message(
      Actor a, String type, UUID id, UUID key, String body, Long revision) {
    access.visible(a, type, id);
    Inputs.text(body, 4000);
    if (key == null) throw ApiFailure.invalid();
    var t = thread(a, type, id);
    UUID tid = (UUID) t.get("id");
    var old =
        db.rows(
            "SELECT body FROM case_messages WHERE thread_id=:t AND author_id=:a AND"
                + " submission_key=:k",
            "t",
            tid,
            "a",
            a.id(),
            "k",
            key);
    if (!old.isEmpty()) {
      if (!old.getFirst().get("body").equals(body)) throw ApiFailure.conflict();
      return view(a, type, id, 1, 50);
    }
    version(t, revision);
    db.execute(
        "INSERT INTO case_messages(id,thread_id,author_id,submission_key,body)"
            + " VALUES(:id,:t,:a,:k,:b)",
        "id",
        UUID.randomUUID(),
        "t",
        tid,
        "a",
        a.id(),
        "k",
        key,
        "b",
        body);
    bump(tid, a.id());
    notice(a, type, id);
    return view(a, type, id, 1, 50);
  }

  @Transactional
  public Map<String, Object> propose(
      Actor a,
      String type,
      UUID id,
      UUID key,
      Instant start,
      Instant end,
      String note,
      Long revision) {
    access.visible(a, type, id);
    Inputs.text(note, 1000);
    if (key == null || start == null || end == null || !end.isAfter(start))
      throw ApiFailure.invalid();
    var t = thread(a, type, id);
    UUID tid = (UUID) t.get("id");
    var old =
        db.rows(
            "SELECT * FROM case_appointments WHERE thread_id=:t AND author_id=:a AND"
                + " submission_key=:k",
            "t",
            tid,
            "a",
            a.id(),
            "k",
            key);
    if (!old.isEmpty()) {
      var x = old.getFirst();
      if (!instant(x.get("starts_at")).equals(start)
          || !instant(x.get("ends_at")).equals(end)
          || !x.get("note").equals(note)) throw ApiFailure.conflict();
      return view(a, type, id, 1, 50);
    }
    if (!start.isAfter(clock.instant())) throw ApiFailure.invalid();
    version(t, revision);
    db.execute(
        "UPDATE case_appointments SET state='REPLACED' WHERE thread_id=:t AND state='PENDING'",
        "t",
        tid);
    db.execute(
        "INSERT INTO"
            + " case_appointments(id,thread_id,author_id,submission_key,starts_at,ends_at,note)"
            + " VALUES(:id,:t,:a,:k,:s,:e,:n)",
        "id",
        UUID.randomUUID(),
        "t",
        tid,
        "a",
        a.id(),
        "k",
        key,
        "s",
        start,
        "e",
        end,
        "n",
        note);
    bump(tid, a.id());
    notice(a, type, id);
    return view(a, type, id, 1, 50);
  }

  @Transactional
  public Map<String, Object> respond(
      Actor a, String type, UUID id, UUID appointment, String state, Long revision) {
    access.visible(a, type, id);
    Inputs.choice(state, "ACCEPTED", "DECLINED");
    var t = thread(a, type, id);
    UUID tid = (UUID) t.get("id");
    var rows =
        db.rows(
            "SELECT * FROM case_appointments WHERE id=:id AND thread_id=:t",
            "id",
            appointment,
            "t",
            tid);
    if (rows.isEmpty()) throw ApiFailure.missing();
    var x = rows.getFirst();
    if (x.get("author_id").equals(a.id()))
      throw new ApiFailure(403, "FORBIDDEN", "The other party must respond.");
    if (state.equals(x.get("state")) && a.id().equals(x.get("responded_by")))
      return view(a, type, id, 1, 50);
    version(t, revision);
    if (!x.get("state").equals("PENDING")) throw ApiFailure.state();
    db.execute(
        "UPDATE case_appointments SET state=:s,responded_by=:a,responded_at=CURRENT_TIMESTAMP WHERE"
            + " id=:id",
        "s",
        state,
        "a",
        a.id(),
        "id",
        appointment);
    bump(tid, a.id());
    notice(a, type, id);
    return view(a, type, id, 1, 50);
  }
}
