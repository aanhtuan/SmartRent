package com.smartrent.shared.application;

import java.util.UUID;

/** Immutable in-process event. Persistence joins the business transaction; live delivery occurs after commit. */
public record BusinessNotice(UUID recipient, String type, String sourceType, UUID sourceId) {}
