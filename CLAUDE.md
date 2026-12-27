# 한자 합성 (Hanja Merge) — Claude Code 작업 안내

한국인이 **일본 상용한자**를 부품 합성 게임 + 단어장(간격 반복) + 손글씨 쓰기로 익히는 안드로이드 앱.
개발자: 이진식(GitHub hom237). 해군 복무 중이라 **주로 폰(Claude 앱 Code 탭)으로 작업**함 → 답은 짧게, 한국어로.

자세한 기획·결정 기록은 `docs/` 에 있음 (원본은 claude.ai 프로젝트 「한자」의 문서):
- `docs/진행현황.md` — 기능 명세, 할 일(TODO), 결정 사항, 손글씨 인식 교훈 ← **작업 전에 관련 부분 꼭 읽기**
- `docs/앱배포.md` — 빌드·배포·수익화 방향
- `docs/상용한자-확장.md` — 2,136자 데이터를 만든 방식, 자동 분해·모양 대체
- `docs/네이티브전환.md` — **12-26 결정: Kotlin/Compose로 다시 만들기** 계획

## 구조
- `web/` — **게임 원본**. 순수 HTML/CSS/JS, React 등 프레임워크 없음 (12-20에 4.3MB 한 파일 → 아래처럼 나눔. claude.ai 아티팩트(옛 프로토타입)는 더 이상 고치지 않음)
  - `index.html` 뼈대(화면 요소 + 스크립트 불러오는 순서) / `style.css` / `game.js` 게임 코드 전부
  - `data/*.js` 데이터: `hanja.js`(BASE·COMP·STAGES·BASE_X·COMP_X) · `rad.js`(RAD) · `pos.js`(POS) · `exw.js`(EXW) · `kv.js`(KV) · `radko.js`(RADKO)
  - 모두 일반 `<script>`라 전역 이름을 그대로 나눠 씀. **data/*.js → game.js 순서**로 불러옴(game.js가 D·TPL·STROKES를 데이터에서 계산)
- `app/native.js` — 앱에서만: 파일 공유(Filesystem+Share 플러그인으로 navigator.share 대체), 휴대폰 뒤로가기(DLG_BACK → closeDlg → 앱 종료)
- `app/updater.js` — 앱에서만: GitHub Releases의 version.json으로 새 버전 알림(APK 직접 배포용)
- `plugins/digital-ink/` — **Kotlin Capacitor 플러그인**(Google ML Kit Digital Ink 손글씨 인식, JS에선 `Capacitor.Plugins.DigitalInk`: status·download·deleteModel·recognize). package.json에 `file:` 의존성이라 `npx cap sync`가 자동으로 붙임. 이 환경에선 안드로이드 빌드가 안 되니 컴파일은 PR 빌드(Actions)로 확인
- `scripts/prepare-web.mjs` — web/ 폴더 전체 → www/ 복사(.md 빼고) + native.js·updater.js 붙임
- `.github/workflows/release-apk.yml` — main에 `web/**`·`app/**`·`plugins/**`·설정이 푸시되면 APK 빌드 → 서명 → Releases 게시
- `.github/workflows/pr-build.yml` — PR마다 디버그 APK 빌드(컴파일 확인) → Actions 실행 화면 Artifacts에 시험용 APK. 앱 ID `com.hanjamerge.app.test`·이름 '한자 합성 (시험)'이라 원래 앱과 따로 깔림(기록도 따로)
- `native/` — **네이티브 앱(Kotlin + Compose, 전환 중)**. 지도·빌드는 `native/README.md`. 데이터는 `scripts/native-data.mjs`가 web/data → `native/app/src/main/assets/data/*.json`(빌드 때 생성, 저장소에 없음). 글꼴은 `scripts/native-font.py`로 자른 Noto Serif JP. PR 빌드 `.github/workflows/native-pr.yml`(단위 테스트 + 시험 APK, 앱 ID `com.hanjamerge.app.native`) · main에 합치면 `native-release.yml`이 서명 APK를 Releases 시험판(태그 `native-v…`, latest 아님)으로 올림. 웹 릴리스는 `v*` 태그만 봄
- Capacitor 7, appId `com.hanjamerge.app`(바꾸지 말 것), `android/` 폴더는 빌드 때마다 새로 만들어서 저장소에 없음

## web/game.js 지도 (줄 번호는 대략, 바뀔 수 있음)
- ~6: 진동(NATIVE·VIBE·haptic) / ~22 `STROKES`(획수) · `D`(글자 정보: hun 훈, eum 음, on 음독, kun 훈독, BASE·COMP로 만듦) · `radOf` · `RECIPE` · `TYPE`
- ~38: `SAVE='hanja-merge-v1'`(localStorage 저장 키, 상태 객체 `S`, `save()`) / ~64 `DLG_BACK`·`openDlg`·`closeDlg`
- ~123 `GOO`(찰싹 붙기) · ~243 `MATE`(짝 카드 반짝이기) · ~311 힌트(`HINT_MAX`)
- ~388 `NOTE` IIFE: 단어장 전부 (PAGE, SHEET, openList, openNote, listMode, editMode, flipMode, writeMode, mkPad, noteSettings, 간격 반복 sr* 함수, `window.INK` 손글씨 기록)
- ~893 픽셀 인식 / ~943 획 인식: `TPL`(KV로 만든 인식용 템플릿) · recognizeIn, prepUser, alignFree, sdist · 진단(diagWrite, partSwap, `DG_AVG`)
- 획 인식 바로 아래 `MLK`(ML Kit 연결: state·cands·download, 웹·모델 없음·실패면 null) · `MLK_WEAK`(ML Kit이 모를 수 있는 비상용·부품 258자 → 기존 방식) · `mlRankOk`·`mlSimpler`·`inkJudge` · `mlkOffer`(모델 받기 안내)
  - 판정: ML Kit 1위면 맞음, 3위 안이면 획수가 맞고 앞 순위에 LOOK 짝이 없을 때만. 획수·획순·방향·부품 자리 피드백은 diagWrite·strokeFeedback 그대로
  - 획 좌표는 `[x, y, 시각ms]`(시각은 ML Kit용, 기존 코드는 x·y만 읽음). 손글씨 기록에 `by`(ml/old)·`ml`(후보 5개)도 남김
- ~1331 도감 검색(초성 등) · ~1768 온보딩

## 작업 규칙
- **큰 줄 주의**: `web/data/*.js`는 한 줄이 수만~수백만 자(`kv.js`는 3.3MB). 통째로 읽거나 grep/sed 결과에 찍히지 않게 `grep -o '패턴.\{0,80\}'`처럼 잘라서 볼 것
- 고친 뒤 확인: 헤드리스 크롬(Playwright)으로 열어 콘솔 에러 없는지 + 고친 화면 동작 확인. 손글씨는 마우스로 TPL 좌표를 그려서 시험 가능
- **손글씨 채점 기준은 가짜(흔든) 글씨로만 정하지 말 것** — 두 번 실패함(멀쩡한 言·心·力·目을 틀림 처리). 실제 손글씨 기록(설정 → 손글씨 기록 내보내기, `hanja-ink-*.json`)으로 맞출 것
- 신자체(일본 상용한자 자형) 기준. 한국 정자로 바꾸지 말 것
- 디자인: 게임 톤(종이색 바탕, 둥근 카드, Noto Serif JP) 유지. Anki 등 다른 앱 디자인을 그대로 따라 하지 말 것(사용자 요청). 기능만 참고
- 말투: 화면 문구는 쉬운 해요체 한국어
- 작업은 브랜치 → PR → main 합치기. main에 들어가야 APK가 빌드됨. 문서만 바꿀 땐 빌드 안 돎(경로 필터)
- 커밋에 `[skip ci]`를 넣으면 빌드 건너뜀
- 서명 키·비밀번호는 저장소에 절대 넣지 말 것(Secrets에만 있음)

## 지금 상태 (2026-12-20)
- 첫 APK v0.1.0-b1 빌드 성공 → 부대 동기들에게 배포해 테스트·손글씨 수집 예정
- 복무 중엔 **완전 무료(광고·결제 없음)** — 수익 기능 넣지 말 것(군인복무기본법 영리 업무 금지). 수익화는 전역 뒤
- 출시 전 최우선: 쓰기 채점·해설 정확도

## ★ 지금 최우선: 안드로이드 네이티브 전환 (12-26 결정)
- Capacitor(WebView) → **Kotlin + Jetpack Compose로 다시 만들기.** 계획·순서·기술 구성은 **`docs/네이티브전환.md`** (작업 전에 꼭 읽기)
- 진행: **① 12-26 PR**(뼈대·데이터·도감·상세, 검색은 웹과 결과 같음 확인) · **② 12-26 PR**(단어장·간격 반복 Room, 웹과 계산 같음 확인) · **③ 12-26 PR**(손글씨: ML Kit + 써 보기 채점, 웹과 채점 같음 확인) · **④ 12-26 PR**(합성 보드 + 한자 쓰기·힌트·？ 카드, 웹과 합성 결과 같음 확인)
- 순서: ① 뼈대·데이터·도감 → ② 단어장 → ③ 손글씨(ML Kit) → ④ 합성 보드 → ⑤ 마무리(온보딩·설정·업데이트·옛 기록 옮기기·바꿔 끼우기)
- 새 앱은 저장소 안 새 폴더(예: `native/`), 앱 ID `com.hanjamerge.app`·같은 서명 키
- **⑤ 때 같이 고칠 것 (12-27 폰에서 본 문제)**
  - 손글씨 모델 받기 진행 표시: ML Kit은 진행률(%)을 안 줌 → 받는 중(State.DL)에 움직이는 진행 바 + 지난 시간(0:42) + "약 20MB" 안내. 시작할 때 인터넷 없으면 바로 알림, 3분 넘으면 '다시 시도'. 설정과 쓰기 칸 안내(ModelOffer) 둘 다
  - 합성 보드: 한자 카드 아래 훈음이 잘림(카드가 내용에 맞는 크기로) · 위쪽 '정리' 버튼은 빼기(12-27 사용자 결정, Figma에서도 뺌) · 도감 버튼은 아이콘 없이 글자만('도감 3/2394'), 폭을 다 먹지 않게 · 오른쪽에 설정(톱니바퀴)
  - 전체 디자인은 사용자가 Figma로 따로 잡는 중(파일: https://www.figma.com/design/HMwzRxdiqszLs8bvqSOjU4 · 색 변수 Hanja Color = Hz, 글꼴 스타일, Tile 등 부품) → 나오면 그 디자인대로 테마·화면 바꾸기(그 전엔 큰 디자인 변경 말 것)
  - 아이콘: **Google Material Symbols(Rounded·채움)** 로 통일 (12-27 사용자 결정). 이모지 아이콘(📖📒💡🗑️⚙️ 등) → Material 아이콘으로 바꾸기. Compose는 `material-icons-extended`의 `Icons.Rounded.*`. **단어장 아이콘만 직접 그린 것**(12-27 사용자 스케치: 기울어진 단어 카드 2장 + 고리) → `docs/design/icon-wordcards.svg`(24×24, currentColor), Compose에선 VectorDrawable로 변환해 씀 · Figma 부품: Icon/menu_book(도감)·book_2(옛 단어장)·lightbulb(힌트)·edit(쓰기)·grid_view(정리)·delete·settings·add
- **(12-27 사용자 결정) 화면 정의(Figma)를 먼저 다 끝내고, 그 뒤에 앱을 만든다.** 화면 23개(A 합성 게임 7 · B 도감 3 · C 단어장 9 · D 설정·기타 4)의 정의는 **Claude Design 캔버스 「한자 합성 화면 정의」**(https://claude.ai/artifact/73uPNXcSgoMezCpjN7pAhK)에 있음 — Figma는 무료 한도 때문에 A 7개까지만(12-27). 사용자가 캔버스에서 고친 뒤 확정하면 그걸 기준으로 앱을 만듦. 화면 정의가 끝나기 전엔 화면·디자인 코드 작업 하지 말 것(기능 버그 수정은 괜찮음)
- 전환이 끝날 때까지 `web/`(지금 앱)은 손대지 않고 동기 테스트용으로 유지 — 기능 명세의 기준
- **아래 '그다음 할 일'은 전부 전환이 끝난 뒤에** (사용자 결정). ML Kit 인식은 ③단계에서 네이티브로 옮김

## 그다음 할 일 (출시 전 개발, 12-20 정함 · 위에서부터)
0. **(12-24 결정, 최우선) 손글씨 인식을 Google ML Kit Digital Ink로 바꾸기** — 12-25 Kotlin 플러그인으로 구현(PR). **남은 일: 폰에서 동작 확인, 손글씨 기록으로 옛 방식 vs ML Kit 정답률 비교, 판정 기준(몇 위까지) 맞추기** · 지금 직접 만든 획 비교는 진짜 손글씨에 약함: 冃를 안쪽 가로획 하나만 써도(끝에 찍힌 점이 획으로 셈) '잘 썼어요', 心을 잘 써도 '모양이 조금 달라요'. 기준값 조정으로는 둘 다 못 고침
   - ML Kit: 폰 안에서 도는 손글씨 인식(Gboard와 같은 기술), 일본어(`ja`) 지원, 모델은 처음 한 번 내려받기(약 20MB) 뒤 오프라인
   - 플러그인: 사용자가 Kotlin 직접 작성으로 정함(12-24). Capawesome 것은 이제 Capacitor 8용만 있음 → `plugins/digital-ink/`
   - 역할 나누기: **무슨 글자인가 = ML Kit 후보 목록**(획 좌표 + 쓴 시각을 넘김, 쓰기 칸 크기를 writing area로), **획순·획수 피드백 = 지금 코드(diagWrite·partSwap)**. 후보 중 가진 한자/정답 글자가 몇 위인지로 판정
   - 쓰는 곳 셋 다: 한자 쓰기(도면·🔒 안내), 단어장 써 보기 채점, 도면 따라 쓰기
   - 앱에서만 동작 → 웹 미리보기·모델 미다운로드·실패 시엔 지금 인식으로 대신(같은 함수 이름으로 감싸기). 모델 내려받기는 첫 실행/설정에서 안내(와이파이 권장 문구)
   - 확인: 손글씨 기록(`hanja-ink-*.json`)이 있으면 옛 방식 vs ML Kit 정답률 비교해서 PR에 적기
0-2. **(12-25 결정) 다른 앱에서 선택한 한자 바로 찾아보기** — 안드로이드 글자 선택 메뉴(⋮)에 「한자 합성」을 띄우는 `ACTION_PROCESS_TEXT`(시스템 수정 아님). 「공유」(ACTION_SEND text/plain)도 같이 받기
   - AndroidManifest에 intent-filter 추가: `android/`가 빌드 때마다 새로 생기므로 워크플로에서 끼워 넣거나 `android/`를 저장소에 두기(ML Kit 작업 때 정한 방식을 따름)
   - Kotlin: 넘어온 글자(EXTRA_PROCESS_TEXT)를 웹으로 전달 → 게임이 도감 상세(openDetail)를 띄움. 앱이 이미 켜져 있을 때(onNewIntent)도 처리
   - 1차: 앱이 열리며 도감 상세 / 2차(가능하면): 보던 앱 위에 반투명 액티비티로 작은 카드만 띄우고 닫으면 원래 앱으로
   - 여러 글자를 선택하면 한자만 골라 글자별 카드 목록, 가나·영문은 무시. 도감(2,394자)에 없는 글자는 "아직 도감에 없어요". 못 만든 글자도 뜻·읽기는 보여 줌(？ 카드처럼)
   - 목적: JLPT 학습자가 일본어 글을 읽다 모르는 한자를 바로 확인 → 매일 앱을 여는 계기
0-3. **(12-26, 출시 뒤 첫 큰 기능) 선택한 문장 → 후리가나·한글 발음·번역·단어 풀이** — 0-2(선택한 한자 → 도감)를 문장 단위로 넓힘. 참고: 사용자가 보여 준 일본 뉴스 학습 영상(문장 위 후리가나, 아래 한글 발음, 맨 아래 한국어 번역)
   - 후리가나: 일본어 형태소 분석기(Kuromoji 등, 오프라인)로 단어 나누기 + 읽기
   - 한글 발음: 가나 → 한글 변환 규칙(직접 구현)
   - 문장 번역: ML Kit Translation(일→한, 폰 안에서, 모델 한 번 내려받기)
   - 한자: 기존 도감 데이터(눌러서 도감 상세)
   - **단어 뜻**: 무료 일한 사전이 없음(JMdict는 일→영, 네이버 등은 저작권) → ① 기본: 단어의 한자별 훈음 조합(東 동녘 동 + 北 북녘 북) ② JMdict 영어 뜻을 ML Kit로 한국어 번역(라이선스 CC BY-SA 표시) ③ 선택: AI 풀이(온디바이스/Gemini 키, '사실은 데이터, 말은 AI' 원칙대로 검증)
   - 범위가 커서 출시 뒤에. 앱이 '일본어 읽기 도우미'로 매일 쓰이게 하는 기능
1. **한자 글꼴을 앱에 넣기** — 지금 Noto Serif JP를 fonts.googleapis.com에서 불러옴 → 오프라인(부대 등)에선 폰 기본 글꼴로 떨어져 한국·중국식 자형이 나올 수 있음(신자체 앱에 치명적). 게임에 나오는 글자만 남긴 서브셋 글꼴(woff2)을 `web/`에 넣고 `@font-face`로 로컬 우선. 화면 문구용 한글 글꼴도 외부에서 불러오면 같이 처리
2. **학습 기록 백업·복원** — 진행이 전부 localStorage에만 있어 앱 삭제·폰 변경 시 사라짐. 설정에 「백업 내보내기 / 불러오기」(S 전체 + hm-ink 등, JSON 파일). 내보내기는 `INK.exp()`와 같은 방식(앱에선 app/native.js의 공유로 감), 불러오기는 파일 선택 → 확인 후 덮어쓰기
3. **오류 기록** — `window.onerror`·`unhandledrejection`을 localStorage에 최근 50개 쌓고(시각, 메시지, 위치, 앱 버전), 손글씨 기록·백업 내보내기 파일에 같이 담기. 동기 테스트 때 원인 찾기용
4. **앱 아이콘·시작 화면** — 지금 Capacitor 기본 아이콘. `assets/icon.png`(1024px)·`assets/splash.png`를 두고 워크플로에서 `@capacitor/assets`로 생성. 아이콘 그림은 사용자와 정하기
- 있으면 좋은 것: 상태바 색을 게임 바탕에 맞추기(@capacitor/status-bar)·위아래 안전 영역 확인 / 첫 실행 1~2초 로딩 화면 / 개인정보처리방침 페이지(GitHub Pages, "데이터를 서버로 보내지 않음" — Play 출시에 필요)
- 참고: AI 해설은 Gemini API 키 방식이라 인터넷 필요(설정에서 켜는 사람만)
