# Gemini Live prompt and Runtime boundaries

The current prompt is maintained in [LivePrompt.java](../app/src/main/java/com/crewpocket/helper/LivePrompt.java). The exposed tools and their definitions are in [LiveToolCatalog.java](../app/src/main/java/com/crewpocket/helper/LiveToolCatalog.java). Session configuration and dispatch are in [NativeGeminiLiveClient.java](../app/src/main/java/com/crewpocket/helper/NativeGeminiLiveClient.java); result adaptation is in [ModelToolResponseAdapter.java](../app/src/main/java/com/crewpocket/helper/ModelToolResponseAdapter.java).

The single Live model proposes user-directed actions. Runtime owns permission checks, current task state, verified results and local learning. App Skills and verified experience can provide useful context but cannot authorize sensitive operations or substitute for current screen verification.

Only current tools are authoritative. Retired presentation, notebook, background planning and delegated chat are not supported workflows. Do not add a parallel prompt copy here; refer to the source and maintain its regression tests.
