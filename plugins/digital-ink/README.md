# hanja-digital-ink

한자 합성 앱 전용 Capacitor 7 플러그인 (안드로이드, Kotlin).
[Google ML Kit Digital Ink Recognition](https://developers.google.com/ml-kit/vision/digital-ink-recognition)으로 손글씨를 폰 안에서(오프라인) 인식해요.

## JS에서 (`Capacitor.Plugins.DigitalInk`)

| 메서드 | 인자 | 돌려줌 |
|---|---|---|
| `status` | `{lang:'ja'}` | `{downloaded}` |
| `download` | `{lang:'ja', wifiOnly?}` | `{downloaded:true}` — 모델 약 20MB, 처음 한 번 |
| `deleteModel` | `{lang:'ja'}` | — |
| `recognize` | `{lang:'ja', strokes, width, height}` | `{candidates:[{text, score?}]}` |

- `strokes` = `[[[x, y, t?], ...], ...]` — x·y는 쓰기 칸 안의 픽셀, t는 ms(있으면 더 정확)
- `width`·`height` = 쓰기 칸 크기 (ML Kit의 writing area)
- 오류 코드: `UNSUPPORTED`(언어), `NO_MODEL`(모델 안 받음), `BAD_INPUT`, `RECOGNIZE`, `DOWNLOAD`

## 앱에 붙는 방식
루트 `package.json`의 `"hanja-digital-ink": "file:plugins/digital-ink"` → `npx cap sync`가 `android/`를 만들 때 이 모듈(`android/`)을 자동으로 넣어요.
게임 쪽 연결은 `web/game.js`의 `MLK`(앱이 아니거나 모델이 없으면 기존 획 비교로 대신).
