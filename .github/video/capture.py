# 動画用の画面を撮る（GitHub Actions の中で、起動したアプリに対して実行）
import json, os
from playwright.sync_api import sync_playwright
B = 'http://localhost:8080'
OUT = 'shots/'; os.makedirs(OUT, exist_ok=True); meta = {}
JIP = open('.github/video/mail_jip.txt', encoding='utf-8').read()
NOTE = "Em xin đăng ký tham gia buổi giới thiệu ngày 18/12. Em là du học sinh người Việt Nam, trong buổi đó em có thể hỏi về chế độ hỗ trợ visa làm việc cho người nước ngoài được không ạ?"
KEIGO = "メールを拝見させていただきました。了解しました。当日はよろしくお願いします。"

def box(pg, sel, nth=0):
    loc = pg.locator(sel).nth(nth)
    if loc.count() <= nth:
        return None
    bb = loc.bounding_box(); sy = pg.evaluate('scrollY')
    return None if bb is None else [bb['x'] * 1.5, (bb['y'] + sy) * 1.5, bb['width'] * 1.5, bb['height'] * 1.5]

def submit(pg, sel):
    try:
        with pg.expect_navigation(timeout=60000):
            pg.click(sel, timeout=15000)
    except Exception:
        pg.screenshot(path=OUT + 'debug.jpg', type='jpeg', quality=80, full_page=True)
        open(OUT + 'debug.html', 'w', encoding='utf-8').write(pg.content())
        raise
    pg.wait_for_load_state('networkidle')

def shot(pg, name, boxes):
    pg.wait_for_timeout(900)
    pg.evaluate('window.scrollTo(0,0)'); pg.wait_for_timeout(200)
    pg.screenshot(path=OUT + name + '.jpg', type='jpeg', quality=92, full_page=True)
    meta[name] = {k: v for k, v in boxes.items()}
    print('shot', name, flush=True)

with sync_playwright() as p:
    b = p.chromium.launch(args=['--lang=ja'], env={**os.environ, 'LANG': 'ja_JP.UTF-8', 'LANGUAGE': 'ja'})
    c = b.new_context(viewport={'width': 1280, 'height': 800}, device_scale_factor=1.5, locale='ja-JP')
    pg = c.new_page()
    pg.goto(B + '/login?lang=ja'); pg.fill('#email', 'demo@jobtrack.local'); pg.fill('#password', 'password123')
    submit(pg, 'form[action$="/login"] button[type=submit]')
    pg.goto(B + '/?lang=ja'); shot(pg, 'home', {})
    # ① メールを貼る
    pg.goto(B + '/inbox?lang=ja'); shot(pg, 'inbox_empty', {'text': box(pg, '#text')})
    pg.fill('#text', JIP); pg.evaluate("document.querySelector('#text').scrollTop=0")
    shot(pg, 'inbox_filled', {'text': box(pg, '#text'), 'submit': box(pg, 'form[action$="/inbox"] button[type=submit]')})
    submit(pg, 'form[action$="/inbox"] button[type=submit]')
    shot(pg, 'result', {'summary': box(pg, 'main section.card'), 'save': box(pg, 'form[action$="/inbox/save"] button[type=submit]'),
                        'saveForm': box(pg, 'form[action$="/inbox/save"]')})
    # ② 予定に登録
    submit(pg, 'form[action$="/inbox/save"] button[type=submit]')
    shot(pg, 'saved', {'alert': box(pg, 'main .alert-success'), 'saveForm': box(pg, 'form[action$="/inbox/save"]')})
    # ③ 返信：「参加します」＋ベトナム語の補足
    pg.locator('label[for="intent-ATTEND"]').click(); pg.fill('#note', NOTE)
    shot(pg, 'reply_form', {'attend': box(pg, 'label[for="intent-ATTEND"]'), 'note': box(pg, '#note'),
                            'submit': box(pg, 'form[action*="/inbox/reply"] button[type=submit]')})
    submit(pg, 'form[action*="/inbox/reply"] button[type=submit]')
    shot(pg, 'reply', {'body': box(pg, '[name=draftBody], #draftBody'), 'subject': box(pg, '[name=draftSubject], #draftSubject')})
    # ④ 敬語チェック
    pg.goto(B + '/keigo?lang=ja'); pg.fill('#text', KEIGO)
    shot(pg, 'keigo_filled', {'text': box(pg, '#text'), 'submit': box(pg, 'form[action$="/keigo"] button[type=submit]')})
    submit(pg, 'form[action$="/keigo"] button[type=submit]')
    shot(pg, 'keigo', {})
    # 予定
    pg.goto(B + '/schedule?lang=ja'); shot(pg, 'schedule', {'row': box(pg, 'main li:has-text("日本電子計算")')})
    c.close()
    m = b.new_context(viewport={'width': 390, 'height': 844}, device_scale_factor=3, locale='ja-JP', is_mobile=True, has_touch=True)
    mp = m.new_page(); mp.goto(B + '/login?lang=ja'); mp.fill('#email', 'demo@jobtrack.local'); mp.fill('#password', 'password123')
    mp.click('form[action$="/login"] button[type=submit]'); mp.wait_for_load_state()
    mp.goto(B + '/schedule?lang=ja'); mp.wait_for_timeout(900); mp.screenshot(path=OUT + 'mobile.jpg', type='jpeg', quality=92)
    b.close()
json.dump(meta, open(OUT + 'meta.json', 'w'), ensure_ascii=False, indent=1)
