# 한자 합성 — 네이티브 앱 (Kotlin + Jetpack Compose)

`docs/네이티브전환.md`의 계획대로 웹 앱(`web/` + Capacitor)을 다시 만드는 곳이에요. 기능과 규칙은 웹 앱이 기준이에요.

## 지금 단계: 1단계 (뼈대 + 데이터 + 도감)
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
| `…/ui/` | `theme/Theme.kt`(게임 색·글꼴) · `components/HanjaCard.kt` |
| `app/src/main/res/font/` | Noto Serif JP 500·900을 필요한 글자만 잘라 넣음 (`scripts/native-font.py`, 라이선스 `licenses/`) |
| `app/src/main/assets/data/` | **저장소에 없음** — 빌드 때 `node scripts/native-data.mjs`가 `web/data`에서 만듦 |
| `app/src/test/` | JVM 단위 테스트 (검색) |

## 빌드
```bash
node scripts/native-data.mjs          # 저장소 맨 위에서. 데이터 JSON 만들기
cd native && gradle assembleDebug     # Gradle 8.11 · JDK 17 · Android SDK 35
```
PR을 올리면 `.github/workflows/native-pr.yml`이 테스트하고 시험 APK를 Actions Artifacts에 올려요.
앱 ID는 전환 중엔 `com.hanjamerge.app.native`(지금 앱과 따로 깔림), 5단계에 `com.hanjamerge.app`으로 바꿔요.
