package com.smartrent.inventory.application;
import com.smartrent.contract.application.ContractSettlementGuard;
import com.smartrent.contract.domain.Contract;
import com.smartrent.inventory.domain.InventoryRepository;
import com.smartrent.shared.api.ApiFailure;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
@Component
@Profile("!foundation-test")
class DepositSettlementGuard implements ContractSettlementGuard {
 private final InventoryRepository repo;
 DepositSettlementGuard(InventoryRepository repo){this.repo=repo;}
 public void ensureSettled(Contract c){var d=repo.findDepositByContractId(c.id).orElse(null);if((d!=null&&"HELD".equals(d.status)&&d.amount>0)||(d==null&&c.depositAmount!=null&&c.depositAmount>0))throw new ApiFailure(422,"UNSETTLED_DEPOSIT","Review and resolve the deposit before ending the contract.");}
}
