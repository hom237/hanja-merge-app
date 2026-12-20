/* 한자 합성 — 앱(Capacitor)에서만 켜지는 연결 코드
   · 파일 공유: 안드로이드 WebView에는 navigator.share(파일)가 없어서, 손글씨 기록 내보내기가
     Filesystem(캐시 폴더에 저장) + Share(공유 창) 플러그인으로 가게 바꿔 줌
   · 휴대폰 뒤로가기: 창이 열려 있으면 게임의 뒤로가기 순서(DLG_BACK)대로, 아무 창도 없으면 앱 종료 */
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

  if (P.App) {
    P.App.addListener('backButton', function () {
      try {
        var veil = document.getElementById('veil'), np = document.getElementById('notesPage');
        var open = (veil && veil.classList.contains('on')) || (np && np.classList.contains('on'));
        if (open) {
          if (typeof DLG_BACK === 'function') return DLG_BACK();
          if (typeof closeDlg === 'function') return closeDlg();
        }
      } catch (e) {}
      P.App.exitApp();
    });
  }
})();
