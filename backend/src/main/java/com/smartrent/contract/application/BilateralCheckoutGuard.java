package com.smartrent.contract.application;

import com.smartrent.contract.domain.Contract;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("!foundation-test")
class BilateralCheckoutGuard implements ContractSettlementGuard {
  private final ContractOperationQueries operations;

  BilateralCheckoutGuard(ContractOperationQueries o) {
    operations = o;
  }

  public void ensureSettled(Contract c) {
    operations.ensureEnded(c);
  }
}
