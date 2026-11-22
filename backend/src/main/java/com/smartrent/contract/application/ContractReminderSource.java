package com.smartrent.contract.application;
import com.smartrent.shared.application.ReminderSource;
import com.smartrent.tenant.application.TenantAccess;
import jakarta.persistence.*;
import java.time.*;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
@Service
@Profile("!foundation-test")
public class ContractReminderSource implements ReminderSource {
 @PersistenceContext private EntityManager em;
 private final ContractAccess contracts;private final TenantAccess tenants;
 public ContractReminderSource(ContractAccess contracts,TenantAccess tenants){this.contracts=contracts;this.tenants=tenants;}
 @Transactional(readOnly=true)
 public List<Candidate> candidates(LocalDate today,UUID after,int limit) {
  @SuppressWarnings("unchecked") List<UUID> ids=em.createNativeQuery("SELECT id FROM contracts WHERE status='ACTIVE' AND end_date>=:today AND end_date<=:soon AND (CAST(:after AS uuid) IS NULL OR id>CAST(:after AS uuid)) ORDER BY id LIMIT :limit",UUID.class).setParameter("today",today).setParameter("soon",today.plusDays(30)).setParameter("after",after).setParameter("limit",Math.max(1,Math.min(limit,100))).getResultList();
  return ids.stream().map(id->{var c=contracts.internal(id);return new Candidate(id,"contract","CONTRACT_EVENT","EXPIRING",c.endDate,List.of(contracts.owner(id),tenants.user(c.tenantProfileId)),"Hợp đồng sắp hết hạn trong 30 ngày. Vui lòng kiểm tra kế hoạch gia hạn hoặc trả phòng.");}).toList();
 }
}
