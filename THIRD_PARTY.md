# Third-party dependency inventory

The MIT license covers Crew Helper project-authored code, not all bundled artifacts. This is a release-preparation inventory, not a completed legal audit.

| Component | Where used | Upstream license reference / status |
|---|---|---|
| OkHttp / Okio / Kotlin and transitive dependencies | Gradle dependencies | [OkHttp](https://github.com/square/okhttp), Apache-2.0 upstream; resolve full transitive inventory and notices before redistribution |
| sherpa-onnx 1.13.7 | app/libs AAR/JAR, native libraries | [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx), Apache-2.0 upstream; verify exact binary provenance and included notices |
| ONNX Runtime | app/src/main/jniLibs | [ONNX Runtime](https://github.com/microsoft/onnxruntime), MIT upstream; retain applicable third-party notices and verify exact binary version |
| Wake-word ONNX model, tokens and keywords | app/src/main/assets/sherpa-kws | Exact model identity, source, training/redistribution terms and required notices remain unverified |
| Oboe | Native/legacy build, third_party/oboe gitlink | [Oboe](https://github.com/google/oboe), Apache-2.0 upstream; verify pinned source and notices for distributed native binaries |
| crew-agent-harness v0.1.3 | Existing Gradle/JitPack dependency | [Repository](https://github.com/magic76/crew-agent-harness); license and continued need require verification |
| Google Gemini | Remote API | Not bundled model weights; API use is subject to Google terms and account settings |

Before public binary release: identify exact versions and hashes of vendored binaries/models, obtain their license/notice files, verify redistribution rights, and include required notices in the distribution. Audit the resolved Gradle dependency graph. Do not infer model or binary licensing solely from the parent source project's license.
