package com.smartrent.aiintegration.application;

public class AiInvalid extends RuntimeException {
  private static final long serialVersionUID = 1L;

  public AiInvalid() {
    super("AI provider output invalid.");
  }
}
