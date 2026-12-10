package com.smartrent.maintenance.application;

import com.smartrent.identity.application.*;
import com.smartrent.maintenance.domain.TechnicianModels.Technician;
import com.smartrent.maintenance.persistence.TechnicianStore;
import com.smartrent.shared.api.*;
import com.smartrent.shared.application.Inputs;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Profile("!foundation-test")
public class TechnicianRoster {
  private final TechnicianStore store;
  private final TechnicianAccounts accounts;
  public TechnicianRoster(TechnicianStore store, TechnicianAccounts accounts) {
    this.store=store; this.accounts=accounts;
  }
  @Transactional(readOnly=true)
  public PageResponse<Technician> list(Actor actor,int page,int size) {
    actor.requireLandlord();
    return new PageResponse<>(store.roster(actor.id(),PageResponse.offset(page,size),size),page,size);
  }
  @Transactional
  public Technician provision(Actor actor,String email,String password,String name,String phone) {
    actor.requireLandlord(); Inputs.text(name,200);
    if(phone!=null && phone.length()>30)throw ApiFailure.invalid();
    store.lockOwner(actor.id());
    UUID user=accounts.create(actor,email,password,name.strip(),phone);
    return store.create(user,actor.id(),name.strip(),phone);
  }
  public Technician owned(Actor actor,UUID id) {
    actor.requireLandlord(); var t=store.technician(id);
    if(t==null || !t.landlordId().equals(actor.id()))throw ApiFailure.missing();
    return t;
  }
  @Transactional
  public Technician disable(Actor actor,UUID id,Long revision) {
    actor.requireLandlord(); store.lockOwner(actor.id()); var t=owned(actor,id);
    if(revision==null)throw ApiFailure.invalid();
    if(!t.isActive() && revision+1==t.revision())return t;
    if(revision!=t.revision())throw ApiFailure.conflict();
    if(!t.isActive())return t;
    accounts.disable(t.userId());
    store.disable(id);
    // End assignments without changing the request status; owner sees it as unassigned.
    for(var request:store.currentRequests(id))store.end(request);
    return store.technician(id);
  }
}
