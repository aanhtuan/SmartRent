package com.smartrent.aiintegration.application;

public class AiUnavailable extends RuntimeException {
  private static final long serialVersionUID = 1L;

  public AiUnavailable() {
    super("AI provider unavailable.");
  }
}
