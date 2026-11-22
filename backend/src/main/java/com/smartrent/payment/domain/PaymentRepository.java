package com.smartrent.payment.domain;

import java.util.*;

public interface PaymentRepository {
  default boolean itemisedInvoiceExists(UUID contract,java.time.LocalDate period) { return false; }

  Payment find(UUID id, boolean lock);

  Payment findByReference(String reference);

  Payment save(Payment value);

  boolean outsideDates(UUID contract, java.time.LocalDate start, java.time.LocalDate end);

  List<Payment> visible(
      UUID actor, boolean landlord, UUID filter, String status, int offset, int limit);

  LandlordBankAccount findBankAccountByLandlord(UUID landlordUserId);

  LandlordBankAccount saveBankAccount(LandlordBankAccount account);
}
