# 한자 합성 (Hanja Merge) — Claude Code 작업 안내

한국인이 **일본 상용한자**를 부품 합성 게임 + 단어장(간격 반복) + 손글씨 쓰기로 익히는 안드로이드 앱.
개발자: 이진식(GitHub hom237). 해군 복무 중이라 **주로 폰(Claude 앱 Code 탭)으로 작업**함 → 답은 짧게, 한국어로.

자세한 기획·결정 기록은 `docs/` 에 있음 (원본은 claude.ai 프로젝트 「한자」의 문서):
- `docs/진행현황.md` — 기능 명세, 할 일(TODO), 결정 사항, 손글씨 인식 교훈 ← **작업 전에 관련 부분 꼭 읽기**
- `docs/앱배포.md` — 빌드·배포·수익화 방향
- `docs/상용한자-확장.md` — 2,136자 데이터를 만든 방식, 자동 분해·모양 대체

## 구조
- `web/index.html` — **게임 전체(원본)**. 순수 HTML/CSS/JS 한 파일, 약 4.3MB. React 등 프레임워크 없음
  - 12-20부터 이 파일이 원본. claude.ai 아티팩트(옛 프로토타입)는 더 이상 고치지 않음
- `app/native.js` — 앱에서만: 파일 공유(Filesystem+Share 플러그인으로 navigator.share 대체), 휴대폰 뒤로가기(DLG_BACK → closeDlg → 앱 종료)
- `app/updater.js` — 앱에서만: GitHub Releases의 version.json으로 새 버전 알림(APK 직접 배포용)
- `scripts/prepare-web.mjs` — web/index.html → www/ 복사 + native.js·updater.js 붙임
- `.github/workflows/release-apk.yml` — main에 `web/**`·`app/**`·설정이 푸시되면 APK 빌드 → 서명 → Releases 게시
- Capacitor 7, appId `com.hanjamerge.app`(바꾸지 말 것), `android/` 폴더는 빌드 때마다 새로 만들어서 저장소에 없음

## web/index.html 지도 (줄 번호는 대략, 바뀔 수 있음)
- ~630: 진동(NATIVE·VIBE·haptic) / ~652 `BASE`·`COMP`(기본 카드·합성식) / ~1176 `STAGES`(29단계) / ~1209 `BASE_X`·`COMP_X`(상용 확장)
- ~3150: `STROKES`(획수) · `D`(글자 정보: hun 훈, eum 음, on 음독, kun 훈독) · `RAD` · `POS`(부품 배치) · `EXW`(예시 단어) · `TYPE`
- ~3166: `SAVE='hanja-merge-v1'`(localStorage 저장 키, 상태 객체 `S`, `save()`) / ~3192 `DLG_BACK`·`openDlg`·`closeDlg`
- ~3251 `GOO`(찰싹 붙기) · `MATE`(짝 카드 반짝이기) · 힌트(`HINT_MAX`)
- ~3516 `NOTE` IIFE: 단어장 전부 (PAGE, SHEET, openList, openNote, listMode, editMode, flipMode, writeMode, mkPad, noteSettings, 간격 반복 sr* 함수, `window.INK` 손글씨 기록)
- ~4069 `KV`(KanjiVG 획 데이터, **한 줄이 2.7MB** — 통째로 읽거나 출력하지 말 것) · `TPL`(인식용 템플릿) · 인식(recognizeIn, prepUser, alignFree, sdist) · 진단(diagWrite, partSwap, `DG_AVG`)
- ~4461 도감 검색(초성 등) · ~4898 온보딩

## 작업 규칙
- **큰 줄 주의**: 4069~4070줄(KV)은 수백만 자. grep/sed 결과에 이 줄이 통째로 찍히지 않게 `grep -o '패턴.\{0,80\}'`처럼 잘라서 볼 것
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

## 추천 첫 작업: web/index.html 나누기
4.3MB 한 파일이라 고치기 무겁다. 동작은 그대로 두고 나눈다:
- `web/data/*.js` (KV, TPL 원본, D, COMP, BASE, STAGES, POS, EXW 등 데이터) / `web/game.js` / `web/style.css` / `web/index.html`(뼈대)
- `scripts/prepare-web.mjs`가 `web/` 폴더 전체를 `www/`로 복사하게 바꾸기
- 전후로 헤드리스 크롬에서 같은 결과인지 확인(콘솔 에러 0, 합성·도감·단어장·써 보기 동작)
- 기존 사용자 저장 데이터(localStorage 키 `hanja-merge-v1`, `hm-ink`, `hm_vibe`, `hm_mate`, `hm_onboarded`)는 그대로 읽혀야 함

## 그다음 할 일 (출시 전 개발, 12-20 정함 · 위에서부터)
1. **한자 글꼴을 앱에 넣기** — 지금 Noto Serif JP를 fonts.googleapis.com에서 불러옴 → 오프라인(부대 등)에선 폰 기본 글꼴로 떨어져 한국·중국식 자형이 나올 수 있음(신자체 앱에 치명적). 게임에 나오는 글자만 남긴 서브셋 글꼴(woff2)을 `web/`에 넣고 `@font-face`로 로컬 우선. 화면 문구용 한글 글꼴도 외부에서 불러오면 같이 처리
2. **학습 기록 백업·복원** — 진행이 전부 localStorage에만 있어 앱 삭제·폰 변경 시 사라짐. 설정에 「백업 내보내기 / 불러오기」(S 전체 + hm-ink 등, JSON 파일). 내보내기는 `INK.exp()`와 같은 방식(앱에선 app/native.js의 공유로 감), 불러오기는 파일 선택 → 확인 후 덮어쓰기
3. **오류 기록** — `window.onerror`·`unhandledrejection`을 localStorage에 최근 50개 쌓고(시각, 메시지, 위치, 앱 버전), 손글씨 기록·백업 내보내기 파일에 같이 담기. 동기 테스트 때 원인 찾기용
4. **앱 아이콘·시작 화면** — 지금 Capacitor 기본 아이콘. `assets/icon.png`(1024px)·`assets/splash.png`를 두고 워크플로에서 `@capacitor/assets`로 생성. 아이콘 그림은 사용자와 정하기
- 있으면 좋은 것: 상태바 색을 게임 바탕에 맞추기(@capacitor/status-bar)·위아래 안전 영역 확인 / 첫 실행 1~2초 로딩 화면 / 개인정보처리방침 페이지(GitHub Pages, "데이터를 서버로 보내지 않음" — Play 출시에 필요)
- 참고: AI 해설은 Gemini API 키 방식이라 인터넷 필요(설정에서 켜는 사람만)
