package com.khang.jobtrack.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.ArrayList;
import java.util.List;

/** 説明会の一覧から、申し込むものを選ぶフォーム */
public class SessionSaveForm {

    @Valid
    @Size(max = 20)
    private List<Pick> picks = new ArrayList<>();

    /** オンラインの説明会を見る場所（学校の申込メールに書く） */
    @Pattern(regexp = "SCHOOL|HOME")
    private String place = "SCHOOL";

    public static class Pick {
        private boolean selected;

        @Min(0)
        @Max(19)
        private int index;

        public boolean isSelected() { return selected; }
        public void setSelected(boolean selected) { this.selected = selected; }
        public int getIndex() { return index; }
        public void setIndex(int index) { this.index = index; }
    }

    public List<Pick> getPicks() { return picks; }
    public void setPicks(List<Pick> picks) { this.picks = picks; }
    public String getPlace() { return place; }
    public void setPlace(String place) { this.place = place; }
}
