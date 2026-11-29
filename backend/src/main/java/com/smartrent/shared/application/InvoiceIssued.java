package com.smartrent.shared.application;
import com.smartrent.identity.application.Actor;
import java.util.UUID;
/** Published synchronously inside the authorized issue transaction. */
public record InvoiceIssued(Actor actor, UUID contractId, UUID invoiceId, java.time.LocalDate billingPeriod) {}
