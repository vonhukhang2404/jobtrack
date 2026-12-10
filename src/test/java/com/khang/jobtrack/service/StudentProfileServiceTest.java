package com.khang.jobtrack.service;

import com.khang.jobtrack.entity.User;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;


import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 学生の情報：DB に列がまだない（SQL を実行する前）でも、アプリは動く */
class StudentProfileServiceTest {

    @Test
    @DisplayName("列がないとき：available=false、読むと空、保存しても何もしない（エラーにしない）")
    void columnsMissing() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForObject(anyString(), eq(Integer.class))).thenReturn(0);   // 列が 0 本
        StudentProfileService service = new StudentProfileService(jdbc);
        User user = new User();
        assertThat(service.available()).isFalse();
        assertThat(service.get(user)).isEqualTo(StudentProfileService.Profile.EMPTY);
        service.save(user, new StudentProfileService.Profile("N2", 4, "1", "A"));
        verify(jdbc, never()).update(anyString(), any(Object[].class));
    }

    @Test
    @DisplayName("JLPT を数字に：N1=1、N5=5、なし=9、未設定=null")
    void jlptLevel() {
        assertThat(new StudentProfileService.Profile("N1", null, "", "").jlptLevel()).isEqualTo(1);
        assertThat(new StudentProfileService.Profile("N5", null, "", "").jlptLevel()).isEqualTo(5);
        assertThat(new StudentProfileService.Profile("NONE", null, "", "").jlptLevel()).isEqualTo(9);
        assertThat(StudentProfileService.Profile.EMPTY.jlptLevel()).isNull();
    }
}
