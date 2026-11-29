package com.smartrent.maintenance.application;

import com.smartrent.room.application.RoomAccess;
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
public class MaintenanceConfirmationReminders implements ReminderSource {
  @PersistenceContext EntityManager em;
  private final RoomAccess rooms;
  private final TenantAccess tenants;
  private final Clock clock;

  public MaintenanceConfirmationReminders(RoomAccess r, TenantAccess t, Clock c) {
    rooms = r;
    tenants = t;
    clock = c;
  }

  protected boolean followup() {
    return false;
  }

  @Transactional(readOnly = true)
  public List<Candidate> candidates(LocalDate day, UUID after, int limit) {
    List<?> rows =
        em.createNativeQuery(
                "SELECT m.id,m.room_id,m.tenant_profile_id,COALESCE((SELECT max(h.created_at) FROM"
                    + " maintenance_status_history h WHERE h.request_id=m.id AND"
                    + " h.status='AWAITING_CONFIRMATION'),m.updated_at) AS awaiting_at FROM"
                    + " maintenance_requests m WHERE m.status='AWAITING_CONFIRMATION' AND"
                    + " COALESCE((SELECT max(h.created_at) FROM maintenance_status_history h WHERE"
                    + " h.request_id=m.id AND h.status='AWAITING_CONFIRMATION'),m.updated_at)<=:cut"
                    + " AND (CAST(:after AS uuid) IS NULL OR id>CAST(:after AS uuid)) ORDER BY id"
                    + " LIMIT :limit")
            .setParameter("cut", clock.instant().minusSeconds(followup() ? 172800 : 86400))
            .setParameter("after", after)
            .setParameter("limit", Math.min(100, Math.max(1, limit)))
            .getResultList();
    return rows.stream()
        .map(Object[].class::cast)
        .map(
            x -> {
              Instant at =
                  x[3] instanceof Instant i
                      ? i
                      : x[3] instanceof java.time.OffsetDateTime o
                          ? o.toInstant()
                          : ((java.sql.Timestamp) x[3]).toInstant();
              boolean overdue = followup();
              return new Candidate(
                  (UUID) x[0],
                  "maintenance_request",
                  "MAINTENANCE_UPDATED",
                  (overdue ? "FOLLOWUP_48H:" : "CONFIRM_24H:") + at,
                  at.atZone(ZoneOffset.UTC).toLocalDate(),
                  List.of(overdue ? rooms.owner((UUID) x[1]) : tenants.user((UUID) x[2])),
                  overdue
                      ? "Yêu cầu đã chờ người thuê xác nhận trên 48 giờ. Chủ trọ cần theo dõi."
                      : "Vui lòng kiểm tra kết quả sửa chữa và xác nhận hoặc yêu cầu xử lý tiếp.");
            })
        .toList();
  }
}
