package com.smartrent.shared.application;

import com.smartrent.shared.api.ApiFailure;
import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("!foundation-test")
public class SyntheticRuntimePolicy {
  private final boolean synthetic;
  private final boolean realDataApproved;

  public SyntheticRuntimePolicy(
      @Value("${SMARTRENT_DATA_MODE:real}") String mode,
      @Value("${SMARTRENT_AI_REAL_DATA_APPROVED:false}") boolean realDataApproved,
      DataSource db) {
    synthetic = "synthetic".equals(mode);
    this.realDataApproved = realDataApproved;
    if (!synthetic && !"real".equals(mode)) throw new IllegalStateException("Unknown data mode.");
    if (synthetic)
      try (var c = db.getConnection();
          var q = c.createStatement();
          var r = q.executeQuery("SELECT current_database()")) {
        r.next();
        if (!r.getString(1).endsWith("_synthetic"))
          throw new IllegalStateException(
              "Synthetic mode requires a separate database ending in _synthetic.");
      } catch (java.sql.SQLException e) {
        throw new IllegalStateException("Cannot verify synthetic database.");
      }
  }

  public boolean enabled() {
    return synthetic || realDataApproved;
  }

  public String dataMode() {
    return synthetic ? "synthetic" : "real";
  }

  public void requireProviderAccess() {
    if (!enabled())
      throw new ApiFailure(
          403, "AI_REAL_DATA_NOT_APPROVED", "Chưa cho phép AI xử lý dữ liệu thật trong runtime này.");
  }
}
