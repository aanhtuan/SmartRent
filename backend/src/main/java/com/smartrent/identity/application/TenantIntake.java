package com.smartrent.identity.application;
import com.smartrent.identity.domain.*;
import com.smartrent.identity.persistence.IntakeCodeRecord;
import com.smartrent.identity.persistence.UserRecord;
import com.smartrent.shared.api.ApiFailure;
import jakarta.persistence.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.*;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** A tenant explicitly shares a short-lived capability with the intended manager. */
@Service @Profile("!foundation-test")
public class TenantIntake {
  @PersistenceContext private EntityManager em;
  private final AccountRepository accounts;
  private final Clock clock;
  private final SecureRandom random = new SecureRandom();
  public TenantIntake(AccountRepository accounts, Clock clock) { this.accounts=accounts; this.clock=clock; }
  public record Code(String code, Instant expiresAt) {
    @Override public String toString() { return "Code[REDACTED]"; }
  }
  private String hash(String value) {
    try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8))); }
    catch (NoSuchAlgorithmException ex) { throw new IllegalStateException("SHA-256 unavailable"); }
  }
  @Transactional
  public Code issue(Actor actor) {
    if (actor.landlord()) throw new ApiFailure(403,"FORBIDDEN","Only tenants can create an intake code.");
    var user=em.find(UserRecord.class,actor.id(),LockModeType.PESSIMISTIC_WRITE);
    if (user==null || !user.toAccount().active()) throw ApiFailure.unauthenticated();
    if (accounts.manager(actor.id()).isPresent()) throw ApiFailure.state();
    byte[] bytes=new byte[24]; random.nextBytes(bytes);
    String value=Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    var record=em.find(IntakeCodeRecord.class,actor.id());
    boolean fresh=record==null;
    if(fresh) { record=new IntakeCodeRecord(); record.userId=actor.id(); }
    record.codeHash=hash(value); record.expiresAt=clock.instant().plus(Duration.ofMinutes(15)); record.consumedAt=null;
    if(fresh) em.persist(record);
    return new Code(value,record.expiresAt);
  }
  @Transactional
  public UUID accept(Actor landlord, String code) {
    landlord.requireLandlord();
    if(code==null || code.length()!=32) throw ApiFailure.invalid();
    var rows=em.createQuery("SELECT c FROM IntakeCodeRecord c WHERE c.codeHash=:hash",IntakeCodeRecord.class)
        .setParameter("hash",hash(code)).getResultList();
    if(rows.isEmpty()) throw ApiFailure.missing();
    var record=rows.get(0);
    // Serialize issuance and redemption using the same identity row lock.
    var user=em.find(UserRecord.class,record.userId,LockModeType.PESSIMISTIC_WRITE);
    em.refresh(record);
    if(!hash(code).equals(record.codeHash) || record.consumedAt!=null || !record.expiresAt.isAfter(clock.instant())) throw ApiFailure.missing();
    if(user==null || !user.toAccount().active() || user.toAccount().role()!=AccountRole.TENANT) throw ApiFailure.missing();
    if(accounts.manager(record.userId).isPresent() || !accounts.assignIfAbsent(record.userId,landlord.id())) throw ApiFailure.conflict();
    record.consumedAt=clock.instant();
    return record.userId;
  }
}
