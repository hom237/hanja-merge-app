// 릴리스에 함께 올릴 version.json 을 만듦 (앱이 이걸 읽어 새 버전인지 판단)
// 사용: node scripts/make-version-json.mjs <versionName> <versionCode> <tag> <apk파일이름> [이전태그]
import { writeFileSync } from 'node:fs';
import { execSync } from 'node:child_process';

const [name, code, tag, apk, prevTag] = process.argv.slice(2);
const repo = process.env.GITHUB_REPOSITORY;
const range = prevTag ? `${prevTag}..HEAD` : '-20';
let log = '';
try { log = execSync(`git log --no-merges --pretty=%s ${range}`, { encoding: 'utf8' }); } catch {}
// 커밋 메시지를 변경 사항으로: [skip ci] 같은 표시는 지우고, 버전 올리기 커밋은 뺌
const changes = log.split('\n')
  .map(s => s.replace(/\[(skip ci|ci skip|no ci)\]/gi, '').trim())
  .filter(s => s && !/^(chore\(release\)|release:|bump version)/i.test(s))
  .slice(0, 12);
const v = {
  versionName: name,
  versionCode: Number(code),
  apkUrl: `https://github.com/${repo}/releases/download/${tag}/${apk}`,
  changes: changes.length ? changes : ['작은 개선'],
  date: new Date().toISOString().slice(0, 10)
};
writeFileSync('version.json', JSON.stringify(v, null, 2));
// 릴리스 페이지에 보일 설명
writeFileSync('RELEASE.md', `## 바뀐 점\n${v.changes.map(c => `- ${c}`).join('\n')}\n\n📲 아래 **${apk}** 를 휴대폰에서 받아 설치하세요.\n`);
console.log(JSON.stringify(v, null, 2));
