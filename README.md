<div align="center">

<img src="app/src/main/res/drawable/app_icon_node_1797993720626.jpg" alt="PocketLM Studio Logo" width="112" />

# PocketLM Studio

**An offline-first, on-device mobile LM Studio for Android.**

Download quantized GGUF language models sized to your phone's RAM, chat locally with token-by-token streaming, and expose an OpenAI-compatible HTTP/SSE API server directly from your device over localhost or Wi-Fi.

![Platform](https://img.shields.io/badge/Platform-Android%20(minSdk%2024%20%7C%20targetSdk%2037)-34D399?style=flat-square&logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.4.21-38BDF8?style=flat-square&logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/UI-Jetpack%20Compose%20%2B%20M3-38BDF8?style=flat-square&logo=jetpackcompose&logoColor=white)
![Inference](https://img.shields.io/badge/Runtime-llama.cpp%20(GGUF)-FBBF24?style=flat-square)
![API](https://img.shields.io/badge/API-OpenAI--Compatible%20HTTP%2FSSE-34D399?style=flat-square)
![Architecture](https://img.shields.io/badge/Architecture-MVVM%20%2B%20Room%20%2B%20DataStore-8FA0B8?style=flat-square)

</div>

---

## Table of Contents

- [Project Overview](#project-overview)
- [Problem Statement](#problem-statement)
- [Proposed Solution](#proposed-solution)
- [Key Features](#key-features)
- [Technology Stack](#technology-stack)
- [System Architecture](#system-architecture)
- [Mermaid Architecture Diagram](#mermaid-architecture-diagram)
- [Application Workflow](#application-workflow)
- [Project Folder Structure](#project-folder-structure)
- [Prerequisites](#prerequisites)
- [Installation Instructions](#installation-instructions)
- [Environment Variable Configuration](#environment-variable-configuration)
- [Local Development Instructions](#local-development-instructions)
- [Usage Guide](#usage-guide)
- [API Documentation](#api-documentation)
- [Application Screenshots & Demo](#application-screenshots--demo)
- [Deployment Instructions](#deployment-instructions)
- [Testing Instructions](#testing-instructions)
- [Known Limitations](#known-limitations)
- [Future Development Roadmap](#future-development-roadmap)
- [Contribution Guidelines](#contribution-guidelines)
- [License Information](#license-information)
- [Author & Credits](#author--credits)
- [Acknowledgements](#acknowledgements)

---

## Project Overview

**PocketLM Studio** (launcher label: `PocketLM`, application ID: `com.aistudio.pocketlm.vxqkra`) turns an Android phone or tablet into a self-contained local LLM workstation inspired by desktop LM Studio.

Designed with a **deep obsidian developer console** aesthetic, PocketLM lets users:

1. **Discover and download** mobile-friendly quantized GGUF models from a built-in curated catalog or live **Hugging Face Hub** search—with hardware-aware RAM fit scoring (`OPTIMAL`, `TIGHT FIT`, `TOO LARGE`).
2. **Import local `.gguf` files** securely using Android's zero-permission Storage Access Framework (SAF) with binary header validation.
3. **Run inference completely offline on-device** using native `llama.cpp` bindings (`io.github.ljcamargo:llamacpp-kotlin`) packaged for `arm64-v8a` (including `dotprod`/`i8mm` variants) and `x86_64`.
4. **Chat with real-time token streaming**, Markdown fenced code blocks, collapsible `<think>...</think>` reasoning traces, persistent Room chat threads, prompt presets, and per-message telemetry (`tok/s`, token count, TTFT).
5. **Run an embedded OpenAI-compatible HTTP/SSE server** inside an Android Foreground Service so `curl`, Python's `openai` SDK, browser tools, or apps on the same LAN can query the model loaded on your phone.

> **Privacy posture:** Prompts, chat transcripts, model weights, and local API traffic stay strictly on-device (or on your local Wi-Fi when LAN binding is enabled). Network access is used solely when you browse/search Hugging Face or download model files.

---

## Problem Statement

Modern LLM workflows typically depend on cloud APIs or desktop workstations with discrete GPUs. Running models directly on mobile devices introduces four practical barriers:

- **Cloud privacy & connectivity dependency:** Users who want offline AI assistance or private prototyping cannot rely on hosted endpoints that transmit prompts off-device.
- **Blind out-of-memory crashes:** Mobile users downloading arbitrary GGUF files often cannot tell whether a quantized model + KV cache will actually fit inside their phone's available RAM.
- **Friction importing & managing weights:** Requesting broad external storage permissions creates privacy and Play policy risks, while interrupted multi-hundred-MB downloads waste bandwidth without resume support.
- **Lack of portable OpenAI interoperability:** Desktop tools (IDE plugins, CLI scripts, local web clients) expect a standard `/v1/chat/completions` HTTP endpoint with SSE streaming, which mobile chat apps rarely provide.

---

## Proposed Solution

PocketLM Studio addresses these constraints in a single native Android application built with Kotlin and Jetpack Compose:

- **Hardware-calibrated model management:** Reads live `ActivityManager.MemoryInfo` and `StatFs` capacity to estimate runtime RAM (`fileSize * 1.25 + contextSize * 140 KB`) and label every curated or Hugging Face GGUF file before download.
- **Resumable downloads + zero-permission SAF import:** Uses OkHttp with HTTP `Range` headers for pause/resume downloads into app-private storage (`filesDir/models/`) and `ActivityResultContracts.OpenDocument` with 4-byte `GGUF` magic-header validation for local imports.
- **Single-flight native inference coordinator:** Wraps `llama.cpp` inside a `Mutex`-guarded `ModelRuntimeManager` shared by both the in-app Chat UI and the embedded HTTP server, preventing concurrent native context corruption or OOM collisions.
- **Foreground OpenAI-compatible API service:** Runs `NanoHTTPD` inside a `dataSync` Foreground Service exposing `/health`, `/v1/models`, `/v1/chat/completions`, and `/v1/completions` with chunked `text/event-stream` SSE streaming, optional Bearer API key auth, CORS headers, and persistent request logs.

---

## Key Features

**16 implemented features** verified directly in the source code:

### Model Discovery & Management
| # | Feature | Status | Implementation Highlights |
| :- | :--- | :---: | :--- |
| 1 | **Curated Mobile GGUF Catalog** | ✅ Implemented | 8 pre-seeded mobile-friendly models (`SmolLM2 360M/1.7B`, `Qwen2.5 0.5B/1.5B/Coder 1.5B`, `Gemma 3 1B`, `Llama 3.2 1B`, `DeepSeek R1 Distill 1.5B`). |
| 2 | **Live Hugging Face Hub Search** | ✅ Implemented | Debounced REST search (`GET /api/models?filter=gguf&sort=downloads`) with expandable repo file trees (`GET /api/models/{repoId}/tree/main`). |
| 3 | **Resumable GGUF Downloads** | ✅ Implemented | OkHttp streaming to `.gguf.part` with HTTP `Range` resume, live MB/s speed, ETA calculation, pause/cancel, and automatic retry against live HF file trees for curated entries. |
| 4 | **Zero-Permission Local `.gguf` Import** | ✅ Implemented | Uses Android SAF (`OpenDocument`), copies to app-private storage with progress feedback, and validates the 4-byte `GGUF` magic header. |
| 5 | **Hardware-Aware Fit Badges** | ✅ Implemented | Live `OPTIMAL` (`≤ 55%` RAM), `TIGHT FIT` (`≤ 72%` RAM), and `TOO LARGE` (`> 72%` RAM) scoring based on estimated weights + KV cache overhead. |

### On-Device Inference & Chat
| # | Feature | Status | Implementation Highlights |
| :- | :--- | :---: | :--- |
| 6 | **Native `llama.cpp` Runtime** | ✅ Implemented | Isolated behind `LlamaEngine` / `LlamaCppEngine` using `io.github.ljcamargo:llamacpp-kotlin:0.5.3` with `arm64-v8a` & `x86_64` native libraries and mmap toggle. |
| 7 | **Streaming Chat & Cancellation** | ✅ Implemented | Token-by-token UI streaming via Kotlin `Flow`, morphing Send/Stop button, active API busy banner, and inline `tok/s` / token count / TTFT metrics. |
| 8 | **Multi-Format Chat Templates** | ✅ Implemented | Automatic template detection and stop-token trimming for **ChatML** (`Qwen`, `SmolLM2`, `DeepSeek`, `Phi`), **Llama 3**, **Gemma**, and generic fallbacks. |
| 9 | **Markdown Code & Reasoning Traces** | ✅ Implemented | Custom Compose renderer for fenced code blocks with one-tap copy, inline bold/code styling, and collapsible `<think>...</think>` reasoning blocks. |
| 10 | **Persistent Threads, Presets & Export** | ✅ Implemented | Room-backed chat sessions (create, switch, auto-title, rename/delete, clear), 4 built-in presets (`General`, `Coding`, `Concise`, `JSON`), and Markdown export via Android Share Sheet. |

### Embedded OpenAI-Compatible API Server
| # | Feature | Status | Implementation Highlights |
| :- | :--- | :---: | :--- |
| 11 | **Foreground HTTP/SSE Server** | ✅ Implemented | `NanoHTTPD` inside `LocalApiService` (`foregroundServiceType="dataSync"`) with ongoing notification, Stop action, and live uptime counter. |
| 12 | **OpenAI-Compatible Endpoints** | ✅ Implemented | Serves `GET /health`, `GET /v1/models`, `POST /v1/chat/completions`, and `POST /v1/completions` (both JSON and `text/event-stream` SSE streaming). |
| 13 | **LAN / Localhost Binding & Security** | ✅ Implemented | Switchable `127.0.0.1` vs `0.0.0.0` binding, auto-resolved Wi-Fi IPv4 display, configurable port (`1024–65535`), optional Bearer API key (`plm-...`) with CSPRNG regeneration, and CORS toggle. |
| 14 | **Live SDK Snippets & Request Inspector** | ✅ Implemented | Copyable `cURL`, `Python`, and `JS` snippets reflecting live URL/model/key, built-in `/health` ping probe, and Room-persisted request log feed (latest 200 entries). |

### Hardware Diagnostics & Adaptive UX
| # | Feature | Status | Implementation Highlights |
| :- | :--- | :---: | :--- |
| 15 | **Device Telemetry & Maintenance** | ✅ Implemented | Real-time RAM/storage meters, CPU cores, primary ABI, thermal status (`PowerManager`, API 29+), default thread/context sliders, keep-screen-on & haptic toggles, and partial download cache cleanup. |
| 16 | **Adaptive Obsidian Console UI** | ✅ Implemented | Edge-to-edge M3 dark theme with bundled `Space Grotesk`, `Inter`, and `JetBrains Mono` fonts, custom adaptive launcher icon, and automatic `NavigationBar` ↔ `NavigationRail` switching at `600.dp`. |

---

## Technology Stack

All versions below are verified directly from `gradle/libs.versions.toml`, `app/build.gradle.kts`, and `gradle/wrapper/gradle-wrapper.properties`.

| Layer | Technology | Version | Purpose |
| :--- | :--- | :--- | :--- |
| **Language** | Kotlin | `2.4.21` | Primary application language (JVM target 11) |
| **Build System** | Gradle / AGP / KSP | `9.3.1` / `9.1.1` / `2.3.14` | Kotlin DSL build, resource processing, Room/Moshi codegen |
| **Android SDK** | `minSdk` / `compileSdk` / `targetSdk` | `24` / `37` / `37` | Android 7.0+ compatibility with modern edge-to-edge & FGS APIs |
| **UI Framework** | Jetpack Compose BOM + Material 3 | `2026.06.01` | Declarative UI, adaptive layouts, M3 dark theme & icons |
| **Typography** | Bundled Local TTFs (`res/font/`) | Static | `Space Grotesk` (display), `Inter` (body), `JetBrains Mono` (code/logs) |
| **State & Concurrency** | ViewModel + Lifecycle Compose + Coroutines | `2.8.7` / `1.10.2` | Unidirectional `StateFlow` UI state and off-main-thread I/O |
| **Local Database** | Room (`runtime`, `ktx`, `compiler` via KSP) | `2.7.0` | Models, chat sessions/messages, presets, and capped server logs |
| **Preferences** | Jetpack DataStore (Preferences) | `1.1.7` | Server config, API key, default threads, context size, UI toggles |
| **On-Device LLM** | `io.github.ljcamargo:llamacpp-kotlin` | `0.5.3` | Prebuilt `llama.cpp` native AAR (`arm64-v8a` SIMD + `x86_64`) |
| **Embedded HTTP Server** | `org.nanohttpd:nanohttpd` | `2.3.1` | Lightweight Java HTTP/1.1 server with chunked SSE streaming |
| **Networking** | OkHttp | `4.10.0` | Hugging Face Hub REST queries, resumable `Range` downloads, `/health` ping |
| **JSON Parsing** | `org.json` + Moshi Kotlin (`moshi-kotlin`) | `1.15.2` | HF API/OpenAI JSON handling (`moshi-kotlin` & KSP codegen configured) |
| **Testing** | JUnit 4, Robolectric, Coroutines Test, Compose UI Test | `4.13.2` / `4.16.1` | Local JVM unit/Robolectric tests and instrumented test scaffolding |

### Packaged Native Libraries (`llama.cpp`)
Observed directly during Gradle debug compilation (`:app:stripDebugDebugSymbols`):
- `librnllama.so`, `librnllama_v8.so`, `librnllama_v8_2.so`
- `librnllama_v8_2_dotprod.so`, `librnllama_v8_2_i8mm.so`, `librnllama_v8_2_dotprod_i8mm.so`
- `librnllama_x86_64.so`

*(Note: `app/build.gradle.kts` also retains commented-out template dependencies for Firebase, Retrofit, Coil, CameraX, DataStore/Navigation, etc., and applies the `secrets` and `google-services` plugins with `MissingGoogleServicesStrategy.WARN`. None of the Firebase/cloud AI dependencies are active in this app.)*

---

## System Architecture

PocketLM Studio follows **MVVM with a manual `AppContainer`** initialized in `PocketLmApplication` (no Hilt/Dagger overhead). This keeps the dependency graph explicit and allows both Jetpack Compose UI screens and the background `LocalApiService` to share the exact same `ModelRuntimeManager`, Room database, and DataStore preferences.

- **Presentation Layer (`ui/`)**: Four screens (`ChatScreen`, `ModelsScreen`, `ServerScreen`, `SettingsScreen`) powered by dedicated ViewModels (`ChatViewModel`, `ModelsViewModel`, `ServerViewModel`, `SettingsViewModel`) exposing lifecycle-aware `StateFlow`s.
- **Inference Layer (`engine/`)**:
  - `LlamaEngine` interface abstracts native model lifecycle (`loadModel`, `generateStream`, `stopGeneration`, `unloadModel`).
  - `LlamaCppEngine` bridges `org.nehuatl.llamacpp.LlamaHelper` (`LLMEvent` `SharedFlow` → cold Kotlin `Flow<String>`).
  - `ModelRuntimeManager` enforces single-flight execution via a Kotlin `Mutex`, publishes `RuntimeState` and `GenerationActivity`, formats prompts with `ChatTemplateFormatter`, enforces stop tokens, and computes live metrics.
- **Server Layer (`server/`)**:
  - `LocalApiService` manages foreground lifecycle, notification actions, live `LocalServerStatus`, and reactive config reloads.
  - `OpenAiHttpServer` translates HTTP requests into `ModelRuntimeManager` flows and pipes SSE chunks (`PipedInputStream` / `PipedOutputStream`) with CORS, optional Bearer auth, and asynchronous logging to `ServerLogDao`.
- **Data Layer (`data/`)**:
  - `PocketLmDatabase` (Room v1) with 5 entities: `local_models`, `chat_sessions`, `chat_messages` (cascade FK), `prompt_presets`, and `server_logs` (trimmed to 200 latest entries).
  - `ModelRepository` seeds `CuratedCatalog`, queries `HuggingFaceClient`, runs resumable downloads into `filesDir/models/`, and performs SAF imports.
  - `ChatRepository` handles thread CRUD and Markdown export formatting.
  - `PreferencesRepository` stores `ServerConfig` in DataStore (`pocketlm_settings`).
  - `DeviceSpecsProvider` reads live RAM, storage, CPU cores, ABIs, thermal status, and local IPv4 address.

---

## Mermaid Architecture Diagram

```mermaid
flowchart TB
    subgraph UI["Jetpack Compose UI (Material 3 Obsidian Theme)"]
        Chat["ChatScreen<br/>Streaming + Code + Think Trace"]
        Models["ModelsScreen<br/>My Models / Curated / HF / SAF"]
        Server["ServerScreen<br/>Deck + Snippets + Logs"]
        Settings["SettingsScreen<br/>Telemetry + Defaults + Cache"]
    end

    subgraph VM["ViewModels (StateFlow via PocketLmViewModelFactory)"]
        ChatVM["ChatViewModel"]
        ModelsVM["ModelsViewModel"]
        ServerVM["ServerViewModel"]
        SettingsVM["SettingsViewModel"]
    end

    subgraph Core["Shared AppContainer (PocketLmApplication)"]
        Runtime["ModelRuntimeManager<br/>Mutex Single-Flight Coordinator"]
        Formatter["ChatTemplateFormatter<br/>ChatML / Llama3 / Gemma / Generic"]
        Engine["LlamaCppEngine<br/>llamacpp-kotlin (GGUF native)"]
        ModelRepo["ModelRepository<br/>Resumable DL + SAF Importer"]
        ChatRepo["ChatRepository<br/>Threads + Markdown Export"]
        HFClient["HuggingFaceClient<br/>OkHttp REST API"]
        Specs["DeviceSpecsProvider<br/>RAM / Storage / Thermal / IPv4"]
    end

    subgraph FGS["Background Service"]
        ApiSvc["LocalApiService<br/>Foreground Service (dataSync)"]
        Http["OpenAiHttpServer<br/>NanoHTTPD (/v1 JSON & SSE)"]
    end

    subgraph Storage["On-Device Persistence"]
        RoomDB["Room DB (pocketlm_studio.db)<br/>models, sessions, messages, presets, logs"]
        Prefs["DataStore Preferences<br/>pocketlm_settings"]
        Files["App-Private Storage<br/>filesDir/models/*.gguf"]
    end

    ExtHF["Hugging Face Hub<br/>huggingface.co/api & /resolve"]
    LANClient["External Clients<br/>curl / OpenAI SDK / Browser"]

    Chat --> ChatVM
    Models --> ModelsVM
    Server --> ServerVM
    Settings --> SettingsVM

    ChatVM --> ChatRepo
    ChatVM --> Runtime
    ChatVM --> Prefs
    ChatVM --> Specs

    ModelsVM --> ModelRepo
    ModelsVM --> Runtime
    ModelsVM --> Prefs
    ModelsVM --> Specs

    ServerVM --> ApiSvc
    ServerVM --> Prefs
    ServerVM --> Specs
    ServerVM --> RoomDB

    SettingsVM --> Prefs
    SettingsVM --> ModelRepo
    SettingsVM --> Runtime
    SettingsVM --> Specs

    Runtime --> Formatter
    Runtime --> Engine
    Runtime --> RoomDB

    ModelRepo --> HFClient
    ModelRepo --> RoomDB
    ModelRepo --> Files
    ChatRepo --> RoomDB
    HFClient -->|"HTTPS"| ExtHF

    LANClient -->|"HTTP / SSE :1234"| Http
    ApiSvc --> Http
    Http --> Runtime
    Http --> RoomDB
    ApiSvc --> Prefs
```

---

## Application Workflow

### Model Acquisition & Streaming Inference / Local API Flow

```mermaid
sequenceDiagram
    actor User
    participant UI as Models / Chat UI
    participant Repo as ModelRepository
    participant HF as Hugging Face Hub
    participant Mgr as ModelRuntimeManager
    participant Native as LlamaCppEngine (JNI)
    participant API as OpenAiHttpServer (:1234)
    actor Client as LAN / Localhost Client

    User->>UI: Search GGUF or pick Curated model
    UI->>Repo: listRepoFiles / startDownload
    Repo->>HF: GET /api/models/{repoId}/tree/main
    HF-->>Repo: .gguf filenames & byte sizes
    Repo->>HF: GET /resolve/main/*.gguf (with Range header)
    HF-->>Repo: Stream weights to filesDir/models/*.part
    Repo-->>UI: Live progress (%, MB/s, ETA) → READY

    User->>UI: Tap Load Model
    UI->>Mgr: loadModel(localPath, ctx, threads, mmap)
    Mgr->>Native: LlamaHelper.load(uri, ctx, useMmap)
    Native-->>Mgr: loaded callback → RuntimeState.Loaded

    par In-App Streaming Chat
        User->>UI: Send prompt
        UI->>Mgr: streamChat(turns, params, ChatGenerating)
        Mgr->>Native: LlamaHelper.predict(formattedPrompt)
        Native-->>Mgr: LLMEvent.Ongoing(word)
        Mgr-->>UI: StreamChunk (delta, tok/s, TTFT)
    and Local OpenAI-Compatible API
        Client->>API: POST /v1/chat/completions (stream: true)
        API->>API: Optional Bearer Key & CORS check
        API->>Mgr: streamChat(turns, params, ServerGenerating)
        Note over Mgr: Serialized via Mutex (single-flight)
        Mgr-->>API: StreamChunk deltas
        API-->>Client: SSE data: chat.completion.chunk + [DONE]
    end
```

---

## Project Folder Structure

Verified directly against the workspace file tree (excluding build caches and generated outputs):

```text
.
├── .env.example                          # Optional Secrets Gradle Plugin template
├── .gitignore
├── build.gradle.kts                      # Root Gradle plugin declarations
├── gradle.properties                     # JVM heap, configuration cache, in-process Kotlin
├── gradlew                               # Gradle 9.3.1 wrapper script
├── metadata.json                         # Platform app name & description metadata
├── settings.gradle.kts                   # Repositories & rootProject.name = "PocketLM"
├── gradle/
│   ├── libs.versions.toml                # Centralized version catalog
│   └── wrapper/
│       ├── gradle-wrapper.jar
│       └── gradle-wrapper.properties
└── app/
    ├── build.gradle.kts                  # App config, signingConfigs, dependencies
    ├── proguard-rules.pro
    └── src/
        ├── main/
        │   ├── AndroidManifest.xml       # Minimal permissions + LocalApiService declaration
        │   ├── java/com/example/
        │   │   ├── AppContainer.kt
        │   │   ├── MainActivity.kt
        │   │   ├── PocketLmApplication.kt
        │   │   ├── data/
        │   │   │   ├── CuratedCatalog.kt
        │   │   │   ├── db/
        │   │   │   │   ├── Daos.kt
        │   │   │   │   ├── Entities.kt
        │   │   │   │   └── PocketLmDatabase.kt
        │   │   │   ├── device/
        │   │   │   │   └── DeviceSpecsProvider.kt
        │   │   │   ├── model/
        │   │   │   │   └── DomainModels.kt
        │   │   │   ├── prefs/
        │   │   │   │   └── PreferencesRepository.kt
        │   │   │   ├── remote/
        │   │   │   │   └── HuggingFaceClient.kt
        │   │   │   └── repository/
        │   │   │       ├── ChatRepository.kt
        │   │   │       └── ModelRepository.kt
        │   │   ├── engine/
        │   │   │   ├── ChatTemplateFormatter.kt
        │   │   │   ├── LlamaEngine.kt
        │   │   │   └── ModelRuntimeManager.kt
        │   │   ├── server/
        │   │   │   ├── LocalApiService.kt
        │   │   │   └── OpenAiHttpServer.kt
        │   │   └── ui/
        │   │       ├── components/
        │   │       │   └── ConsoleComponents.kt
        │   │       ├── screens/
        │   │       │   ├── ChatScreen.kt
        │   │       │   ├── ModelsScreen.kt
        │   │       │   ├── ServerScreen.kt
        │   │       │   └── SettingsScreen.kt
        │   │       ├── theme/
        │   │       │   ├── Color.kt
        │   │       │   ├── Theme.kt
        │   │       │   └── Type.kt
        │   │       └── viewmodel/
        │   │           ├── ChatViewModel.kt
        │   │           ├── ModelsViewModel.kt
        │   │           ├── PocketLmViewModelFactory.kt
        │   │           ├── ServerViewModel.kt
        │   │           └── SettingsViewModel.kt
        │   └── res/
        │       ├── drawable/             # Adaptive icon XMLs, icon bitmap, obsidian hero art
        │       ├── font/                 # inter.ttf, jetbrains_mono.ttf, space_grotesk.ttf
        │       ├── mipmap-anydpi-v26/    # Adaptive icon descriptors
        │       ├── mipmap-{mdpi..xxxhdpi}/ # Square & round PNG launcher icons
        │       ├── values/               # colors.xml, strings.xml, themes.xml
        │       └── xml/                  # backup_rules.xml, data_extraction_rules.xml
        ├── test/
        │   ├── java/com/example/
        │   │   ├── ExampleRobolectricTest.kt
        │   │   └── ExampleUnitTest.kt
        │   └── resources/
        │       └── robolectric.properties
        └── androidTest/
            └── java/com/example/
                └── ExampleInstrumentedTest.kt
```

---

## Prerequisites

- **JDK**: Java 11 or newer (project `compileOptions` target `JavaVersion.VERSION_11`).
- **Android Studio**: Latest stable version supporting AGP `9.1.1` and Gradle `9.3.1`.
- **Android SDK**: `compileSdk 37`, `targetSdk 37`, `minSdk 24` (Android 7.0+).
- **Target Hardware / Emulator**:
  - `arm64-v8a` physical Android device (recommended for real-time speed; 4 GB+ RAM minimum, 6–8 GB+ recommended for `1B–1.7B` `Q4_K_M` models), **or**
  - `x86_64` Android Emulator.
- **Storage**: At least `1–2 GB` free device storage for downloaded GGUF weights (models range from `~271 MB` to `~1.12 GB` in the curated catalog).

---

## Installation Instructions

1. **Clone the repository**
   ```bash
   git clone <YOUR_GITHUB_REPO_URL>
   cd <REPO_DIRECTORY>
   ```

2. **Ensure a debug keystore exists** (already handled automatically by AI Studio; for a fresh local clone without `debug.keystore`, generate a standard Android debug keystore at the project root so `debugConfig` in `app/build.gradle.kts` resolves):
   ```bash
   keytool -genkeypair -v \
     -keystore debug.keystore \
     -storepass android \
     -alias androiddebugkey \
     -keypass android \
     -keyalg RSA \
     -keysize 2048 \
     -validity 10000 \
     -dname "CN=Android Debug,O=Android,C=US"
   ```
   *(Never commit `debug.keystore`—it is ignored by `.gitignore`.)*

3. **Build the debug APK**
   ```bash
   ./gradlew :app:assembleDebug
   ```
   Output APK: `app/build/outputs/apk/debug/app-debug.apk`

4. **Install onto a connected device or emulator**
   ```bash
   ./gradlew :app:installDebug
   # or directly via adb:
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   ```

---

## Environment Variable Configuration

PocketLM Studio runs inference **100% locally** and **does not require any API key** to download public GGUF models, chat, or run the local OpenAI server.

| Variable | File / Scope | Required? | Description |
| :--- | :--- | :---: | :--- |
| `GEMINI_API_KEY` | `.env` (via `.env.example`) | No | Inherited template placeholder for the Secrets Gradle Plugin; commented out and unused by PocketLM. Leave unset/commented. |
| `KEYSTORE_PATH` | Process environment | Release only | Path to your upload keystore (defaults to `${rootDir}/my-upload-key.jks`). |
| `STORE_PASSWORD` | Process environment | Release only | Password for the release keystore. |
| `KEY_PASSWORD` | Process environment | Release only | Password for the release signing key alias (`upload`). |

> **Security note:** `.env` and `debug.keystore` are excluded in `.gitignore`. Never hardcode signing passwords, API keys, or Bearer tokens in source code or documentation.

---

## Local Development Instructions

1. Open the root directory in **Android Studio** and let Gradle sync (`gradle-9.3.1-bin.zip`).
2. You may see a harmless plugin warning:
   > `File google-services.json is missing. The Google Services Plugin cannot function without it.`
   This is expected because the template applies `google-services` with `MissingGoogleServicesStrategy.WARN`, and PocketLM intentionally does not use Firebase.
3. Select the **`app`** run configuration and deploy to an `arm64-v8a` device or `x86_64` emulator.
4. Keep in mind `gradle.properties` enables:
   - `org.gradle.configuration-cache=true`
   - `org.gradle.caching=true`
   - `org.gradle.jvmargs=-Xmx4g -Dfile.encoding=UTF-8`
   - `kotlin.compiler.execution.strategy=in-process`

---

## Usage Guide

### 1. Download or Import a Model (`Models` tab)
- Check the live **Device Memory** bar at the top to see free RAM and storage.
- **Curated**: Tap **Download** on a starter model (e.g., *SmolLM2 360M Instruct* at ~271 MB for instant testing, or *Llama 3.2 1B* / *Qwen2.5 1.5B* on 6 GB+ RAM devices). Downloads support pause/cancel and resume via HTTP `Range` headers.
- **Hugging Face**: Search any GGUF repo (e.g., `qwen`, `llama`, `gemma`), tap a repo card to inspect real `.gguf` quantization files with fit badges, and tap **Get**.
- **Import `.gguf`**: Tap **Import** to open the system file picker, select any `.gguf` file on device storage, and copy it safely into app-private storage (validates the 4-byte `GGUF` magic header).
- **My Models**: Tap **Load Model** to initialize native memory and automatically jump to Chat.

### 2. Chat with Streaming Responses (`Chat` tab)
- Tap the **active model pill** in the top bar anytime to switch or unload models.
- Send prompts to receive streamed replies with live `tok/s`, total token count, and time-to-first-token (`TTFT`).
- Tap **Stop** mid-generation to abort cleanly via `LlamaHelper.abort()`.
- Tap the **tune icon** to edit the system prompt, apply built-in presets (`General`, `Coding`, `Concise`, `JSON`), adjust sliders, or clear the active thread.
- Tap the **conversations icon** to create/switch/delete threads or **export the thread as Markdown** via the Android Share Sheet.

### 3. Run the Local OpenAI-Compatible API Server (`Server` tab)
- Choose **Bind Interface**:
  - `Localhost (127.0.0.1)` — accessible only to apps/tools on the same phone.
  - `LAN (0.0.0.0)` — accessible to laptops, desktops, and scripts on the same Wi-Fi network (shows your resolved IPv4 address).
- Optionally customize **Port** (default `1234`, valid `1024–65535`), enable **Require Bearer API Key** (auto-generates `plm-...`), and toggle **Enable CORS Headers**.
- Tap **Start Server** (grants/requests `POST_NOTIFICATIONS` safely on Android 13+; server still starts if denied).
- Tap **Ping** to probe `GET /health` locally, copy ready-to-use `cURL`, `Python`, or `JS` snippets, and inspect every request in the scrolling **Request Inspector**.

### 4. Inspect Hardware & Defaults (`Settings` tab)
- Monitor live RAM/storage bars, CPU cores, primary ABI, thermal status, and recommended max GGUF size.
- Adjust default CPU thread count, default context window (`512–8192`), **Keep Screen On**, and **Haptic Completion Tick**.
- Use **Clear Partial Download Cache** to remove leftover `.part` files.

---

## API Documentation

Base URL:
- **Localhost mode**: `http://127.0.0.1:<port>/v1` (default port `1234`)
- **LAN mode**: `http://<device-wifi-ipv4>:<port>/v1`

When **Require Bearer API Key** is enabled, pass:
```http
Authorization: Bearer plm-<your-generated-key>
```
*(Note: `GET /health` remains unauthenticated for readiness probes.)*

### Endpoints

| Method | Path | Auth | Description |
| :--- | :--- | :---: | :--- |
| `GET` | `/health` | No | Returns server readiness and currently loaded model ID/name. |
| `GET` | `/v1/models` | Optional | Lists all downloaded (`READY`) local models in OpenAI list format. |
| `POST` | `/v1/chat/completions` | Optional | Chat completion endpoint supporting both JSON and SSE (`stream: true`). |
| `POST` | `/v1/completions` | Optional | Raw text completion endpoint supporting both JSON and SSE (`stream: true`). |
| `OPTIONS` | `*` | No | CORS preflight response when **Enable CORS Headers** is enabled. |

### `GET /health`
```json
{
  "status": "ok",
  "model_loaded": true,
  "model": "curated_qwen25_05b",
  "model_name": "Qwen2.5 0.5B Instruct"
}
```

### `GET /v1/models`
```json
{
  "object": "list",
  "data": [
    {
      "id": "curated_qwen25_05b",
      "object": "model",
      "created": 1735000000,
      "owned_by": "pocketlm-local",
      "name": "Qwen2.5 0.5B Instruct",
      "quantization": "Q4_K_M",
      "active": true
    }
  ]
}
```

### `POST /v1/chat/completions`

**cURL (streaming SSE):**
```bash
curl http://192.168.1.42:1234/v1/chat/completions \
  -H "Content-Type: application/json" \
  -H "Authorization: Bearer plm-YOUR_KEY" \
  -d '{
    "model": "curated_qwen25_05b",
    "messages": [{"role": "user", "content": "Hello from LAN!"}],
    "max_tokens": 512,
    "temperature": 0.7,
    "top_p": 0.9,
    "stream": true
  }'
```

**Python (`openai` SDK):**
```python
from openai import OpenAI

client = OpenAI(base_url="http://192.168.1.42:1234/v1", api_key="not-needed")
stream = client.chat.completions.create(
    model="curated_qwen25_05b",
    messages=[{"role": "user", "content": "Explain mmap briefly."}],
    stream=True,
)
for chunk in stream:
    print(chunk.choices[0].delta.content or "", end="")
```

**JavaScript (`fetch`):**
```javascript
const res = await fetch("http://192.168.1.42:1234/v1/chat/completions", {
  method: "POST",
  headers: {
    "Content-Type": "application/json",
  },
  body: JSON.stringify({
    model: "curated_qwen25_05b",
    messages: [{ role: "user", content: "Hi!" }],
    stream: false,
  }),
});
console.log(await res.json());
```

**Error responses** follow OpenAI's JSON structure (`{ "error": { "message": "...", "type": "invalid_request_error", "code": "..." } }`) with HTTP codes `400`, `401` (`invalid_api_key`), `404` (`not_found`), `500` (`server_error`), and `503` (`model_not_loaded`).

### Android Permissions Declared
- `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE` (install-time; HF downloads & LAN IP lookup)
- `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC` (keeps `LocalApiService` alive in background)
- `POST_NOTIFICATIONS` (runtime-requested on Android 13+ when starting the server)
- *Zero broad storage permissions* (`READ_EXTERNAL_STORAGE` / `MANAGE_EXTERNAL_STORAGE` are not requested).

---

## Application Screenshots & Demo

No captured app screenshots or hosted demo video links are currently committed in this repository.

Bundled visual assets present in the source tree:
- App icon artwork: `app/src/main/res/drawable/app_icon_node_1797993720626.jpg`
- Obsidian console hero banner: `app/src/main/res/drawable/img_console_hero_1797993720880.jpg`

*(To add screenshots later, capture PNGs from a physical device or emulator and store them under a `docs/screenshots/` folder, then reference them here with relative links.)*

---

## Deployment Instructions

### Signed Release APK / App Bundle (AAB)
Export your signing credentials and build with Gradle:

```bash
export KEYSTORE_PATH=/path/to/my-upload-key.jks
export STORE_PASSWORD=<your-store-password>
export KEY_PASSWORD=<your-key-password>

# Release APK
./gradlew :app:assembleRelease

# Google Play App Bundle (AAB)
./gradlew :app:bundleRelease
```

Artifacts are written to:
- `app/build/outputs/apk/release/app-release.apk`
- `app/build/outputs/bundle/release/app-release.aab`

Note that `isMinifyEnabled` is currently `false` in `app/build.gradle.kts` (`proguard-rules.pro` has default commented templates).

---

## Testing Instructions

Run local JVM unit and Robolectric tests:
```bash
./gradlew :app:testDebugUnitTest
```

Run instrumented tests on a connected Android device or emulator:
```bash
./gradlew :app:connectedDebugAndroidTest
```

### Current Test Coverage Note
The repository currently contains starter template tests only:
- `ExampleUnitTest.kt` (basic JUnit assertion)
- `ExampleRobolectricTest.kt` (context string check with Robolectric SDK 36)
- `ExampleInstrumentedTest.kt` (package name assertion)

Dedicated unit/integration tests for `ChatTemplateFormatter`, `OpenAiHttpServer`, `ModelRepository`, and ViewModels are planned (see [Future Development Roadmap](#future-development-roadmap)).

---

## Known Limitations

Documented transparently from inspecting the actual source code:

- **Sampler parameters in `llamacpp-kotlin:0.5.3`**: `temperature`, `topP`, `topK`, and `repeatPenalty` are persisted in Room (`chat_sessions`) and parsed by `OpenAiHttpServer`, but `LlamaHelper.predict(prompt)` in the current wrapper version does not accept per-call sampler arguments. `maxTokens` is enforced by aborting after `maxTokens` streamed chunks (which may differ slightly from exact tokenizer count).
- **Single-flight inference only**: `ModelRuntimeManager` serializes Chat and HTTP Server requests with a `Mutex`. Concurrent `/v1/chat/completions` calls wait on the active lock rather than running in parallel or returning an immediate `429`.
- **Single-model memory & manual switching**: The `model` field sent to `/v1/chat/completions` or `/v1/completions` is logged and echoed in responses, but inference always uses whichever GGUF model is currently loaded in RAM.
- **No TLS/HTTPS on the embedded server**: `OpenAiHttpServer` binds plain HTTP (`NanoHTTPD`). Use `Localhost` mode or trusted private Wi-Fi networks, and enable Bearer API key auth on shared LANs.
- **No active `Stream` / `Thread` persistence on server restart**: Port and interface (`hostMode`) changes take effect after stopping and restarting the server; auth key and CORS toggles update live.
- **Model rename/edit UI & custom preset creation**: `ChatRepository.renameSession()` and `PresetDao.upsert()` exist in the data layer, though dedicated rename-chat and custom-preset creator dialogs are not yet wired into `ChatScreen`.
- **ProGuard/R8 rules**: Release minification (`isMinifyEnabled`) is currently disabled.

---

## Future Development Roadmap

- [ ] **Custom sampler wiring**: Upgrade/extend the `LlamaEngine` backend to pass `temperature`, `top_p`, `top_k`, `repeat_penalty`, and true `n_predict` token limits directly to native `llama.cpp`.
- [ ] **Automated test suite**: Add JUnit/Robolectric tests for `ChatTemplateFormatter`, `evaluateFit`, `ModelRepository` GGUF magic validation, and `OpenAiHttpServer` route/auth/SSE contracts.
- [ ] **Chat UX polish**: Wire UI dialogs for renaming chat threads, creating/deleting custom prompt presets, and switching loaded models dynamically via the API `model` parameter.
- [ ] **Multimodal vision support**: Leverage `.mmproj` multimodal support available in `llamacpp-kotlin` for on-device image Q&A.
- [ ] **Background download service**: Move resumable model downloads into `WorkManager` or a dedicated foreground download worker so large files reliably finish while backgrounded.
- [ ] **Hardware acceleration**: Explore optional Vulkan / OpenCL GPU offload on supported Qualcomm/ARM devices.

---

## Contribution Guidelines

Contributions are welcome! To keep the codebase clean and consistent:

1. Fork the repository and create a feature branch (`git checkout -b feat/your-feature`).
2. Follow official Kotlin style (`kotlin.code.style=official`) and keep Compose UI modular and under 500 lines per file.
3. Preserve `48.dp` minimum touch targets, `contentDescription` labels, and `testTag` identifiers on interactive controls.
4. Do not commit `.env`, `debug.keystore`, API keys, or downloaded `.gguf` weights.
5. Verify compilation with `./gradlew :app:assembleDebug` and run `./gradlew :app:testDebugUnitTest` before opening a pull request.
6. Use clear conventional commit messages (e.g., `feat:`, `fix:`, `docs:`, `test:`).

---

## License Information

No `LICENSE` file is currently present in the repository root. Until a license is added by the repository owner, all rights remain reserved by the author.

*(Third-party dependencies remain subject to their respective upstream licenses, including Apache 2.0 for AndroidX/OkHttp/Kotlin and BSD-3-Clause for NanoHTTPD.)*

---

## Author & Credits

- **Maintainer**: PocketLM Studio repository maintainer (`thamansai97@gmail.com`)
- **Application ID**: `com.aistudio.pocketlm.vxqkra`

---

## Acknowledgements

- [ggml-org / llama.cpp](https://github.com/ggml-org/llama.cpp) for enabling efficient quantized CPU LLM inference everywhere.
- [ljcamargo / kotlinllamacpp](https://github.com/ljcamargo/kotlinllamacpp) for packaging Android `llama.cpp` JNI binaries as `io.github.ljcamargo:llamacpp-kotlin`.
- [Hugging Face Hub](https://huggingface.co/) and community quantizers (such as `bartowski`, `Qwen`, and `HuggingFaceTB`) for open-weight mobile GGUF models.
- [NanoHTTPD](https://github.com/NanoHttpd/nanohttpd) for the compact embedded Java HTTP server.
- [Android Developers & Jetpack Compose](https://developer.android.com/compose), Room, DataStore, and Material 3.
- Google Fonts (`Space Grotesk`, `Inter`, and `JetBrains Mono`) bundled locally in `app/src/main/res/font/`.
