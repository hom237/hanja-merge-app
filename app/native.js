/* 한자 합성 — 앱(Capacitor)에서만 켜지는 연결 코드
   · 파일 공유: 안드로이드 WebView에는 navigator.share(파일)가 없어서, 손글씨 기록 내보내기가
     Filesystem(캐시 폴더에 저장) + Share(공유 창) 플러그인으로 가게 바꿔 줌
   · 휴대폰 뒤로가기는 game.js의 phoneBack 하나만 씀 */
(function () {
  var C = window.Capacitor;
  if (!C || !C.isNativePlatform || !C.isNativePlatform()) return;
  var P = C.Plugins || {};

  if (P.Filesystem && P.Share) {
    navigator.canShare = function (d) { return !!(d && d.files && d.files.length); };
    navigator.share = async function (d) {
      var f = d.files[0], txt = await f.text();
      var w = await P.Filesystem.writeFile({ path: f.name, data: txt, directory: 'CACHE', encoding: 'utf8' });
      await P.Share.share({ title: d.title || f.name, files: [w.uri], dialogTitle: d.title || '보내기' });
    };
  }

  // 휴대폰 뒤로가기는 web/game.js(phoneBack)에서 처리 — 여기에도 리스너가 있으면 둘이 같이 돌아 앱이 꺼짐
})();
