package com.smartrent.identity.api;
import com.smartrent.identity.application.*;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.*;
// Retired by the internal-only baseline; source retained for historical reference. @Profile("!foundation-test")
public class TenantIntakeController {
  private final TenantIntake intake;
  public TenantIntakeController(TenantIntake intake) { this.intake=intake; }
  @PostMapping("/api/users/me/intake-code")
  Object issue() { return intake.issue(Actor.current()); }
}
