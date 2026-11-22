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
 private final com.smartrent.contract.application.ContractAccess contracts;private final com.smartrent.payment.application.InvoiceService invoices;
 private final MaintenanceQueries maintenance;private final RoomAccess rooms;private final PropertyAccess properties;
 public MediaAccess(MaintenanceQueries maintenance,RoomAccess rooms,PropertyAccess properties,com.smartrent.contract.application.ContractAccess contracts,com.smartrent.payment.application.InvoiceService invoices){this.contracts=contracts;this.invoices=invoices;this.maintenance=maintenance;this.rooms=rooms;this.properties=properties;}
 public void target(Actor actor,String type,UUID id,boolean write) {
  if(id==null||type==null)throw ApiFailure.invalid();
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
