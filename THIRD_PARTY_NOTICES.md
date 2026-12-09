# Third-party software

Apache Guacamole **1.6.0**, bundled unchanged, Apache-2.0: [LICENSE](third_party/guacamole/LICENSE), [NOTICE](third_party/guacamole/NOTICE). The Apache source archive SHA-256 is `81f9fd5a7b4377fb0ee295d0d4fec92e9667f2aafaa3d0ed8937f535deabdee4`; bundled concatenated JavaScript SHA-256 is `b31a4384599f7498bcabf91ed934124ea5df30231310aa78407d3c3754287633`. Build concatenation is the common license header followed by unchanged JavaScript modules in sorted filename order. Application glue is separate.

The complete **64 resolved runtime coordinates**, artifact checksums and POM license evidence are in [runtime-dependencies.json](third_party/runtime-dependencies.json). Full embedded notices and versions are in [RUNTIME-NOTICES](third_party/RUNTIME-NOTICES.txt), also bundled in the APK and accessible from About. All those runtime components use Apache-2.0 except TweetNaCl Java 1.1.3, which uses MIT. ListenableFuture 1.0 inherits its license from Guava's 26.0-android parent POM and tagged source. Copyright notices for third-party authors must not be redacted as personal data.

- AndroidX/Compose/Material: Android Open Source Project, Apache-2.0.
- Kotlin 2.2.10, coroutines 1.10.2, serialization 1.7.3, annotations 23.0.0: JetBrains and contributors, Apache-2.0 (resolved jdk7/jdk8 compatibility modules remain 1.9.10).
- OkHttp 4.12.1 / Okio 3.6.0: Square, Apache-2.0.
- JSpecify 1.0.0 and Guava ListenableFuture 1.0: Apache-2.0.
- TweetNaCl Java 1.1.3: [MIT notice](third_party/TWEETNACL-LICENSE.txt).
- Cloudflare's 2026.9.3 cloudflared transfer protocol was a source reference: [Apache license](third_party/CLOUDFLARED-LICENSE.txt). No cloudflared binary is included or required.
- The test-only libsodium 1.0.20 box vector uses publicly published test keys: [ISC notice](third_party/LIBSODIUM-TEST-LICENSE.txt). Those keys are not real credentials.

Build tools: Gradle 9.6.0 wrapper (Apache-2.0), Android Gradle Plugin 9.4.1 (Apache-2.0), Kotlin Compose compiler 2.2.10 (Apache-2.0). They are not packaged app runtime. JDK and Android SDK are installed separately under their respective terms. Test-only JUnit 4.13.2 (EPL-1.0), Hamcrest (BSD), JSON-java 20250517 (public domain), AndroidX Test (Apache-2.0) and MockWebServer (Apache-2.0) are not packaged in the user APK.

The application uses Android system fonts and original vector artwork, not redistributed proprietary fonts or Apache/RealVNC logos. No copied design asset requiring an additional license was identified. The Apache-2.0 grant for original application code does not replace these upstream obligations.
