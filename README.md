# 한자 합성 — 안드로이드 앱 (Capacitor)

웹으로 만든 게임(한 파일 HTML)을 안드로이드 앱으로 감싸고, **GitHub Actions가 APK를 빌드해서 GitHub Releases에 올리는** 저장소예요.
앱은 켜질 때 최신 릴리스를 확인해서, 새 버전이 있으면 "새 버전이 나왔어요" 바텀시트를 띄워요.

- 앱 이름: 한자 합성
- 패키지: `com.hanjamerge.app` (Google Play에 한 번 올리면 못 바꿔요. 바꿀 거면 그 전에 `capacitor.config.json`에서)
- 순서: **① APK로 먼저 나눠 주기** → ② 나중에 Google Play

## 폴더

| 경로 | 내용 |
|---|---|
| `web/index.html` | **게임 파일** (아티팩트에서 받은 HTML을 이 이름으로 넣기) |
| `app/updater.js` | 앱 안 업데이트 확인(바텀시트). 빌드 때 게임 HTML에 자동으로 붙음 |
| `scripts/prepare-web.mjs` | `web/` → `www/` 복사 + 업데이트 스크립트 붙이기 |
| `scripts/make-version-json.mjs` | 릴리스용 `version.json`·설명 만들기(커밋 메시지 → 변경 사항) |
| `.github/workflows/release-apk.yml` | 빌드 → 서명 → 릴리스 자동화 |

## 처음 한 번만 하는 준비

### 1) GitHub 저장소 만들기
이 폴더를 새 저장소로 올려요. 비공개 저장소면 앱이 릴리스를 못 읽으니 **공개(Public)** 로 만들어요.
(게임 코드를 공개하기 싫으면: 코드는 비공개 저장소에, 릴리스만 올릴 공개 저장소를 따로 두는 방법도 있어요 — 필요하면 말해 주세요)

### 2) 게임 파일 넣기
프로토타입 아티팩트에서 HTML을 내려받아 `web/index.html` 로 저장해요.

### 3) 서명 키 만들기 (PC에서, JDK의 keytool)
```bash
keytool -genkeypair -v -keystore release.keystore -alias hanja \
  -keyalg RSA -keysize 2048 -validity 10000
# 비밀번호 두 개(키 저장소·키)를 정하고 기억해 두기
base64 -w0 release.keystore > keystore.b64     # macOS는: base64 -i release.keystore > keystore.b64
```
> ⚠️ **이 키 파일과 비밀번호를 잃어버리면 같은 앱으로 업데이트를 못 해요.** 클라우드·USB 두 곳 이상에 보관하세요. 저장소에는 절대 올리지 마세요(`.gitignore`에 막아 둠).

### 4) 저장소 Secrets 넣기
GitHub 저장소 → Settings → Secrets and variables → Actions → New repository secret

| 이름 | 값 |
|---|---|
| `KEYSTORE_BASE64` | `keystore.b64` 파일 내용 전체 |
| `KEYSTORE_PASSWORD` | 키 저장소 비밀번호 |
| `KEY_ALIAS` | `hanja` (위에서 정한 alias) |
| `KEY_PASSWORD` | 키 비밀번호 |

## 배포하기 (매번)

1. 게임을 고쳤으면 `web/index.html` 을 새 파일로 바꾸고 커밋·푸시
2. Actions가 자동으로 빌드 → 몇 분 뒤 **Releases**에 `hanja-merge-0.1.0-b12.apk` 같은 파일이 올라옴
3. 이미 앱을 깐 사람은 앱을 켜면 업데이트 바텀시트가 떠요. 처음 깔 사람에겐 릴리스 페이지 주소를 보내 주면 돼요

- 손으로 돌리기: Actions 탭 → Release APK → Run workflow
- 빌드하기 싫은 커밋: 메시지에 `[skip ci]` (변경 사항 목록에선 이 표시를 지우고 보여 줌)

## 버전 번호

- **versionName** (예: `0.1.0`): `package.json` 의 `version`. 큰 변화가 있을 때 직접 올려요 (`0.1.0` → `0.2.0`)
- **versionCode** (예: `12`): Actions가 돈 횟수. 자동으로 매번 1씩 커지고, 앱은 이 숫자로 새 버전인지 비교해요
- 릴리스 태그: `v0.1.0-b12`

## 휴대폰에 설치할 때

- 릴리스 페이지에서 APK를 누르면 내려받기 → 설치. 처음엔 '이 출처의 앱 설치 허용'을 켜야 해요
- 같은 서명 키로 만든 APK끼리만 덮어쓰기 업데이트가 돼요

## 내 PC에서 빌드해 보기 (선택)

```bash
npm install
npm run prepare-web
npx cap add android      # 처음 한 번
npx cap sync android
npx cap open android     # Android Studio에서 실행
```

## 다음 단계: Google Play

1. 빌드를 APK 대신 **AAB**로: `./gradlew bundleRelease`
2. Play Console에서 **Play 앱 서명**을 켜고, 지금 만든 키를 '업로드 키'로 써요
3. Play 버전에서는 `app/updater.js`(APK 직접 설치)를 빼고, Google Play **In-App Updates**로 바꿔요 — Play 정책상 스토어 앱이 APK를 직접 받아 설치하면 안 돼요
4. 아이콘·스플래시(`@capacitor/assets`), 개인정보처리방침 주소, 스크린샷 준비
