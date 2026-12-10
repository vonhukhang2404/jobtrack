// JobTrack の画面の小さな動き（ライブラリなし）
//   1. テーマの切り替え：白・抹茶ラテ・墨の3つのボタン（localStorage に保存）
//   2. 言語切り替えのリンクで、今の URL のパラメータを残す（例：パスワード再設定の token）
//   3. 削除などの確認：ブラウザの confirm() ではなく、画面の言語・デザインに合わせたダイアログ
//   4. 送信中の表示：<form data-loading> のボタンを押せなくして、くるくるを出す（AI は数秒〜数十秒かかる）
//   5. お試し用アカウントの入力ボタン、6. 通知（トースト）を数秒で消す
(function () {
    // ---------- 1. テーマ（白・抹茶ラテ・墨）----------
    var THEMES = ['light', 'matcha', 'dark'];

    function current() {
        var t = document.documentElement.getAttribute('data-jt-theme');
        return THEMES.indexOf(t) >= 0 ? t : 'light';
    }

    var animTimer;

    function apply(theme, animate) {
        var root = document.documentElement;
        if (animate) {
            // 色が一瞬で変わらないように、切り替えのあいだだけ transition を付ける
            root.classList.add('jt-theme-anim');
            clearTimeout(animTimer);
            animTimer = setTimeout(function () { root.classList.remove('jt-theme-anim'); }, 450);
        }
        document.documentElement.setAttribute('data-bs-theme', theme === 'dark' ? 'dark' : 'light');
        document.documentElement.setAttribute('data-jt-theme', theme);
        try { localStorage.setItem('jt-theme', theme); } catch (e) { /* 保存できなくても表示は切り替える */ }
        label(theme);
    }

    // ボタンの説明（読み上げ・ツールチップ）を「テーマ：今のテーマ → 次のテーマ」にする
    function label(theme) {
        var next = THEMES[(THEMES.indexOf(theme) + 1) % THEMES.length];
        document.querySelectorAll('[data-jt-theme-toggle]').forEach(function (b) {
            var text = b.getAttribute('data-label') + ': ' + b.getAttribute('data-name-' + theme)
                + ' → ' + b.getAttribute('data-name-' + next);
            b.setAttribute('title', text);
            b.setAttribute('aria-label', text);
        });
    }
    document.addEventListener('DOMContentLoaded', function () { label(current()); });

    document.addEventListener('click', function (e) {
        // ---------- テーマ：押すたびに次のテーマへ ----------
        if (e.target.closest('[data-jt-theme-toggle]')) {
            apply(THEMES[(THEMES.indexOf(current()) + 1) % THEMES.length], true);
            return;
        }
        // ---------- 例のメールで試す：ボタンの文章を入力欄に入れる ----------
        var fill = e.target.closest('[data-jt-fill]');
        if (fill) {
            var area = document.querySelector(fill.getAttribute('data-jt-fill'));
            if (area) {
                area.value = fill.getAttribute('data-fill-text');
                area.dispatchEvent(new Event('input'));
                area.focus();
                area.setSelectionRange(0, 0);
                area.scrollTop = 0;
            }
            return;
        }
        // ---------- コピー：返信の下書きなどをクリップボードへ ----------
        var copy = e.target.closest('[data-jt-copy]');
        if (copy) {
            var src = document.querySelector(copy.getAttribute('data-jt-copy'));
            if (src && navigator.clipboard) {
                var label = copy.textContent;
                navigator.clipboard.writeText(src.value !== undefined ? src.value : src.textContent).then(function () {
                    copy.textContent = copy.getAttribute('data-copied') || '✓';
                    setTimeout(function () { copy.textContent = label; }, 1500);
                });
            }
            return;
        }
        // ---------- 5. お試し用アカウント ----------
        var demo = e.target.closest('[data-demo-fill]');
        if (demo) {
            var email = document.getElementById('email');
            var password = document.getElementById('password');
            if (email && password) {
                email.value = demo.getAttribute('data-demo-email');
                password.value = demo.getAttribute('data-demo-password');
                password.focus();
            }
        }
    });

    // ---------- 3. 確認ダイアログ ----------
    var confirmedForm = null;

    function openConfirm(form) {
        var dialog = document.getElementById('jt-confirm');
        if (!dialog || typeof dialog.showModal !== 'function') {
            return window.confirm(form.getAttribute('data-confirm'));   // 古いブラウザ
        }
        dialog.querySelector('[data-confirm-text]').textContent = form.getAttribute('data-confirm');
        dialog.returnValue = '';
        dialog.onclose = function () {
            if (dialog.returnValue === 'ok') {
                confirmedForm = form;
                if (typeof form.requestSubmit === 'function') { form.requestSubmit(); } else { form.submit(); }
            }
        };
        dialog.showModal();
        dialog.querySelector('[value="cancel"]').focus();   // 誤操作を防ぐため「キャンセル」に合わせる
        return false;
    }

    document.addEventListener('submit', function (e) {
        var form = e.target;
        if (form.hasAttribute('data-confirm') && confirmedForm !== form) {
            if (!openConfirm(form)) {
                e.preventDefault();
                return;
            }
        }
        confirmedForm = null;
        // ---------- 4. 送信中 ----------
        if (form.hasAttribute('data-loading')) {
            if (form.getAttribute('aria-busy') === 'true') {   // 二重送信を防ぐ
                e.preventDefault();
                return;
            }
            form.setAttribute('aria-busy', 'true');
            var button = e.submitter || form.querySelector('[type="submit"]');
            if (button) {
                var text = form.getAttribute('data-loading-text');
                var spinner = document.createElement('span');
                spinner.className = 'spinner-border spinner-border-sm me-2';
                spinner.setAttribute('aria-hidden', 'true');
                if (text) { button.textContent = text; }
                button.prepend(spinner);
                // disabled にするとボタンの name/value が送られないので、次の描画で無効にする
                setTimeout(function () { button.disabled = true; }, 0);
            }
            var note = form.querySelector('[data-loading-note]');
            if (note) { note.hidden = false; }
        }
    });

    // 戻るボタンでページが復元されたとき、送信中の表示を戻す
    window.addEventListener('pageshow', function (e) {
        if (!e.persisted) { return; }
        document.querySelectorAll('form[aria-busy="true"]').forEach(function (form) {
            form.removeAttribute('aria-busy');
            form.querySelectorAll('[type="submit"]').forEach(function (b) {
                b.disabled = false;
                var s = b.querySelector('.spinner-border');
                if (s) { s.remove(); }
            });
        });
    });

    document.addEventListener('DOMContentLoaded', function () {
        apply(current());

        // ---------- 2. 言語切り替え：今のパラメータを残して lang だけ変える ----------
        document.querySelectorAll('.jt-seg a[lang]').forEach(function (a) {
            var url = new URL(window.location.href);
            url.searchParams.set('lang', a.getAttribute('lang'));
            a.setAttribute('href', url.pathname + url.search + url.hash);
        });

        // ---------- 6. トースト：6秒後に消す（マウスを乗せている間は消さない） ----------
        document.querySelectorAll('.jt-toast').forEach(function (toast) {
            var hide = function () { toast.classList.add('jt-toast-hide'); };
            var timer = setTimeout(hide, 6000);
            toast.addEventListener('mouseenter', function () { clearTimeout(timer); });
            toast.addEventListener('mouseleave', function () { timer = setTimeout(hide, 2000); });
            var close = toast.querySelector('[data-toast-close]');
            if (close) { close.addEventListener('click', hide); }
        });

        // ---------- 文字数カウンター：上限のある長い入力欄の下に「123 / 2000」を出す ----------
        document.querySelectorAll('textarea[maxlength]').forEach(function (area) {
            var max = parseInt(area.getAttribute('maxlength'), 10);
            if (!max) { return; }
            var counter = document.createElement('div');
            counter.className = 'jt-count';
            counter.setAttribute('aria-live', 'polite');
            area.insertAdjacentElement('afterend', counter);
            function update() {
                var n = area.value.length;
                counter.textContent = n.toLocaleString() + ' / ' + max.toLocaleString();
                counter.classList.toggle('is-near', n >= max * 0.9);
            }
            area.addEventListener('input', update);
            update();
        });

        // ---------- 7. ファイル選択：選んだファイル名を横に表示 ----------
        document.querySelectorAll('[data-jt-file]').forEach(function (input) {
            var name = input.parentNode.querySelector('.jt-file-name');
            var empty = name ? name.textContent : '';
            var maxBytes = parseInt(input.getAttribute('data-max-bytes') || '0', 10);
            input.addEventListener('change', function () {
                var f = input.files && input.files[0];
                // 大きすぎるファイルは送る前に止める（サーバーまで届くと何も表示されないため）
                if (f && maxBytes && f.size > maxBytes) {
                    input.value = '';
                    name.textContent = input.getAttribute('data-too-big') + '（' + f.name + '）';
                    name.classList.remove('has-file');
                    name.classList.add('is-error');
                    return;
                }
                name.classList.remove('is-error');
                name.textContent = f ? f.name : empty;
                name.classList.toggle('has-file', !!f);
            });
        });
    });

    // ---------- メールから登録：面接のときだけ「何次・形式」を出す ----------
    function syncEventType(select) {
        var row = select.closest('.row');
        var isInterview = select.value === 'INTERVIEW';
        row.querySelectorAll('[data-jt-interview-only]').forEach(function (el) { el.hidden = !isInterview; });
    }
    document.addEventListener('change', function (e) {
        if (e.target.matches('[data-jt-event-type]')) { syncEventType(e.target); }
    });
    document.addEventListener('DOMContentLoaded', function () {
        document.querySelectorAll('[data-jt-event-type]').forEach(syncEventType);
    });

    // ---------- ファイルを入力欄にドロップ ----------
    document.addEventListener('DOMContentLoaded', function () {
        document.querySelectorAll('[data-jt-drop]').forEach(function (zone) {
            var input = zone.querySelector('input[type="file"]');
            if (!input) { return; }
            ['dragenter', 'dragover'].forEach(function (t) {
                zone.addEventListener(t, function (e) { e.preventDefault(); zone.classList.add('is-drag'); });
            });
            ['dragleave', 'drop'].forEach(function (t) {
                zone.addEventListener(t, function () { zone.classList.remove('is-drag'); });
            });
            zone.addEventListener('drop', function (e) {
                e.preventDefault();
                if (e.dataTransfer && e.dataTransfer.files.length) {
                    input.files = e.dataTransfer.files;
                    input.dispatchEvent(new Event('change'));
                }
            });
        });
    });

    // ---------- ホーム画面に追加（PWA）：Service Worker を登録 ----------
    if ('serviceWorker' in navigator) {
        window.addEventListener('load', function () {
            navigator.serviceWorker.register('/sw.js').catch(function () { /* 使えない環境では何もしない */ });
        });
    }
})();
