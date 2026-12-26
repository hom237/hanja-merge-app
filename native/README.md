# 한자 합성 — 네이티브 앱 (Kotlin + Jetpack Compose)

`docs/네이티브전환.md`의 계획대로 웹 앱(`web/` + Capacitor)을 다시 만드는 곳이에요. 기능과 규칙은 웹 앱이 기준이에요.

## 지금 단계: 3단계 (손글씨)
- ✍️ 써 보기(단어장 셋째 탭): 훈음·읽기·획수만 보고 쓰기 칸에 쓰기 → 「제출하기」로 채점. 되돌리기·지우기·정답 보기, 틀리면 이유 + 획순 그림 + 다시 써 보기, 「사실 틀리게 썼어요 / 맞게 쓴 것 같아요」(채점 오류 표시)
- 채점: 무슨 글자인가 = **ML Kit Digital Ink**(일본어 모델, 쓰기 칸 위 안내·설정에서 받기, 약 20MB) · 획수·획순·방향·부품 자리 = `ink/InkMatch`(웹 `diagWrite`·`partSwap`·획 비교 그대로). 모델이 없거나 ML Kit 이 모를 수 있는 글자(`MLK_WEAK` 258자)면 옛 획 비교로
- 손글씨 기록: 낸 글씨를 폰에 최근 600개(`files/ink.json`, 웹 `hm-ink`와 같은 모양) → 단어장 설정 「손글씨 기록 내보내기」로 `hanja-ink-날짜.json` 공유
- 한자 쓰기(도면·🔒 안내)·도면 따라 쓰기는 합성 보드에 붙어 있어서 4단계에서

## 2단계 (단어장)
- 단어장: 여러 개 만들기(이름 + 가진 한자 고르기), 상세 위 📒로 담기/빼기(저장 위치 시트), 목록(잘 모르는 글자가 위로·꼬리표·기억 막대)
- 🃏 맞히기: 간격 반복(웹 `srNext`와 같은 계산 — 1분·10분 학습 단계, 다시/어려움/괜찮음/쉬움, 하루 새 글자, 새벽 4시 하루 경계), 다 보면 약한 글자 연습
- ⚙️ 설정: 학습률(4색 막대), 이름, 하루 새 글자, 한자 빼기(탭 / 꾹 눌러 끌기로 여러 개), 삭제
- 저장: Room(`hanja.db` — 단어장·학습 기록·하루 새 글자 수)

## 1단계 (뼈대 + 데이터 + 도감)
- 도감: 단계별 / 부수별(접기 기억), 검색(한자·훈음·초성·가나, 웹 `bookSearch`와 결과 같음)
- 상세: 종류, 훈음·음독·훈독, 예시 단어, 합성식(재료를 누르면 그 글자로), 획순 애니메이션(뜻·소리 색), 해설, 이 글자가 들어가는 합성 한자
- 게임 진행(가진 한자)은 아직 없어서 도감은 모든 글자를 펼쳐 보여 줘요 (합성 보드는 4단계)

## 폴더
| 경로 | 내용 |
|---|---|
| `app/src/main/java/com/hanjamerge/app/` | `MainActivity`(화면 이동) · `HanjaApp`(데이터 저장소) |
| `…/data/` | `Models`(글자·단계·부수 묶음·획) · `HanjaParser`(JSON 읽기) · `HanjaRepository`(assets에서 한 번 읽어 둠) |
| `…/book/` | `BookScreen`·`BookViewModel`·`BookPrefs`(DataStore) · `BookSearch`(검색, 안드로이드 없이 테스트됨) |
| `…/detail/` | `DetailScreen` · `StrokeOrder`(획순 그림, 웹 `kvFigure` 색 규칙) |
| `…/srs/` | `Srs`(간격 반복 계산, 안드로이드 없이 테스트됨 — 웹과 무작위 7,500단계 같음) |
| `…/notes/` | `NoteDb`(Room) · `NoteStore`(메모리 + Room 쓰기) · `NotesViewModel` · 화면: `PickScreens`(고르기·새 단어장·더 담기) · `NoteScreen`(목록·맞히기) · `NoteWrite`(써 보기) · `SettingsScreens`(설정·한자 빼기) · `SaveSheet`(상세의 📒) |
| `…/ink/` | `InkMatch`(획 비교·채점, 안드로이드 없이 테스트됨 — 웹과 결과 같음) · `Recognizer`(ML Kit) · `WritePad`(쓰기 칸) · `ModelOffer`(모델 받기 안내) · `InkLog`(손글씨 기록·내보내기) |
| `…/ui/` | `theme/Theme.kt`(게임 색·글꼴) · `components/HanjaCard.kt` · `components/Common.kt`(위 줄·버튼·입력 칸) |
| `app/src/main/res/font/` | Noto Serif JP 500·900을 필요한 글자만 잘라 넣음 (`scripts/native-font.py`, 라이선스 `licenses/`) |
| `app/src/main/assets/data/` | **저장소에 없음** — 빌드 때 `node scripts/native-data.mjs`가 `web/data`에서 만듦 |
| `app/src/test/` | JVM 단위 테스트 (검색·간격 반복·손글씨 채점, `resources/ink-cases.json` = 웹 코드로 채점한 시험 글씨) |

## 빌드
```bash
node scripts/native-data.mjs          # 저장소 맨 위에서. 데이터 JSON 만들기
cd native && gradle assembleDebug     # Gradle 8.11 · JDK 17 · Android SDK 35
```
PR을 올리면 `.github/workflows/native-pr.yml`이 테스트하고 시험 APK를 Actions Artifacts에 올려요.
main에 합쳐지면 `.github/workflows/native-release.yml`이 서명한 APK를 Releases에 **시험판(pre-release)**으로 올려요(태그 `native-v…-b…`). 시험판이라 지금 앱의 업데이트 확인(`releases/latest`)엔 안 잡혀요.
앱 ID는 전환 중엔 `com.hanjamerge.app.native`(지금 앱과 따로 깔림), 5단계에 `com.hanjamerge.app`으로 바꿔요.
