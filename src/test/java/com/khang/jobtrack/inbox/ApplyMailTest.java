package com.khang.jobtrack.inbox;

import com.khang.jobtrack.service.StudentProfileService.Profile;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** キャリアセンターへの申込メール（学校の決まった形） */
class ApplyMailTest {

    static MailAnalysis analysis(String email) {
        List<MailAnalysis.Session> sessions = List.of(
                new MailAnalysis.Session("ミライト・ワン", LocalDate.of(2027, 1, 15), LocalTime.of(15, 30), "OFFLINE", "", 2, null, ""),
                new MailAnalysis.Session("TISシステムサービス", LocalDate.of(2027, 1, 29), LocalTime.of(15, 30), "ONLINE", "", 2, null, ""));
        return new MailAnalysis(MailKind.SESSION_LIST, "", "", "", "", List.of(), List.of(), null, false, null, false,
                List.of(), sessions, new MailAnalysis.ApplyRule(email, 7, LocalTime.of(15, 30), ""));
    }

    @Test
    @DisplayName("学籍番号・クラス・名前・企業名、オンラインは受講場所")
    void body() {
        ApplyMail m = ApplyMail.build(analysis("comp_shinro@ecc.ac.jp"), List.of(0, 1), "HOME", "ヴォー ニュー カン",
                new Profile("N2", 4, "2240624", "IT4A"));
        assertThat(m.subject()).isEqualTo("学内企業説明会の申し込み（2240624　ヴォー ニュー カン）");
        assertThat(m.body())
                .contains("・1月15日（金）15:30〜　ミライト・ワン様（対面）")
                .contains("・1月29日（金）15:30〜　TISシステムサービス様（オンライン／受講場所：自宅）")
                .contains("学籍番号：2240624").contains("クラス：IT4A").contains("氏名：ヴォー ニュー カン");
        assertThat(m.to()).isEqualTo("comp_shinro@ecc.ac.jp");
        // mailto：スペースは %20（+ にしない）、改行もエンコード
        assertThat(m.mailto()).startsWith("mailto:comp_shinro@ecc.ac.jp?subject=").doesNotContain("+").contains("%0A");
    }

    @Test
    @DisplayName("未設定は【 】で空ける、宛先がなければ mailto を作らない")
    void placeholders() {
        ApplyMail m = ApplyMail.build(analysis(""), List.of(1), "SCHOOL", "カン", Profile.EMPTY);
        assertThat(m.body()).contains("学籍番号：【学籍番号】").contains("クラス：【クラス】").contains("受講場所：学校")
                .doesNotContain("ミライト");
        assertThat(m.mailto()).isEmpty();
    }
}
