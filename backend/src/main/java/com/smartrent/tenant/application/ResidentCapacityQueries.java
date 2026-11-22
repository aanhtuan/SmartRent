package com.smartrent.tenant.application;
import com.smartrent.room.application.RoomCapacityQueries;
import jakarta.persistence.*;
import java.time.*;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
@Service
@Profile("!foundation-test")
public class ResidentCapacityQueries implements RoomCapacityQueries {
 @PersistenceContext private EntityManager em;private final Clock clock;
 public ResidentCapacityQueries(Clock clock){this.clock=clock;}
 @Transactional(readOnly=true)
 @SuppressWarnings("unchecked")
 public Map<UUID,Integer> currentCounts(Collection<UUID> rooms){
  if(rooms.isEmpty())return Map.of();var today=LocalDate.now(clock);
  List<Object[]> rows=em.createNativeQuery("SELECT c.room_id,1+count(r.id) FROM contracts c LEFT JOIN contract_residents r ON r.contract_id=c.id AND r.move_in<=:today AND (r.move_out IS NULL OR r.move_out>:today) WHERE c.room_id IN (:rooms) AND c.status='ACTIVE' AND c.start_date<=:today AND c.end_date>=:today GROUP BY c.id,c.room_id").setParameter("today",today).setParameter("rooms",rooms).getResultList();
  var result=new HashMap<UUID,Integer>();for(var r:rows)result.put((UUID)r[0],((Number)r[1]).intValue());return result;
 }
 @Transactional(readOnly=true)
 public int requiredCapacity(UUID room){return ((Number)em.createNativeQuery("SELECT COALESCE(max(1+(SELECT count(*) FROM contract_residents r WHERE r.contract_id=c.id AND r.move_out IS NULL)),0) FROM contracts c WHERE c.room_id=:room AND c.status IN ('DRAFT','PENDING_CONFIRMATION','CONFIRMED','ACTIVE') AND c.end_date>=:today").setParameter("room",room).setParameter("today",LocalDate.now(clock)).getSingleResult()).intValue();}
}
