package com.smartrent.identity.application;

public class ProvisioningConflictException extends RuntimeException {
  private static final long serialVersionUID = 1L;

  public ProvisioningConflictException(DevelopmentAccount slot) {
    super("Development account conflict for " + slot.name() + "; stored identity was preserved.");
  }
}
