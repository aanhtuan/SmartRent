package com.smartrent.identity.application;

import com.smartrent.identity.domain.*;
import com.smartrent.identity.persistence.UserRecord;
import com.smartrent.shared.api.ApiFailure;
import jakarta.persistence.*;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Public Identity use cases. Maintenance never reads or mutates identity tables. */
@Service
@Profile("!foundation-test")
public class TechnicianAccounts {
  private final AccountRepository accounts;
  private final PasswordEncoder passwords;
  private final org.springframework.context.ApplicationEventPublisher events;
  @PersistenceContext private EntityManager em;

  public TechnicianAccounts(AccountRepository accounts, PasswordEncoder passwords, org.springframework.context.ApplicationEventPublisher events) {
    this.events = events;
    this.accounts = accounts;
    this.passwords = passwords;
  }

  @Transactional
  public UUID create(Actor actor, String email, String password, String name, String phone) {
    actor.requireLandlord();
    if (email == null || email.length() > 320 || !email.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")
        || password == null || password.length() < 12 || password.length() > 1024) throw ApiFailure.invalid();
    String normalized = email.strip().toLowerCase(Locale.ROOT);
    accounts.acquireProvisioningLock();
    if (accounts.findByEmail(normalized).isPresent()) throw ApiFailure.conflict();
    UUID id = UUID.randomUUID();
    accounts.insert(new Account(id, normalized, passwords.encode(password), AccountRole.TECHNICIAN, true));
    var record = em.find(UserRecord.class, id);
    record.fullName = name;
    record.phoneNumber = phone;
    return id;
  }

  @Transactional
  public void disable(UUID id) {
    var user = em.find(UserRecord.class, id, LockModeType.PESSIMISTIC_WRITE);
    if (user == null || user.toAccount().role() != AccountRole.TECHNICIAN) throw ApiFailure.missing();
    user.deactivate();
    events.publishEvent(new AccountDisabled(id));
    em.flush();
  }
}
