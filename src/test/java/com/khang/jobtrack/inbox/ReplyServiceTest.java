package com.khang.jobtrack.inbox;

import com.khang.jobtrack.ai.AiClient;
import com.khang.jobtrack.ai.AiException;
import com.khang.jobtrack.entity.User;
import com.khang.jobtrack.service.AiUsageService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import com.khang.jobtrack.ai.AiMemo;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/** 返信メールの下書き・敬語チェック（本物の AI は使わない） */
@ExtendWith(MockitoExtension.class)
class ReplyServiceTest {

    @Mock
    AiClient aiClient;

    @Mock
    AiUsageService aiUsageService;

    @Spy
    AiMemo aiMemo = new AiMemo();

    @InjectMocks
    ReplyService service;

    @Test
    @DisplayName("下書き：本文がなければエラー、空の説明は捨てる")
    void parseDraft() {
        ReplyDraft d = service.parseDraft("""
                {"subject":"Re: ご案内","body":"お世話になっております。","points":[{"phrase":"お世話になっております","meaning":"あいさつ"},{"phrase":""},null]}
                """);
        assertThat(d.subject()).isEqualTo("Re: ご案内");
        assertThat(d.points()).hasSize(1);
        assertThatThrownBy(() -> service.parseDraft("{\"subject\":\"x\",\"body\":\" \"}")).isInstanceOf(AiException.class);
        assertThatThrownBy(() -> service.parseDraft("[]")).isInstanceOf(AiException.class);
    }

    @Test
    @DisplayName("敬語チェック：直したところの上限、直した文がなければエラー")
    void parseCheck() {
        StringBuilder changes = new StringBuilder();
        for (int i = 0; i < 12; i++) {
            changes.append(i == 0 ? "" : ",").append("{\"before\":\"a\",\"after\":\"b").append(i).append("\",\"why\":\"c\"}");
        }
        KeigoCheck k = service.parseCheck("{\"corrected\":\"山田様\",\"comment\":\"\",\"changes\":[" + changes + "]}");
        assertThat(k.changes()).hasSize(ReplyService.MAX_CHANGES);
        assertThatThrownBy(() -> service.parseCheck("{\"corrected\":\"\"}")).isInstanceOf(AiException.class);
    }

    @Test
    @DisplayName("空・長すぎる入力は AI を呼ばない")
    void rejectBeforeAi() {
        User user = new User();
        assertThatThrownBy(() -> service.draft(user, " ", ReplyIntent.ATTEND, "")).isInstanceOf(AiException.class);
        assertThatThrownBy(() -> service.draft(user, "メール", ReplyIntent.ATTEND, "x".repeat(501))).isInstanceOf(AiException.class);
        assertThatThrownBy(() -> service.check(user, "")).isInstanceOf(AiException.class);
        assertThatThrownBy(() -> service.check(user, "あ".repeat(2001))).isInstanceOf(AiException.class);
        verify(aiUsageService, never()).consume(any());
    }

    @Test
    @DisplayName("プロンプトに、伝えたいこと・補足・名前が入る")
    void prompt() {
        User user = new User();
        user.setName("ヴォー ニュー カン");
        String p = service.buildDraftPrompt(user, "メール本文", ReplyIntent.DECLINE, "他社に決めました");
        assertThat(p).contains("選考を辞退します").contains("他社に決めました").contains("ヴォー ニュー カン").contains("メール本文");
    }
}
