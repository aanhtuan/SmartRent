package com.smartrent.maintenance.application;

import com.smartrent.room.application.RoomAccess;
import com.smartrent.tenant.application.TenantAccess;
import java.time.Clock;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

@Service
@Profile("!foundation-test")
public class MaintenanceFollowupReminders extends MaintenanceConfirmationReminders {
  public MaintenanceFollowupReminders(RoomAccess r, TenantAccess t, Clock c) {
    super(r, t, c);
  }

  @Override
  protected boolean followup() {
    return true;
  }
}
