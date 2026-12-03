# Gemini availability investigation

Task: diagnose and fix live Gemini calls after utility-insights delivery.
Branch: `codex/fix-gemini-availability`.
Base: `0d36ccb` (merged tenant utility insights, PR #18).
Authorization: investigate, use existing credentials with synthetic connectivity text, and fix within the selected model policy. No deployment, retained-data migration, credential change or new publication is included in this task.

## Observed provider behavior

- Existing key is present and matches the retained runtime configuration; secret values were never emitted.
- Pinned-model metadata and model list both return HTTP 200.
- `gemma-4-26b-a4b-it:generateContent` returns HTTP 503 / `UNAVAILABLE` with the provider's high-demand message.
- Three separately initiated synthetic diagnostic requests failed the same way: current adapter configuration, minimal text request, and JSON schema without thinking configuration. No automatic retries occurred.
- The minimal request failure rules out the application's JSON schema or thinking configuration as a necessary trigger for the observed outage. HTTP 200 metadata does not prove content generation is available.
- Existing runtime is configured for enabled Gemini, approved real-data mode, and the pinned model. It was not restarted or modified.
- `gemini-3.8-flash` appears in the API model list. Its generation, quota, latency and compatibility have not been tested or accepted. The owner was asked whether testing and switching to it is authorized, as required by AGENTS.md. No model switch has occurred.

## Verification and disposition

`JAVA_HOME=/usr/lib/jvm/java-21-temurin-jdk ./mvnw -o -Dtest=GeminiAdapterContractTests,UtilityInsightAssistantTests test`: PASS, 13 tests, 0 failures/errors/skips. This covers bounded deadlines, invalid output, provider failure, no retries, minimized context and authorized evidence references; it does not establish live-provider availability.

`npm run test:run -- src/tests/unit/utility-insights.test.tsx`: PASS, 6 frontend tests, including explicit-click behavior and manual fallback without retry. `git diff --check`: PASS. No application source changed.

Sanitized live diagnostic report: `.local/gemini-availability-diagnostic.json` (ignored local evidence). No application source change is justified by the provider-overload evidence alone. Content generation remains unavailable in the observed probes; do not claim it is fixed. Continue with a model change only after the owner approves that decision, or retest the current model manually when service availability changes.
