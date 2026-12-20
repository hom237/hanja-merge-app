# 게임 원본 (web/)

- `index.html` — 뼈대: 화면 요소와 스크립트 불러오는 순서
- `style.css` — 스타일
- `game.js` — 게임 코드
- `data/*.js` — 글자·부수·배치·예시 단어·KanjiVG 획 데이터 (game.js보다 먼저 불러옴)

빌드할 때 `scripts/prepare-web.mjs`가 이 폴더를 통째로 `www/`에 복사하고, 앱 전용 코드(`app/native.js`·`app/updater.js`)를 붙여요.
여기를 고쳐서 main에 넣으면 새 APK가 나와요.
