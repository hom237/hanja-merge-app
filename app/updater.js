/* 한자 합성 — 앱 업데이트 확인 (APK로 나눠 줄 때만 씀. Google Play 버전에서는 Play가 업데이트를 맡음)
   · 앱이 켜지고 조금 뒤 GitHub Releases의 최신 version.json 을 읽음
   · 서버 versionCode > 설치된 build 이면 바텀시트로 "새 버전이 나왔어요" + 변경 사항
   · 「업데이트」 → APK 주소를 열면 안드로이드가 내려받고 설치 화면을 띄움
   · 「나중에」 → 그 버전은 다시 안 물어봄(설정 등에서 HM_UPDATE.check() 로 직접 확인 가능)
   빌드할 때 scripts/prepare-web.mjs 가 __REPO__ 를 실제 저장소(예: 아이디/hanja-merge-app)로 바꿔 넣음 */
(function () {
  var REPO = '__REPO__';
  var C = window.Capacitor;
  if (!C || !C.isNativePlatform || !C.isNativePlatform() || !REPO || REPO.indexOf('/') < 0) return;
  var P = C.Plugins || {};
  var SKIP = 'hm_skip_build';

  function esc(t) { return String(t).replace(/[&<>"']/g, function (m) { return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[m]; }); }

  async function check(manual) {
    try {
      var info = P.App ? await P.App.getInfo() : { version: '?', build: '0' };   // version=versionName, build=versionCode
      // CapacitorHttp 가 켜져 있어서 fetch 가 기기에서 직접 나감(CORS 걱정 없음, 리다이렉트도 따라감)
      var res = await fetch('https://github.com/' + REPO + '/releases/latest/download/version.json?t=' + Date.now());
      if (!res.ok) { if (manual) toastMsg('업데이트 정보를 못 받았어요'); return; }
      var v = await res.json();
      if (!(Number(v.versionCode) > Number(info.build))) { if (manual) toastMsg('최신 버전이에요 (' + info.version + ')'); return; }
      if (!manual && localStorage.getItem(SKIP) === String(v.versionCode)) return;
      show(info, v);
    } catch (e) { if (manual) toastMsg('업데이트 확인 중 오류가 났어요'); }
  }

  function toastMsg(t) { if (typeof window.toast === 'function') window.toast(t); }

  function show(info, v) {
    if (document.getElementById('hmUpd')) return;
    var w = document.createElement('div');
    w.id = 'hmUpd';
    w.innerHTML =
      '<style>' +
      '#hmUpd{position:fixed;inset:0;z-index:60}' +
      '#hmUpd .bg{position:absolute;inset:0;background:rgba(20,12,6,.45);opacity:0;transition:opacity .25s}' +
      '#hmUpd .sh{position:absolute;left:0;right:0;bottom:0;max-width:520px;margin:0 auto;background:var(--paper,#f4ecdf);border-radius:22px 22px 0 0;' +
      'padding:10px 20px calc(18px + env(safe-area-inset-bottom));transform:translateY(105%);transition:transform .28s cubic-bezier(.2,.8,.3,1);box-shadow:0 -8px 30px rgba(40,25,10,.25);' +
      'font-family:inherit;color:var(--ink,#2b1d12);max-height:82vh;display:flex;flex-direction:column}' +
      '#hmUpd.on .bg{opacity:1}#hmUpd.on .sh{transform:none}' +
      '#hmUpd .grab{width:42px;height:5px;border-radius:9px;background:#cdbd9c;margin:0 auto 14px}' +
      '#hmUpd .ic{width:64px;height:64px;border-radius:50%;background:#e9dcc2;display:grid;place-items:center;margin:0 auto 10px;font-size:30px}' +
      '#hmUpd h3{text-align:center;font-size:21px;margin:0 0 8px}' +
      '#hmUpd .ver{display:block;width:max-content;margin:0 auto 16px;background:#e9dcc2;border-radius:99px;padding:6px 14px;font-size:13.5px;font-weight:700;color:var(--ink2,#7a6248)}' +
      '#hmUpd .ver b{color:var(--bp,#1f4f7a)}' +
      '#hmUpd .lb{font-weight:800;font-size:14px;margin:0 0 8px}' +
      '#hmUpd ul{margin:0;padding:12px 14px 12px 30px;background:#fffaf0;border-radius:14px;overflow:auto;font-size:14px;line-height:1.6}' +
      '#hmUpd .row{display:flex;gap:8px;margin-top:16px}' +
      '#hmUpd button{flex:1;border:0;border-radius:14px;padding:13px;font-size:15px;font-weight:800;font-family:inherit}' +
      '#hmUpd .later{background:#e9dcc2;color:var(--ink2,#7a6248)}#hmUpd .go{background:var(--seal,#b8382b);color:#fff;flex:1.6}' +
      '</style>' +
      '<div class="bg"></div><div class="sh" role="dialog" aria-label="새 버전">' +
      '<div class="grab"></div><div class="ic">📲</div><h3>새 버전이 나왔어요</h3>' +
      '<span class="ver">' + esc(info.version) + ' (build ' + esc(info.build) + ') → <b>' + esc(v.versionName) + ' (build ' + esc(v.versionCode) + ')</b></span>' +
      '<p class="lb">바뀐 점</p><ul>' + (v.changes || []).map(function (c) { return '<li>' + esc(c) + '</li>'; }).join('') + '</ul>' +
      '<div class="row"><button class="later">나중에</button><button class="go">업데이트</button></div></div>';
    document.body.appendChild(w);
    requestAnimationFrame(function () { requestAnimationFrame(function () { w.classList.add('on'); }); });
    var close = function () { w.classList.remove('on'); setTimeout(function () { w.remove(); }, 300); };
    w.querySelector('.bg').onclick = close;
    w.querySelector('.later').onclick = function () { try { localStorage.setItem(SKIP, String(v.versionCode)); } catch (e) {} close(); };
    w.querySelector('.go').onclick = function () {
      // 브라우저로 APK 주소를 열면 내려받기 → 설치 화면. (처음 한 번 '이 앱에서 설치 허용'이 필요할 수 있음)
      if (P.Browser) P.Browser.open({ url: v.apkUrl }); else window.open(v.apkUrl, '_system');
      close();
    };
  }

  window.HM_UPDATE = { check: function () { return check(true); } };
  setTimeout(function () { check(false); }, 2500);
})();
