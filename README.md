# Needle Android — 초경량 온디바이스 툴-콜링 에이전트

Cactus Compute의 **Needle 2**(45M 파라미터, 14MB 단일 바이너리, ~28MB RAM) 엔진을
Android에 내장한 **완전 오프라인 툴-콜링 에이전트** PoC.

- **엔진**: `libneedle.a` (Android arm64 정적 라이브러리) → JNI 브리지로 정적 링크
- **모델**: 단일 `.cact` 바이너리, 툴 콜은 **바이트 레벨 문법-제약 디코딩**으로 항상 유효한 JSON
- **오프라인**: 네트워크 권한 자체가 없음 — 모든 추론이 기기 내부에서 수행
- **도구**: 조명 제어(`set_lights`), 계산기(`calculate`), 상태 조회(`get_room_status`) 데모

## 아키텍처

```
┌──────────────────────────────────────────────┐
│  Kotlin (Compose UI + ToolRegistry)          │
│  · 채팅 전사 · 도구 실행 · 상태 패널          │
└───────────────┬──────────────────────────────┘
                │ JNI (System.loadLibrary("needlebridge"))
┌───────────────▼──────────────────────────────┐
│  needle_jni.cpp (JNI 브리지)                 │
│  needle_init / complete / reset / load       │
└───────────────┬──────────────────────────────┘
                │ 정적 링크 (CMake)
┌───────────────▼──────────────────────────────┐
│  libneedle.a (45M 모델 · ~28MB RAM)          │
└──────────────────────────────────────────────┘
```

## 소스 구조

```
app/src/main/
├── cpp/
│   ├── needle_jni.cpp      # JNI 브리지 (needle.h C API 래핑)
│   └── CMakeLists.txt      # libneedle.a 정적 링크
├── jniLibs/arm64-v8a/
│   ├── libneedle.a         # Cactus-Compute/needle2 에서 배포되는 정적 라이브러리
│   └── needle.h            # C API 헤더
└── java/com/insytics/needle/
    ├── MainActivity.kt     # Compose 채팅 UI + 에이전트 초기화
    ├── NeedleEngine.kt     # JNI 바인딩 (object)
    ├── NeedleAgent.kt      # 툴-콜링 루프 (Python agent.run() 미러)
    ├── ToolSpec.kt         # JSON-Schema 툴 정의
    └── ToolRegistry.kt     # 도구 실행 로직 (조명/계산기)
```

## 빌드 (PC 없이 — GitHub Actions)

이 proot 환경에는 JDK/Android SDK/Gradle이 없으므로, **GitHub Actions**에서
APK를 빌드합니다. `libneedle.a`는 repo에 커밋되어 있어 NDK+CMake만 있으면 됩니다.

1. 저장소에 push:
   ```bash
   git init && git add -A && git commit -m "feat: needle android agent scaffold"
   git remote add origin https://github.com/<you>/<repo>.git
   git push -u origin main
   ```
2. GitHub Actions → "Build Android APK" 실행 (또는 `gh workflow run ...`)
3. 완료 후 **Artifacts → needle-app-debug/app-debug.apk** 다운로드
   ```bash
   LATEST=$(gh run list --repo <you>/<repo> --workflow "Build Android APK" --status success --limit 1 --json databaseId --jq '.[0].databaseId')
   gh run download "$LATEST" --repo <you>/<repo> --dir /tmp/apk
   ```
4. 기기 설치 (디버그 서명 → 바로 설치 가능)
   ```bash
   adb install /tmp/apk/app-debug.apk
   ```

### 릴리즈 배포 (선택)
GitHub Release로 올리면 기기 브라우저에서 직접 다운로드할 수 있습니다.

## 실행 & 사용

- 앱 실행 → 하단 입력창에 `turn on the kitchen light` 입력
- Needle이 `set_lights` 툴을 호출 → 로컬에서 실행 → 결과를 다시 모델에 피드백
- 상단 패널에 현재 조명 상태 표시
- `Reset` 버튼으로 대화 초기화 (툴은 유지)

## 크레딧

- 엔진/모델: [Cactus Compute Needle 2](https://github.com/cactus-compute/needle) (Apache-2.0)
- 이 PoC: Insytics (인사이틱스) 온디바이스 AI 사업 방향의 초경량 티어
