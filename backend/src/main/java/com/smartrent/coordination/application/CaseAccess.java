package com.smartrent.coordination.application;

import com.smartrent.contract.application.ContractAccess;
import com.smartrent.identity.application.Actor;
import com.smartrent.maintenance.application.MaintenanceQueries;
import com.smartrent.payment.application.InvoiceService;
import com.smartrent.room.application.RoomAccess;
import com.smartrent.shared.api.ApiFailure;
import com.smartrent.tenant.application.TenantAccess;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

@Service
@Profile("!foundation-test")
public class CaseAccess {
  private final ContractAccess contracts;
  private final MaintenanceQueries maintenance;
  private final InvoiceService invoices;
  private final RoomAccess rooms;
  private final TenantAccess tenants;

  public CaseAccess(
      ContractAccess c, MaintenanceQueries m, InvoiceService i, RoomAccess r, TenantAccess t) {
    contracts = c;
    maintenance = m;
    invoices = i;
    rooms = r;
    tenants = t;
  }

  public record Participants(UUID landlord, UUID tenant) {
    public UUID other(Actor a) {
      return a.landlord() ? tenant : landlord;
    }
  }

  public Participants visible(Actor a, String type, UUID id) {
    a.requireRentalRole();
    if (type == null || id == null) throw ApiFailure.invalid();
    if (type.equals("maintenance_request")) {
      var m = maintenance.visible(id, a);
      return new Participants(rooms.owner(m.roomId), tenants.user(m.tenantProfileId));
    }
    UUID contract = id;
    if (type.equals("invoice")) contract = (UUID) invoices.view(id, a).get("contract_id");
    else if (!type.equals("contract")) throw ApiFailure.invalid();
    var c = contracts.visible(contract, a);
    return new Participants(contracts.owner(c.id), tenants.user(c.tenantProfileId));
  }
}
