// npx cap sync 뒤에 실행: 빌드 때마다 새로 생기는 android/ 를 앱에 맞게 고침 (두 워크플로가 같이 씀)
// · 안드로이드 15부터 앱이 상태 표시줄 밑까지 그려져서(edge-to-edge) 위쪽이 겹쳐 보였음
//   → capacitor.config.json 의 adjustMarginsForEdgeToEdge 로 화면을 상태 표시줄·내비게이션 바 안쪽으로 줄이고,
//     그 빈자리는 게임 종이색으로, 상태 표시줄 아이콘은 어두운색으로
import { readFileSync, writeFileSync } from 'node:fs';

const PAPER = '#F4ECDC';   // style.css 의 --paper
const p = 'android/app/src/main/res/values/styles.xml';
let s = readFileSync(p, 'utf8');
const items = `
        <item name="android:windowBackground">@color/hmPaper</item>
        <item name="android:statusBarColor">@color/hmPaper</item>
        <item name="android:navigationBarColor">@color/hmPaper</item>
        <item name="android:windowLightStatusBar">true</item>`;
const re = /(<style name="AppTheme\.NoActionBar"[^>]*>)/;
if (!re.test(s)) throw new Error('styles.xml 에 AppTheme.NoActionBar 가 없어요');
if (!s.includes('hmPaper')) {
  s = s.replace(re, `$1${items}`);
  s = s.replace('<resources>', `<resources>\n    <color name="hmPaper">${PAPER}</color>`);
  writeFileSync(p, s);
}
console.log('android 고침: 상태 표시줄 색·아이콘');
