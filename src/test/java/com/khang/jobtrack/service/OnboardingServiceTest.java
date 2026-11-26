package com.khang.jobtrack.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** はじめの一歩：終わった手順の数と「次にやること」 */
class OnboardingServiceTest {

    @Test
    @DisplayName("何もしていない人：0/6、次は「企業を登録」")
    void nothingDone() {
        OnboardingService.Progress p = OnboardingService.build(new Boolean[]{false, false, false, false, false, false});
        assertThat(p.doneCount()).isZero();
        assertThat(p.percent()).isZero();
        assertThat(p.next().key()).isEqualTo("company");
        assertThat(p.isComplete()).isFalse();
    }

    @Test
    @DisplayName("順番どおりでなくても、まだの手順のうち一番前が「次」になる")
    void nextIsFirstUnfinished() {
        OnboardingService.Progress p = OnboardingService.build(new Boolean[]{true, true, false, true, false, true});
        assertThat(p.doneCount()).isEqualTo(4);
        assertThat(p.percent()).isEqualTo(66);
        assertThat(p.next().key()).isEqualTo("jd");
    }

    @Test
    @DisplayName("全部終わったら完了（トップには表示しない）")
    void allDone() {
        OnboardingService.Progress p = OnboardingService.build(new Boolean[]{true, true, true, true, true, true});
        assertThat(p.isComplete()).isTrue();
        assertThat(p.percent()).isEqualTo(100);
    }
}
