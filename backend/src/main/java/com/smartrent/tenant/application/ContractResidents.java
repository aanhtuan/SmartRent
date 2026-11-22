package com.smartrent.tenant.application;
import com.smartrent.contract.application.ContractAccess;
import com.smartrent.identity.application.Actor;
import com.smartrent.room.application.RoomAccess;
import com.smartrent.shared.api.ApiFailure;
import com.smartrent.shared.application.Inputs;
import jakarta.persistence.*;
import java.time.*;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
@Service
@Profile("!foundation-test")
public class ContractResidents {
 @PersistenceContext private EntityManager em;
 private final ContractAccess contracts;private final RoomAccess rooms;private final Clock clock;
 public ContractResidents(ContractAccess contracts,RoomAccess rooms,Clock clock){this.contracts=contracts;this.rooms=rooms;this.clock=clock;}
 public record Resident(UUID id,String fullName,String phoneNumber,LocalDate moveIn,LocalDate moveOut) {}
 @Transactional(readOnly=true)
 public List<Resident> list(Actor actor,UUID id){contracts.visible(id,actor);return listInternal(id);}
 @SuppressWarnings("unchecked")
 private List<Resident> listInternal(UUID id){List<Object[]> rows=em.createNativeQuery("SELECT id,full_name,phone_number,move_in,move_out FROM contract_residents WHERE contract_id=:id ORDER BY move_in,id").setParameter("id",id).setMaxResults(1000).getResultList();return rows.stream().map(r->new Resident((UUID)r[0],(String)r[1],(String)r[2],((java.sql.Date)r[3]).toLocalDate(),r[4]==null?null:((java.sql.Date)r[4]).toLocalDate())).toList();}
 @Transactional
 public Resident add(Actor actor,UUID id,String name,String phone,LocalDate moveIn){
  actor.requireLandlord();var c=contracts.lockOwned(id,actor);var room=rooms.owned(c.roomId,actor);
  if(Set.of("TERMINATED","EXPIRED","CANCELLED").contains(c.status)||c.endDate.isBefore(LocalDate.now(clock)))throw ApiFailure.state();
  name=Inputs.text(name,200);Inputs.phone(phone);
  if(moveIn==null||moveIn.isBefore(c.startDate)||moveIn.isAfter(c.endDate))throw ApiFailure.invalid();
  long open=listInternal(id).stream().filter(r->r.moveOut()==null).count();
  if(room.maxOccupants!=null&&open+2>room.maxOccupants)throw new ApiFailure(422,"ROOM_CAPACITY","The room has reached its configured occupant limit.");
  UUID member=UUID.randomUUID();
  em.createNativeQuery("INSERT INTO contract_residents(id,contract_id,full_name,phone_number,move_in,created_by) VALUES(:id,:contract,:name,:phone,:moveIn,:actor)").setParameter("id",member).setParameter("contract",id).setParameter("name",name).setParameter("phone",phone).setParameter("moveIn",moveIn).setParameter("actor",actor.id()).executeUpdate();
  return new Resident(member,name,phone,moveIn,null);
 }
 @Transactional
 public void moveOut(Actor actor,UUID id,UUID member,LocalDate date){
  actor.requireLandlord();var c=contracts.lockOwned(id,actor);var r=listInternal(id).stream().filter(x->x.id().equals(member)).findFirst().orElseThrow(ApiFailure::missing);
  if(r.moveOut()!=null)throw ApiFailure.state();
  if(date==null||date.isBefore(r.moveIn())||date.isAfter(LocalDate.now(clock))||date.isAfter(c.endDate))throw ApiFailure.invalid();
  em.createNativeQuery("UPDATE contract_residents SET move_out=:date WHERE id=:id AND contract_id=:contract").setParameter("date",date).setParameter("id",member).setParameter("contract",id).executeUpdate();
 }
 @Transactional public void closeForCheckout(Actor actor,UUID id,LocalDate date){
  actor.requireLandlord();contracts.lockOwned(id,actor);
  if(listInternal(id).stream().anyMatch(r->r.moveOut()==null&&r.moveIn().isAfter(date)))throw ApiFailure.state();
  em.createNativeQuery("UPDATE contract_residents SET move_out=:date WHERE contract_id=:id AND (move_out IS NULL OR move_out>:date)").setParameter("id",id).setParameter("date",date).executeUpdate();
 }
 @Transactional public void continueForRenewal(Actor actor,UUID previous,UUID successor){
  actor.requireLandlord();var old=contracts.lockOwned(previous,actor);var next=contracts.lockOwned(successor,actor);
  if(!old.roomId.equals(next.roomId)||!old.tenantProfileId.equals(next.tenantProfileId)||!next.startDate.equals(old.endDate.plusDays(1))||!listInternal(successor).isEmpty())throw ApiFailure.state();
  var current=listInternal(previous).stream().filter(r->r.moveOut()==null||r.moveOut().isAfter(old.endDate)).toList();
  for(var resident:current){
   em.createNativeQuery("INSERT INTO contract_residents(id,contract_id,full_name,phone_number,move_in,created_by) VALUES(:id,:contract,:name,:phone,:date,:actor)").setParameter("id",UUID.randomUUID()).setParameter("contract",successor).setParameter("name",resident.fullName()).setParameter("phone",resident.phoneNumber()).setParameter("date",next.startDate).setParameter("actor",actor.id()).executeUpdate();
  }
  closeForCheckout(actor,previous,old.endDate);
 }

}
