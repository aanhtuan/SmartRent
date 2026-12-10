package com.smartrent.maintenance.persistence;

import com.smartrent.maintenance.domain.TechnicianModels.*;
import java.sql.*;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@Profile("!foundation-test")
public class TechnicianStore {
  private final JdbcTemplate sql;
  public TechnicianStore(JdbcTemplate sql) { this.sql = sql; }

  // All roster/assignment/report commands acquire the same owner lock before room locks.
  public void lockOwner(UUID owner) {
    sql.queryForList("SELECT pg_advisory_xact_lock(hashtextextended(?, 32001))", owner.toString());
  }
  private Technician mapTechnician(ResultSet r, int n) throws SQLException {
    return new Technician(r.getObject("id",UUID.class), r.getObject("user_id",UUID.class),
        r.getObject("landlord_id",UUID.class), r.getString("full_name"), r.getString("phone_number"),
        r.getBoolean("is_active"), r.getLong("revision"), r.getTimestamp("created_at").toInstant());
  }
  private Assignment mapAssignment(ResultSet r, int n) throws SQLException {
    var ended = r.getTimestamp("ended_at");
    return new Assignment(r.getObject("id",UUID.class), r.getObject("request_id",UUID.class),
        r.getObject("technician_id",UUID.class), r.getString("instructions"), r.getObject("assigned_by",UUID.class),
        r.getTimestamp("created_at").toInstant(), ended == null ? null : ended.toInstant());
  }
  public Technician technician(UUID id) {
    return sql.query("SELECT * FROM maintenance_technicians WHERE id=?",this::mapTechnician,id).stream().findFirst().orElse(null);
  }
  public Technician forUser(UUID user) {
    return sql.query("SELECT * FROM maintenance_technicians WHERE user_id=? AND is_active",this::mapTechnician,user).stream().findFirst().orElse(null);
  }
  public List<Technician> roster(UUID owner,int offset,int size) {
    return sql.query("SELECT * FROM maintenance_technicians WHERE landlord_id=? ORDER BY created_at,id LIMIT ? OFFSET ?",this::mapTechnician,owner,size,offset);
  }
  public Technician create(UUID user,UUID owner,String name,String phone) {
    UUID id=UUID.randomUUID();
    sql.update("INSERT INTO maintenance_technicians(id,user_id,landlord_id,full_name,phone_number) VALUES(?,?,?,?,?)",id,user,owner,name,phone);
    return technician(id);
  }
  public void disable(UUID id) { sql.update("UPDATE maintenance_technicians SET is_active=false,revision=revision+1 WHERE id=?",id); }
  public Assignment assignment(UUID id) {
    return sql.query("SELECT * FROM maintenance_assignments WHERE id=?",this::mapAssignment,id).stream().findFirst().orElse(null);
  }
  public Assignment current(UUID request) {
    return sql.query("SELECT * FROM maintenance_assignments WHERE request_id=? AND ended_at IS NULL",this::mapAssignment,request).stream().findFirst().orElse(null);
  }
  public List<UUID> jobs(UUID technician,int offset,int size) {
    return sql.queryForList("SELECT a.request_id FROM maintenance_assignments a JOIN maintenance_requests m ON m.id=a.request_id WHERE a.technician_id=? AND a.ended_at IS NULL AND m.status IN ('PROCESSING','AWAITING_CONFIRMATION') ORDER BY a.created_at DESC,a.id LIMIT ? OFFSET ?",UUID.class,technician,size,offset);
  }
  public List<UUID> currentRequests(UUID technician) {
    return sql.queryForList("SELECT request_id FROM maintenance_assignments WHERE technician_id=? AND ended_at IS NULL ORDER BY request_id",UUID.class,technician);
  }
  public void end(UUID request) { sql.update("UPDATE maintenance_assignments SET ended_at=CURRENT_TIMESTAMP WHERE request_id=? AND ended_at IS NULL",request); }
  public Assignment assign(UUID request,UUID technician,UUID owner,String instructions) {
    UUID id=UUID.randomUUID();
    sql.update("INSERT INTO maintenance_assignments(id,request_id,technician_id,assigned_by,instructions) VALUES(?,?,?,?,?)",id,request,technician,owner,instructions);
    return assignment(id);
  }
  private Report mapReport(ResultSet r,int n) throws SQLException {
    var reviewed=r.getTimestamp("reviewed_at");
    return new Report(r.getObject("id",UUID.class),r.getObject("assignment_id",UUID.class),r.getObject("author_id",UUID.class),
        r.getString("kind"),r.getString("description"),r.getTimestamp("created_at").toInstant(),
        r.getString("decision"),r.getString("review_reason"),reviewed==null?null:reviewed.toInstant(), java.util.Arrays.asList((UUID[])r.getArray("media_ids").getArray()),
        r.getObject("repair_amount",Long.class),r.getObject("payment_qr_media_id",UUID.class));
  }
  private static final String REPORTS="SELECT r.*,ARRAY(SELECT media_id FROM maintenance_report_media WHERE report_id=r.id ORDER BY media_id) AS media_ids,v.decision,v.reason AS review_reason,v.created_at AS reviewed_at FROM maintenance_work_reports r LEFT JOIN maintenance_report_reviews v ON v.report_id=r.id ";
  public Report report(UUID id) { return sql.query(REPORTS+"WHERE r.id=?",this::mapReport,id).stream().findFirst().orElse(null); }
  public List<Report> reports(UUID request,UUID assignment,int offset,int size) {
    return sql.query(REPORTS+"JOIN maintenance_assignments a ON a.id=r.assignment_id WHERE a.request_id=? AND (?::uuid IS NULL OR a.id=?) ORDER BY r.created_at DESC,r.id DESC LIMIT ? OFFSET ?",this::mapReport,request,assignment,assignment,size,offset);
  }
  public Report addReport(UUID assignment,UUID actor,String kind,String description,Long amount,UUID qr) {
    UUID id=UUID.randomUUID();
    sql.update("INSERT INTO maintenance_work_reports(id,assignment_id,author_id,kind,description,repair_amount,payment_qr_media_id) VALUES(?,?,?,?,?,?,?)",id,assignment,actor,kind,description,amount,qr);
    return report(id);
  }
  public void attach(UUID report,UUID media) {sql.update("INSERT INTO maintenance_report_media(report_id,media_id) VALUES(?,?)",report,media);}
  public boolean technicianUploader(UUID user) {
    return Boolean.TRUE.equals(sql.queryForObject("SELECT EXISTS(SELECT 1 FROM maintenance_technicians WHERE user_id=?)",Boolean.class,user));
  }
  public boolean approvedEvidence(UUID media) {
    return Boolean.TRUE.equals(sql.queryForObject("SELECT EXISTS(SELECT 1 FROM maintenance_report_media m JOIN maintenance_report_reviews r ON r.report_id=m.report_id WHERE m.media_id=? AND r.decision='APPROVED')",Boolean.class,media));
  }
  public boolean paymentQr(UUID media) {return Boolean.TRUE.equals(sql.queryForObject("SELECT EXISTS(SELECT 1 FROM maintenance_work_reports WHERE payment_qr_media_id=?)",Boolean.class,media));}
  public boolean reportEvidence(UUID media) {return Boolean.TRUE.equals(sql.queryForObject("SELECT EXISTS(SELECT 1 FROM maintenance_report_media WHERE media_id=?)",Boolean.class,media));}
  public boolean evidenceLocked(UUID media) {return paymentQr(media) || reportEvidence(media);}
  public java.util.List<UUID> media(UUID report) {return sql.queryForList("SELECT media_id FROM maintenance_report_media WHERE report_id=? ORDER BY media_id",UUID.class,report);}
  public void review(UUID id,UUID reviewer,String decision,String reason,UUID confirmationHistory) {
    sql.update("INSERT INTO maintenance_report_reviews(report_id,reviewer_id,decision,reason,confirmation_history_id) VALUES(?,?,?,?,?)",id,reviewer,decision,reason,confirmationHistory);
  }
  public UUID confirmationHistory(UUID report) {
    return sql.queryForObject("SELECT confirmation_history_id FROM maintenance_report_reviews WHERE report_id=?",UUID.class,report);
  }
  public List<Report> quotes(UUID request,int offset,int size) {
    return sql.query(REPORTS+"JOIN maintenance_assignments a ON a.id=r.assignment_id WHERE a.request_id=? AND r.repair_amount IS NOT NULL ORDER BY r.created_at DESC,r.id DESC LIMIT ? OFFSET ?",this::mapReport,request,size,offset);
  }
  public List<Report> technicianQuotes(UUID actor,int offset,int size) {
    return sql.query(REPORTS+"WHERE r.author_id=? AND r.repair_amount IS NOT NULL ORDER BY r.created_at DESC,r.id DESC LIMIT ? OFFSET ?",this::mapReport,actor,size,offset);
  }
  public UUID receipt(UUID actor,UUID key,String digest) {
    var rows=sql.queryForList("SELECT request_digest,result_id FROM maintenance_technician_commands WHERE actor_id=? AND submission_key=?",actor,key);
    if(rows.isEmpty())return null;
    if(!digest.equals(rows.getFirst().get("request_digest")))throw com.smartrent.shared.api.ApiFailure.conflict();
    return (UUID)rows.getFirst().get("result_id");
  }
  public void receipt(UUID actor,UUID key,String digest,UUID result) {
    sql.update("INSERT INTO maintenance_technician_commands(actor_id,submission_key,request_digest,result_id) VALUES(?,?,?,?)",actor,key,digest,result);
  }
}
