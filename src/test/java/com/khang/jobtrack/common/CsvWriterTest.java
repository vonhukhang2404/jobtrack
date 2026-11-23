package com.khang.jobtrack.common;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CsvWriterTest {

    @Test
    @DisplayName("先頭に BOM、行末は CRLF")
    void bomAndCrlf() {
        String csv = new CsvWriter().row("企業名", "職種").row("A社", "SE").toString();
        assertThat(csv).isEqualTo("﻿企業名,職種\r\nA社,SE\r\n");
    }

    @Test
    @DisplayName("カンマ・ダブルクォート・改行を含む値は \"...\" で囲む")
    void quotesSpecialCharacters() {
        assertThat(CsvWriter.escape("a,b")).isEqualTo("\"a,b\"");
        assertThat(CsvWriter.escape("say \"hi\"")).isEqualTo("\"say \"\"hi\"\"\"");
        assertThat(CsvWriter.escape("1行目\n2行目")).isEqualTo("\"1行目\n2行目\"");
    }

    @Test
    @DisplayName("= + - @ で始まる値は Excel の数式にならないように ' を付ける")
    void preventsFormulaInjection() {
        assertThat(CsvWriter.escape("=HYPERLINK(\"x\")")).startsWith("\"'=");
        assertThat(CsvWriter.escape("+81")).isEqualTo("'+81");
        assertThat(CsvWriter.escape("@cmd")).isEqualTo("'@cmd");
    }

    @Test
    @DisplayName("null は空欄")
    void nullIsEmpty() {
        assertThat(new CsvWriter().row("a", null, "c").toString()).endsWith("a,,c\r\n");
    }
}
