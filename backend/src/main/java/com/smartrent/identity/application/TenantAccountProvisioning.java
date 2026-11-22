package com.smartrent.identity.application;

import com.smartrent.identity.domain.*;
import com.smartrent.shared.api.ApiFailure;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Identity use case for landlord-issued internal accounts. Never exposes credentials. */
@Service
@Profile("!foundation-test")
public class TenantAccountProvisioning {
  private final AccountRepository accounts;
  private final PasswordEncoder passwords;

  public TenantAccountProvisioning(AccountRepository accounts, PasswordEncoder passwords) {
    this.accounts = accounts;
    this.passwords = passwords;
  }

  @Transactional
  public UUID create(Actor actor, String email, String password) {
    actor.requireLandlord();
    if (email == null || email.isBlank() || email.length() > 320
        || !email.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")
        || password == null || password.length() < 12 || password.length() > 1024)
      throw ApiFailure.invalid();
    String normalized = email.strip().toLowerCase(Locale.ROOT);
    if (accounts.findByEmail(normalized).isPresent()) throw ApiFailure.conflict();
    var account = new Account(UUID.randomUUID(), normalized, passwords.encode(password), AccountRole.TENANT, true);
    accounts.insert(account);
    if (!accounts.assignIfAbsent(account.id(), actor.id())) throw ApiFailure.conflict();
    return account.id();
  }
}
