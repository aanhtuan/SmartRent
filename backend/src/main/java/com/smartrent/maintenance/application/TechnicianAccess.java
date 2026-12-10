package com.smartrent.maintenance.application;

import com.smartrent.identity.application.Actor;
import com.smartrent.maintenance.domain.MaintenanceRepository;
import com.smartrent.maintenance.domain.TechnicianModels.*;
import com.smartrent.maintenance.persistence.TechnicianStore;
import com.smartrent.shared.api.ApiFailure;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Profile("!foundation-test")
public class TechnicianAccess {
  private final TechnicianStore store;
  private final MaintenanceRepository requests;
  public TechnicianAccess(TechnicianStore store,MaintenanceRepository requests) {this.store=store;this.requests=requests;}
  public Technician technician(Actor actor) {
    actor.requireTechnician();
    var t=store.forUser(actor.id());
    if(t==null)throw ApiFailure.missing();
    return t;
  }
  public boolean mediaVisible(Actor actor,UUID media,UUID uploader) {
    // A payment QR is private financial information, never tenant repair evidence.
    if(store.paymentQr(media))return actor.landlord() || actor.id().equals(uploader);
    return actor.landlord() || actor.id().equals(uploader) || !store.technicianUploader(uploader) || store.approvedEvidence(media);
  }
  public boolean evidenceLocked(UUID id) {return store.evidenceLocked(id);}

  @Transactional(readOnly=true)
  public Assignment assigned(Actor actor,UUID request,boolean write) {
    var t=technician(actor); var a=store.current(request); var m=requests.find(request,false);
    if(a==null || !a.technicianId().equals(t.id()) || m==null
        || !java.util.Set.of("PROCESSING","AWAITING_CONFIRMATION").contains(m.status))throw ApiFailure.missing();
    if(write && !m.status.equals("PROCESSING"))throw ApiFailure.state();
    return a;
  }
}
