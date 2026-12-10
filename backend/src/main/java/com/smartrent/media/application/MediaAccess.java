package com.smartrent.media.application;
import com.smartrent.identity.application.Actor;
import com.smartrent.maintenance.application.MaintenanceQueries;
import com.smartrent.property.application.PropertyAccess;
import com.smartrent.room.application.RoomAccess;
import com.smartrent.shared.api.ApiFailure;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
@Service
@Profile("!foundation-test")
public class MediaAccess {
 private final com.smartrent.maintenance.application.TechnicianAccess technicians;
 private final com.smartrent.contract.application.ContractAccess contracts;private final com.smartrent.payment.application.InvoiceService invoices;
 private final MaintenanceQueries maintenance;private final RoomAccess rooms;private final PropertyAccess properties;
 public MediaAccess(MaintenanceQueries maintenance,RoomAccess rooms,PropertyAccess properties,com.smartrent.contract.application.ContractAccess contracts,com.smartrent.payment.application.InvoiceService invoices,com.smartrent.maintenance.application.TechnicianAccess technicians){this.technicians=technicians;this.contracts=contracts;this.invoices=invoices;this.maintenance=maintenance;this.rooms=rooms;this.properties=properties;}
 public boolean visible(Actor actor,com.smartrent.media.domain.MediaFile file) {
  return !"MAINTENANCE".equals(file.targetType) || technicians.mediaVisible(actor,file.id,file.uploaderUserId);
 }
 public void deletable(UUID media) {
  if(technicians.evidenceLocked(media))throw new ApiFailure(422,"INVALID_STATE","Submitted repair evidence is immutable.");
 }
 public void target(Actor actor,String type,UUID id,boolean write) {
  if(id==null||type==null)throw ApiFailure.invalid();
  if(actor.technician()) {
   if(!type.equals("MAINTENANCE"))throw new ApiFailure(403,"FORBIDDEN","Access denied.");
   technicians.assigned(actor,id,write);
   return;
  }
  actor.requireRentalRole();
  switch(type){
   case "CONTRACT" -> contracts.visible(id,actor);
   case "INVOICE" -> invoices.view(id,actor);
   case "MAINTENANCE" -> maintenance.visible(id,actor);
   case "ROOM" -> {if(write)rooms.owned(id,actor);else rooms.visible(id,actor);}
   case "PROPERTY" -> properties.owned(id,actor);
   default -> throw ApiFailure.invalid();
  }
 }
}
