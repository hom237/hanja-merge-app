// web/index.html(게임) → www/index.html 로 복사하고, 앱 업데이트 확인 스크립트를 붙임
import { readFileSync, writeFileSync, mkdirSync, existsSync, copyFileSync } from 'node:fs';
import { execSync } from 'node:child_process';

const src = 'web/index.html';
if (!existsSync(src)) {
  console.error('❌ web/index.html 이 없어요. 아티팩트에서 받은 게임 HTML을 web/index.html 로 넣어 주세요.');
  process.exit(1);
}
// 업데이트를 확인할 GitHub 저장소: Actions에선 GITHUB_REPOSITORY, 내 PC에선 git remote에서 읽음
let repo = process.env.GITHUB_REPOSITORY || '';
if (!repo) {
  try {
    const url = execSync('git remote get-url origin', { encoding: 'utf8' }).trim();
    const m = url.match(/github\.com[:/](.+?\/.+?)(\.git)?$/);
    if (m) repo = m[1];
  } catch {}
}
if (!repo) console.warn('⚠️  GitHub 저장소를 못 찾아서 앱 안 업데이트 확인이 꺼진 채로 빌드돼요.');

mkdirSync('www', { recursive: true });
let html = readFileSync(src, 'utf8');
const tag = '<script src="native.js" charset="utf-8"></script>\n<script src="updater.js" charset="utf-8"></script>';
if (!html.includes(tag)) {
  html = html.includes('</body>') ? html.replace('</body>', `${tag}\n</body>`) : html + `\n${tag}\n`;
}
writeFileSync('www/index.html', html);
writeFileSync('www/native.js', readFileSync('app/native.js', 'utf8'));
writeFileSync('www/updater.js', readFileSync('app/updater.js', 'utf8').replace("var REPO = '__REPO__'", `var REPO = '${repo}'`));
console.log(`✅ www 준비 끝 (${(html.length / 1048576).toFixed(1)}MB, 업데이트 확인 저장소: ${repo || '없음'})`);
