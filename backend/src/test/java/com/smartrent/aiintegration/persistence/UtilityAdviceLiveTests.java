package com.smartrent.aiintegration.persistence;

import static org.assertj.core.api.Assertions.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

/** One explicit, synthetic provider smoke call; excluded from normal deterministic verification. */
@EnabledIfEnvironmentVariable(named="SMARTRENT_UTILITY_LIVE",matches="1")
class UtilityAdviceLiveTests {
  @Test void explainsSyntheticMonthlyUtilityFacts() {
    var key=System.getenv("GEMINI_API_KEY");
    assertThat(key).as("Configured credentials are required; never print them").isNotBlank();
    var adapter=new RestGeminiAdapter(new ObjectMapper(),true,key,"gemma-4-26b-a4b-it");
    var result=adapter.utilityAdvice("""
        {"selected_period":"2026-05-01","evidence_periods":["2026-02-01","2026-03-01","2026-04-01","2026-05-01"],
        "threshold_percent":50,"invoice_adjusted":false,
        "electricity":{"quantity":465,"unit_rate":3000,"amount":1395000,"measurement_days":31,
        "daily_average":15,"baseline_daily_average":10,"change_percent":50,"rate_change_percent":0,"status":"HIGH_USAGE"},
        "water":{"quantity":31,"unit_rate":10000,"amount":310000,"measurement_days":31,
        "daily_average":1,"baseline_daily_average":1,"change_percent":0,"rate_change_percent":0,"status":"NORMAL"}}
        """);
    assertThat(Set.of("2026-02-01","2026-03-01","2026-04-01","2026-05-01")).containsAll(result.evidencePeriods());
    assertThat(result.evidencePeriods()).contains("2026-05-01");
    assertThat(result.summary()).isNotBlank();
    // Synthetic-only output can be retained for human review; never log production provider payloads.
    try {
      java.nio.file.Files.writeString(java.nio.file.Path.of("/tmp/smartrent-utility-live-review.json"),new ObjectMapper().writeValueAsString(result));
    }catch(java.io.IOException e){throw new IllegalStateException("Cannot save synthetic review artifact",e);}
  }
}
