# 動画撮影用の偽 AI。2026-12-13 に本番（Groq）が実際に返した内容を、そのまま返す。
import json
from http.server import BaseHTTPRequestHandler, HTTPServer

ANALYSIS = {
  "kind": "INFO_SESSION", "company": "日本電子計算株式会社", "position": "", "status": "",
  "summaryEasy": "大阪で会社説明会があります。日時は12月18日14時から15時です。参加したい場合は12月16日17時までにメールで返信してください。",
  "summaryNative": "",
  "todo": ["12月16日17時までにメールで参加の返事をする", "説明会の場所と時間をカレンダーに入れる"],
  "events": [
    {"type": "EVENT", "title": "会社説明会", "date": "2026-12-18", "time": "14:00", "round": 1, "format": "OFFLINE"},
    {"type": "DEADLINE", "title": "参加返信の締切", "date": "2026-12-16", "time": "17:00", "round": 1, "format": ""}],
  "reply": True, "replyBy": "2026-12-16", "noReply": False,
  "words": [
    {"word": "先着順", "reading": "せんちゃくじゅん", "meaning": "申し込みが早い人から順に受け付けること"},
    {"word": "交通費", "reading": "こうつうひ", "meaning": "移動にかかるお金"},
    {"word": "対象", "reading": "たいしょう", "meaning": "参加できる人の条件"},
    {"word": "選考", "reading": "せんこう", "meaning": "採用のための試験や面接"},
    {"word": "報酬", "reading": "ほうしゅう", "meaning": "仕事の対価として支払われるお金"}],
  "sessions": [], "apply": None}
REPLY = {
  "subject": "Re: 【日本電子計算】大阪開催 会社説明会のご案内（NTTデータグループ）",
  "body": "日本電子計算株式会社 人事部 新卒採用担当者様\n\nDemo Userと申します。\nこのたびは会社説明会のご案内をいただき、誠にありがとうございます。\n12月18日（金）14:00～15:00の説明会に参加させていただきます。当日程を承知いたしましたので、どうぞよろしくお願いいたします。\nなお、当日はビザ取得支援制度についてもお伺いできればと存じます。\n\n何卒よろしくお願い申し上げます。\n\nDemo User\n【学校名】\n【電話番号】",
  "points": [
    {"phrase": "誠にありがとうございます", "meaning": "とても丁寧に感謝を表す言い方で、ビジネスメールの冒頭でよく使います。"},
    {"phrase": "参加させていただきます", "meaning": "自分が参加することをへりくだって伝える表現です。"},
    {"phrase": "お伺いできればと存じます", "meaning": "質問や依頼を丁寧に表すフレーズで、相手に遠慮なく聞きたい旨を示します。"},
    {"phrase": "何卒よろしくお願い申し上げます", "meaning": "最後の結びの言葉で、強くお願いする際に使う敬語表現です。"}]}
KEIGO = {
  "corrected": "メールを拝見いたしました。承知いたしました。当日はよろしくお願いいたします。",
  "comment": "敬語を正しく直しました。",
  "changes": [
    {"before": "メールを拝見させていただきました。", "after": "メールを拝見いたしました。", "why": "二重敬語をなくすためです。"},
    {"before": "了解しました。", "after": "承知いたしました。", "why": "ビジネスメールでは「承知いたしました」を使います。"},
    {"before": "よろしくお願いします。", "after": "よろしくお願いいたします。", "why": "丁寧な表現にするためです。"}]}

class H(BaseHTTPRequestHandler):
    protocol_version = 'HTTP/1.1'
    def do_POST(self):
        if self.headers.get('Content-Length'):
            raw = self.rfile.read(int(self.headers['Content-Length']))
        else:  # Java の RestClient は chunked で送ることがある
            raw = b''
            while True:
                size = int(self.rfile.readline().strip() or b'0', 16)
                if size == 0:
                    self.rfile.readline()
                    break
                raw += self.rfile.read(size); self.rfile.readline()
        body = json.loads(raw)
        prompt = body['messages'][0]['content']
        if '日本語の先生' in prompt:
            out = KEIGO
        elif '伝えたいこと' in prompt:
            out = REPLY
        else:
            out = ANALYSIS
        data = json.dumps({"choices": [{"message": {"content": json.dumps(out, ensure_ascii=False)}}]}, ensure_ascii=False).encode()
        self.send_response(200); self.send_header('Content-Type', 'application/json'); self.send_header('Content-Length', str(len(data))); self.end_headers()
        self.wfile.write(data)
    def log_message(self, *a): pass

HTTPServer(('127.0.0.1', 9099), H).serve_forever()
