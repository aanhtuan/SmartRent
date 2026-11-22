package com.smartrent.identity.persistence;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
@Entity @Table(name="tenant_intake_codes")
public class IntakeCodeRecord {
  @Id public UUID userId;
  public String codeHash;
  public Instant expiresAt;
  public Instant consumedAt;
}
