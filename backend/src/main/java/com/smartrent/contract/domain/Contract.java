package com.smartrent.contract.domain;

import java.time.*;
import java.util.UUID;

/** Internal domain data, never a JPA entity or an HTTP request. */
public class Contract {
  public Instant landlordHandoverAt;
  public Instant tenantHandoverAt;
  public Instant activationAt;
  public boolean legacyActivation;
  public Integer paymentDay;
  public String terms;
  public Long monthlyRent;
  public Long depositAmount;
  public UUID id;
  public UUID tenantProfileId;
  public UUID roomId;
  public LocalDate startDate;
  public LocalDate endDate;
  public String status;
  public String tenantSignature;
  public Instant tenantSignedAt;
  public String landlordSignature;
  public Instant landlordSignedAt;
  public Instant createdAt;
  public Instant updatedAt;
}
