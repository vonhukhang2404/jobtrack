package com.khang.jobtrack.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** 設定画面：名前・メールの言語・学生の情報（説明会の申し込みに使う） */
public class ProfileForm {

    @NotBlank(message = "{valid.name.required}")
    @Size(max = 50, message = "{valid.name.max50}")
    private String name;

    @Pattern(regexp = "ja|en|vi")
    private String locale = "ja";

    /** 空 = 未設定 */
    @Pattern(regexp = "|N1|N2|N3|N4|N5|NONE", message = "{valid.jlpt}")
    private String jlpt = "";

    @Min(value = 1, message = "{valid.courseYears}")
    @Max(value = 6, message = "{valid.courseYears}")
    private Integer courseYears;

    @Size(max = 20, message = "{valid.studentNumber}")
    @Pattern(regexp = "[0-9A-Za-z-]*", message = "{valid.studentNumber}")
    private String studentNumber = "";

    @Size(max = 30, message = "{valid.className}")
    private String className = "";

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getLocale() { return locale; }
    public void setLocale(String locale) { this.locale = locale; }
    public String getJlpt() { return jlpt; }
    public void setJlpt(String jlpt) { this.jlpt = jlpt; }
    public Integer getCourseYears() { return courseYears; }
    public void setCourseYears(Integer courseYears) { this.courseYears = courseYears; }
    public String getStudentNumber() { return studentNumber; }
    public void setStudentNumber(String studentNumber) { this.studentNumber = studentNumber; }
    public String getClassName() { return className; }
    public void setClassName(String className) { this.className = className; }
}
