// テーマを描画前に決める（保存したテーマ → なければ OS の設定）。ちらつき防止のため <head> で同期的に読み込む。
// CSP でページ内の <script> を禁止しているので、別ファイルにしている。
(function () {
    var t = 'light';
    try {
        t = localStorage.getItem('jt-theme');
        if (t !== 'dark' && t !== 'light') {
            t = window.matchMedia && window.matchMedia('(prefers-color-scheme: dark)').matches ? 'dark' : 'light';
        }
    } catch (e) { t = 'light'; }
    document.documentElement.setAttribute('data-bs-theme', t);
})();
