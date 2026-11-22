package com.smartrent.assistant.api;

import com.smartrent.assistant.application.ContextAssistant;
import com.smartrent.shared.application.SyntheticRuntimePolicy;
import javax.sql.DataSource;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class ContextAiControllerTests {
 @Test void capabilitiesKeepRealModeWhenProviderIsApproved() {
  var policy = new SyntheticRuntimePolicy("real", true, mock(DataSource.class));
  var enabled = (Map<?, ?>) new ContextAiController(mock(ContextAssistant.class), policy, true).capabilities();
  assertThat(enabled.get("ai_enabled")).isEqualTo(true);
  assertThat(enabled.get("data_mode")).isEqualTo("real");
  var disabled = (Map<?, ?>) new ContextAiController(mock(ContextAssistant.class), policy, false).capabilities();
  assertThat(disabled.get("ai_enabled")).isEqualTo(false);
 }
 @Test void enabledProviderDoesNotOverrideUnapprovedRealData() {
  var policy = new SyntheticRuntimePolicy("real", false, mock(DataSource.class));
  var actual = (Map<?, ?>) new ContextAiController(mock(ContextAssistant.class), policy, true).capabilities();
  assertThat(actual.get("ai_enabled")).isEqualTo(false);
 }
}
