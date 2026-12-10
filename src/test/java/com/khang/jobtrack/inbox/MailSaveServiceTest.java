package com.khang.jobtrack.inbox;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static com.khang.jobtrack.entity.ApplicationStatus.*;
import static org.assertj.core.api.Assertions.assertThat;

/** メールから登録するときの「選考状況を更新するか」 */
class MailSaveServiceTest {

    @Test
    @DisplayName("先の段階なら更新、前の段階・同じなら更新しない（古いメールを貼っても戻らない）")
    void forwardOnly() {
        assertThat(MailSaveService.shouldUpdate(ENTRY, FIRST_INTERVIEW)).isTrue();
        assertThat(MailSaveService.shouldUpdate(NOT_APPLIED, DOCUMENT)).isTrue();
        assertThat(MailSaveService.shouldUpdate(SECOND_INTERVIEW, FIRST_INTERVIEW)).isFalse();
        assertThat(MailSaveService.shouldUpdate(DOCUMENT, DOCUMENT)).isFalse();
    }

    @Test
    @DisplayName("結果（内定・不合格・辞退）はいつでも更新。結果のあとは、ふつうの段階に戻さない")
    void results() {
        assertThat(MailSaveService.shouldUpdate(FINAL_INTERVIEW, REJECTED)).isTrue();
        assertThat(MailSaveService.shouldUpdate(ENTRY, OFFER)).isTrue();
        assertThat(MailSaveService.shouldUpdate(REJECTED, OFFER)).isTrue();
        assertThat(MailSaveService.shouldUpdate(REJECTED, FIRST_INTERVIEW)).isFalse();
        assertThat(MailSaveService.shouldUpdate(OFFER, FINAL_INTERVIEW)).isFalse();
    }
}
