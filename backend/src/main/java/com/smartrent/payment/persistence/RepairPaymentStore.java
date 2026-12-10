package com.smartrent.payment.persistence;

import com.smartrent.payment.domain.RepairPaymentReceipt;
import java.sql.*;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@Profile("!foundation-test")
public class RepairPaymentStore {
  private final JdbcTemplate sql;
  public RepairPaymentStore(JdbcTemplate sql) {this.sql=sql;}
  private RepairPaymentReceipt map(ResultSet r,int n) throws SQLException {
    return new RepairPaymentReceipt(r.getObject("report_id",UUID.class),r.getObject("request_id",UUID.class),
        r.getObject("paid_by",UUID.class),r.getObject("technician_user_id",UUID.class),r.getLong("amount"),
        r.getString("transfer_reference"),r.getString("note"),r.getObject("submission_key",UUID.class),
        r.getString("request_digest"),r.getTimestamp("paid_at").toInstant());
  }
  public RepairPaymentReceipt find(UUID report) {
    return sql.query("SELECT * FROM repair_payment_receipts WHERE report_id=?",this::map,report).stream().findFirst().orElse(null);
  }
  public RepairPaymentReceipt receipt(UUID actor,UUID key) {
    return sql.query("SELECT * FROM repair_payment_receipts WHERE paid_by=? AND submission_key=?",this::map,actor,key).stream().findFirst().orElse(null);
  }
  public void insert(UUID report,UUID request,UUID actor,UUID technician,long amount,String reference,
      String note,UUID key,String digest) {
    sql.update("INSERT INTO repair_payment_receipts(report_id,request_id,paid_by,technician_user_id,amount,transfer_reference,note,submission_key,request_digest) VALUES(?,?,?,?,?,?,?,?,?)",
        report,request,actor,technician,amount,reference,note,key,digest);
  }
}
