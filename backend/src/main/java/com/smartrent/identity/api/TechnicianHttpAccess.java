package com.smartrent.identity.api;

/** Fail-closed boundary: a third role must never fall through legacy tenant branches. */
final class TechnicianHttpAccess {
  private TechnicianHttpAccess() {}
  static boolean allowed(String method,String path) {
    if (method.equals("GET")) return path.equals("/api/users/me")
        || path.equals("/api/users/profile") || path.equals("/api/runtime-capabilities")
        || path.equals("/api/technician-repair-payments")
        || path.matches("/api/technician-jobs(?:/[0-9a-fA-F-]{36}(?:/work-reports)?)?")
        || path.matches("/api/notifications(?:/[0-9a-fA-F-]{36}|/stream)?")
        || path.matches("/api/media(?:/[0-9a-fA-F-]{36})?");
    if (method.equals("PUT")) return path.equals("/api/users/profile");
    if (method.equals("PATCH")) return path.matches("/api/notifications/[0-9a-fA-F-]{36}(?:/read|/unread)?");
    if (method.equals("POST")) return path.equals("/api/auth/change-password")
        || path.equals("/api/media/upload")
        || path.matches("/api/technician-jobs/[0-9a-fA-F-]{36}/work-reports")
        || path.matches("/api/notifications/[0-9a-fA-F-]{36}/(?:read|unread)");
    return false;
  }
}
