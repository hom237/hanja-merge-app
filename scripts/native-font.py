"""Noto Serif JP를 앱에 넣을 만큼만 잘라 native/app/src/main/res/font/ 에 저장.

- 오프라인(부대 등)에서도 신자체(일본 자형)로 보이게 글꼴을 앱에 내장 (docs/네이티브전환.md)
- 남기는 글자: 데이터에 나오는 모든 글자(한자·가나·예시 단어) + 가나 전체 + 기호 + 영숫자
- 데이터가 바뀌어 새 한자가 생기면 다시 돌릴 것:
    node scripts/native-data.mjs
    pip install fonttools
    python3 scripts/native-font.py <Noto Serif JP ttf가 있는 폴더>
  원본 ttf(굵기 500·900, w500.ttf·w900.ttf)는 Google Fonts에서 받음. 글꼴 라이선스: SIL OFL 1.1 (native/licenses/NotoSerifJP-OFL.txt)
"""
import json, os, sys
from fontTools import subset

src = sys.argv[1] if len(sys.argv) > 1 else '.'
data = 'native/app/src/main/assets/data'
out = 'native/app/src/main/res/font'
chars = set()
for f in ('hanja.json', 'exw.json'):
    chars |= set(open(os.path.join(data, f), encoding='utf8').read())
extra = '図鑑字漢一二三四五六七八九十百千万？・ー〜「」『』（）'
chars |= set(extra)
for a, b in ((0x20, 0x7E), (0x3000, 0x303F), (0x3040, 0x309F), (0x30A0, 0x30FF), (0xFF01, 0xFF5E)):
    chars |= {chr(i) for i in range(a, b + 1)}
# 한글은 이 글꼴에 없으니(화면 문구는 폰 기본 글꼴) 빼도 됨
text = ''.join(sorted(c for c in chars if not ('\uac00' <= c <= '\ud7a3') and c.isprintable()))
os.makedirs(out, exist_ok=True)
for w, name in ((500, 'noto_serif_jp_medium'), (900, 'noto_serif_jp_black')):
    opt = subset.Options()
    opt.layout_features = ['*']
    opt.name_IDs = ['*']
    opt.notdef_outline = True
    f = subset.load_font(os.path.join(src, f'w{w}.ttf'), opt)
    s = subset.Subsetter(opt)
    s.populate(text=text)
    s.subset(f)
    p = os.path.join(out, name + '.ttf')
    subset.save_font(f, p, opt)
    print(p, os.path.getsize(p) // 1024, 'KB')
print('글자 수', len(text))
