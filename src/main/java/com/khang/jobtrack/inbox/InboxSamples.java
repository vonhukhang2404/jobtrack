package com.khang.jobtrack.inbox;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;

/**
 * 「例のメールで試す」用のメール（展示会・初めて使う人向け）。
 * 日付は今日から数えて作るので、いつ見ても「これからの予定」になる。
 * 会社名は架空。
 */
public final class InboxSamples {

    private InboxSamples() {
    }

    public record Sample(String key, String text) {
    }

    public static List<Sample> all(LocalDate today) {
        LocalDate seminar = weekday(today.plusDays(8));
        LocalDate reply = weekday(today.plusDays(3));
        LocalDate interview = weekday(today.plusDays(12));
        LocalDate es = weekday(today.plusDays(6));
        LocalDate s1 = weekday(today.minusDays(3));
        LocalDate s2 = weekday(today.plusDays(5));
        LocalDate s3 = weekday(today.plusDays(14));
        LocalDate s4 = weekday(today.plusDays(20));
        LocalDate s5 = weekday(today.plusDays(25));
        LocalDate s6 = weekday(today.plusDays(30));
        return List.of(
                new Sample("seminar", """
                        件名：【さくらテック株式会社】オンライン会社説明会のご案内

                        ECCコンピュータ専門学校
                        カン 様

                        この度は弊社にご興味をお持ちいただき、誠にありがとうございます。
                        さくらテック株式会社 人事部 採用担当の山田でございます。

                        下記の日程にて、オンライン会社説明会を開催いたします。
                        ご参加いただける場合は、%s までに本メールへご返信ください。

                        ■日時：%s 14:00〜15:00
                        ■形式：オンライン（Zoom）※URLは前日にお送りいたします
                        ■対象：2028年3月卒業見込みの方（留学生歓迎）
                        ■持ち物：筆記用具
                        ■服装：自由（私服可）

                        説明会では、自社開発のWebサービスや、外国籍社員の働き方についてご紹介いたします。
                        皆様のご参加を心よりお待ちしております。

                        さくらテック株式会社 人事部 採用担当 山田
                        """.formatted(md(reply), md(seminar))),
                new Sample("interview", """
                        件名：一次面接のご案内（株式会社ブルーウェーブ）

                        カン 様

                        先日はエントリーシートをご提出いただき、ありがとうございました。
                        厳正なる選考の結果、書類選考を通過されましたのでご連絡いたします。

                        つきましては、一次面接を下記の通り実施いたします。

                        日時：%s 10:30〜11:30
                        場所：大阪本社 5階 会議室（大阪市北区梅田1-2-3）
                        職種：システムエンジニア
                        持ち物：履歴書、学生証

                        当日は受付にてお名前をお伝えください。
                        ご都合が悪い場合は、お手数ですが%sまでにご連絡ください。

                        株式会社ブルーウェーブ 採用担当 佐藤
                        """.formatted(md(interview), md(reply))),
                new Sample("es", """
                        件名：エントリーシートご提出のお願い

                        カン 様

                        株式会社みらいソフト 採用担当でございます。
                        先日は会社説明会にご参加いただき、誠にありがとうございました。

                        次の選考に進まれる方は、マイページよりエントリーシートをご提出ください。
                        提出期限：%s 23:59
                        ※期限を過ぎますと、選考にお進みいただけませんので、ご注意ください。

                        株式会社みらいソフト 採用担当
                        """.formatted(md(es))),
                new Sample("result", """
                        件名：選考結果のご連絡

                        カン 様

                        株式会社ひかりシステムズ 採用担当でございます。
                        先日はお忙しい中、一次面接にお越しいただき、誠にありがとうございました。

                        慎重に選考を重ねました結果、誠に残念ながら、今回はご期待に添いかねる結果となりました。
                        カン様の今後のご活躍を心よりお祈り申し上げます。

                        株式会社ひかりシステムズ 採用担当
                        """),
                new Sample("sessions", """
                        件名：学内企業説明会のお知らせ【28卒向け】

                        学内で企業説明会を実施します。興味のある企業には積極的に参加しましょう。

                        ★IT学内企業説明会

                        ① %s11：00～12：00　オンライン実施　さくらテック株式会社様
                        募集職種：Webエンジニア
                        留学生：N2以上応募可能

                        ② %s16：00～17：00　対面(学内) 実施　株式会社ブルーウェーブ様
                        募集職種：システムエンジニア
                        留学生：N2以上応募可能

                        ③ %s15：30～　対面(学内) 実施　みらいソフト株式会社様
                        募集職種：アプリケーションエンジニア、インフラエンジニア
                        留学生：N2以上応募可能

                        ④ %s15：30～　対面(学内) 実施　ひかりシステムズ株式会社様
                        募集職種：システムエンジニア
                        留学生：N1以上応募可能

                        ⑤ %s11：00～　対面(学内) 実施　株式会社あおぞらデータ様
                        ※注：4年制コースのみ募集
                        募集職種：データエンジニア
                        留学生：N2以上応募可能

                        ⑥ %s15：30～　オンライン実施　つばさクラウド株式会社様
                        募集職種：クラウドエンジニア
                        留学生：AWSの学習経験がある方（※未経験不可）

                        ■申込方法：キャリアセンターのカウンターで申込用紙に記入するか、
                        メール（career@school.example.jp）に「学籍番号＋クラス名＋名前＋企業名」を記載して申し込むこと。
                        ※オンライン開催の場合は、「自宅」または「学校」の受講場所も記載してください。
                        ■申込締切：原則、開催日の1週間前15:30まで
                        ■服装：指定がない場合は、原則スーツ。
                        """.formatted(sd(s1), sd(s2), sd(s3), sd(s4), sd(s5), sd(s6))));
    }

    /** 土日なら次の月曜にする */
    static LocalDate weekday(LocalDate d) {
        if (d.getDayOfWeek() == DayOfWeek.SATURDAY) {
            return d.plusDays(2);
        }
        if (d.getDayOfWeek() == DayOfWeek.SUNDAY) {
            return d.plusDays(1);
        }
        return d;
    }

    /** 学校の案内の書き方：1/15(金) */
    static String sd(LocalDate d) {
        String[] w = {"月", "火", "水", "木", "金", "土", "日"};
        return d.getMonthValue() + "/" + d.getDayOfMonth() + "(" + w[d.getDayOfWeek().getValue() - 1] + ")";
    }

    /** 12月18日（金） */
    static String md(LocalDate d) {
        String[] w = {"月", "火", "水", "木", "金", "土", "日"};
        return d.getMonthValue() + "月" + d.getDayOfMonth() + "日（" + w[d.getDayOfWeek().getValue() - 1] + "）";
    }
}
