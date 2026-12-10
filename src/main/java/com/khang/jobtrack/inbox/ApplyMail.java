package com.khang.jobtrack.inbox;

import com.khang.jobtrack.service.StudentProfileService;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.format.TextStyle;
import java.util.List;
import java.util.Locale;

/**
 * キャリアセンターへの説明会の申込メール。
 * 学校が決めた形（学籍番号＋クラス名＋名前＋企業名、オンラインは受講場所）で、AI を使わずに作る
 * （毎回同じ形で、間違いがなく、AI の回数も使わない）。
 * 学籍番号・クラスが未設定なら【学籍番号】のように空けておき、本人が書く。
 *
 * @param to      宛先（資料に書いてあったアドレス。なければ空）
 * @param mailto  メールアプリで開くリンク（宛先がなければ空）
 */
public record ApplyMail(String to, String subject, String body, String mailto) {

    public static ApplyMail build(MailAnalysis analysis, List<Integer> indexes, String place, String name,
                                  StudentProfileService.Profile me) {
        String number = me.studentNumber().isBlank() ? "【学籍番号】" : me.studentNumber();
        String clazz = me.className().isBlank() ? "【クラス】" : me.className();
        String placeText = "HOME".equals(place) ? "自宅" : "学校";
        StringBuilder list = new StringBuilder();
        for (Integer i : indexes) {
            MailAnalysis.Session s = analysis.sessions().get(i);
            list.append("・").append(s.date().getMonthValue()).append("月").append(s.date().getDayOfMonth()).append("日（")
                    .append(s.date().getDayOfWeek().getDisplayName(TextStyle.SHORT, Locale.JAPANESE)).append("）");
            if (s.time() != null) {
                list.append(s.time()).append("〜");
            }
            list.append("　").append(s.company()).append("様");
            if ("ONLINE".equals(s.format())) {
                list.append("（オンライン／受講場所：").append(placeText).append("）");
            } else if ("OFFLINE".equals(s.format())) {
                list.append("（対面）");
            }
            list.append("\n");
        }
        String subject = "学内企業説明会の申し込み（" + number + "　" + name + "）";
        String body = """
                キャリアセンター ご担当者様

                お世話になっております。
                %sの%sです。

                下記の学内企業説明会に申し込みます。

                %s
                学籍番号：%s
                クラス：%s
                氏名：%s

                どうぞよろしくお願いいたします。

                %s
                """.formatted(clazz, name, list, number, clazz, name, name);
        String to = analysis.apply() == null ? "" : analysis.apply().email();
        String mailto = to.isEmpty() ? "" : "mailto:" + to + "?subject=" + enc(subject) + "&body=" + enc(body);
        return new ApplyMail(to, subject, body, mailto);
    }

    private static String enc(String s) {
        // mailto では + ではなく %20 にする（メールアプリで + がそのまま出ないように）
        return URLEncoder.encode(s, StandardCharsets.UTF_8).replace("+", "%20");
    }
}
