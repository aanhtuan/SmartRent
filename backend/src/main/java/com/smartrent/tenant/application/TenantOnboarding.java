package com.smartrent.tenant.application;

import com.smartrent.identity.application.*;
import com.smartrent.tenant.domain.Tenant;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Account and profile succeed or roll back together through public module use cases. */
@Service
@Profile("!foundation-test")
public class TenantOnboarding {
  private final TenantAccountProvisioning accounts;
  private final TenantService tenants;

  public TenantOnboarding(TenantAccountProvisioning accounts, TenantService tenants) {
    this.accounts = accounts;
    this.tenants = tenants;
  }

  @Transactional
  public Tenant create(Actor actor, String email, String password, String name, String phone) {
    actor.requireLandlord();
    return tenants.create(actor, accounts.create(actor, email, password), name, phone);
  }
}
