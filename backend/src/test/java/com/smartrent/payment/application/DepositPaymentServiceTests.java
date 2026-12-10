package com.smartrent.payment.application;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.smartrent.contract.application.ContractAccess;
import com.smartrent.contract.application.ContractOperationQueries;
import com.smartrent.contract.domain.Contract;
import com.smartrent.coordination.application.CaseService;
import com.smartrent.identity.application.Actor;
import com.smartrent.identity.domain.AccountRole;
import com.smartrent.inventory.application.InventoryService;
import com.smartrent.payment.domain.PaymentRepository;
import com.smartrent.payment.domain.LandlordBankAccount;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;

class DepositPaymentServiceTests {
  final ContractAccess contracts = mock(ContractAccess.class);
  final ContractOperationQueries operations = mock(ContractOperationQueries.class);
  final InventoryService inventory = mock(InventoryService.class);
  final PaymentRepository payments = mock(PaymentRepository.class);
  final CaseService cases = mock(CaseService.class);
  final Actor tenant = new Actor(UUID.randomUUID(), AccountRole.TENANT);
  final UUID owner = UUID.randomUUID();
  final Contract contract = new Contract();
  final DepositPaymentService service = new DepositPaymentService(contracts, operations, inventory,
      payments, cases, Clock.fixed(Instant.parse("2026-12-10T04:00:00Z"), ZoneOffset.UTC));

  DepositPaymentServiceTests() {
    contract.id = UUID.randomUUID(); contract.status = "CONFIRMED";
    contract.depositAmount = 3200000L; contract.endDate = LocalDate.parse("2027-12-10");
    when(contracts.visible(contract.id, tenant)).thenReturn(contract);
    when(contracts.owner(contract.id)).thenReturn(owner);
  }

  @Test void missingBankNeverInventsRecipientOrReceipt() {
    var v = service.view(tenant, contract.id);
    assertThat(v.status()).isEqualTo("AWAITING_PAYMENT");
    assertThat(v.bankAccount()).isNull(); assertThat(v.qrImageDataUrl()).isNull();
    assertThat(v.receipt()).isNull();
    verifyNoInteractions(cases);
    verify(inventory, never()).recordDeposit(any(),any(),anyLong());
  }

  @Test void invalidLegacyBankFallsBackToManualDetailsWithoutRemoteCall() {
    var bank = new LandlordBankAccount(); bank.bankName = "Synthetic";
    bank.bankBin = "invalid"; bank.accountNumber = "123456789"; bank.accountHolderName = "SYNTHETIC";
    when(payments.findBankAccountByLandlord(owner)).thenReturn(bank);
    var v = service.view(tenant, contract.id);
    assertThat(v.bankAccount().accountNumber()).isEqualTo("123456789");
    assertThat(v.qrImageDataUrl()).isNull();
  }

  @Test void zeroUnspecifiedExpiredCancelledAndRenewalNeverSolicitPayment() {
    contract.depositAmount = 0L;
    assertThat(service.view(tenant,contract.id).status()).isEqualTo("NO_DEPOSIT");
    contract.depositAmount = null;
    assertThat(service.view(tenant,contract.id).status()).isEqualTo("UNSPECIFIED");
    contract.depositAmount = 3200000L; contract.endDate = LocalDate.parse("2026-12-09");
    assertThat(service.view(tenant,contract.id).status()).isEqualTo("NOT_PAYABLE");
    contract.endDate = LocalDate.parse("2027-12-10"); contract.status = "CANCELLED";
    assertThat(service.view(tenant,contract.id).status()).isEqualTo("NOT_PAYABLE");
    contract.status = "CONFIRMED";
    when(operations.renewal(contract.id)).thenReturn(Map.of("successor_id",contract.id));
    assertThat(service.view(tenant,contract.id).status()).isEqualTo("RENEWAL");
    assertThatThrownBy(() -> service.report(tenant,contract.id,UUID.randomUUID(),"",0L))
        .isInstanceOf(com.smartrent.shared.api.ApiFailure.class);
    verifyNoInteractions(payments,cases);
  }

  @Test void technicianCannotReadBankInstructions() {
    assertThatThrownBy(() -> service.view(new Actor(UUID.randomUUID(),AccountRole.TECHNICIAN),contract.id))
        .isInstanceOf(com.smartrent.shared.api.ApiFailure.class);
    verifyNoInteractions(contracts,payments);
  }
}
