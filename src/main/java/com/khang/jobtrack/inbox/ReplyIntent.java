package com.khang.jobtrack.inbox;

/** 返信で伝えたいこと */
public enum ReplyIntent {
    ATTEND("参加します・日程を承知しました"),
    CHOOSE("候補日の中から、希望の日を伝えます"),
    RESCHEDULE("日程を変えてほしいと、お願いします"),
    THANKS("お礼を伝えます（説明会・面接のあと）"),
    DECLINE("選考を辞退します");

    private final String instruction; // プロンプトに入れる説明

    ReplyIntent(String instruction) {
        this.instruction = instruction;
    }

    public String getInstruction() {
        return instruction;
    }
}
