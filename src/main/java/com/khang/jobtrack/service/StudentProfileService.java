package com.khang.jobtrack.service;

import com.khang.jobtrack.entity.User;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.io.Serializable;
import java.util.List;

/**
 * 学生の情報（JLPT・コースの年数・学籍番号・クラス）。
 * 説明会の一覧で「申し込めるか」を判定し、キャリアセンターへの申込メールに入れる。
 *
 * users の列（07_student_profile.sql）を JDBC で読み書きする。エンティティに入れないのは、
 * ddl-auto=validate なので、SQL を実行する前にデプロイするとアプリ全体が起動しなくなるため。
 * 列がまだないときは available() が false になり、設定画面に出さない（ほかの機能はそのまま使える）。
 */
@Service
public class StudentProfileService {

    private static final Logger log = LoggerFactory.getLogger(StudentProfileService.class);

    public static final List<String> JLPT_LEVELS = List.of("N1", "N2", "N3", "N4", "N5", "NONE");

    /**
     * @param jlpt          N1〜N5 / NONE / null（未設定）
     * @param courseYears   2・3・4 など / null（未設定）
     */
    public record Profile(String jlpt, Integer courseYears, String studentNumber, String className)
            implements Serializable {

        public static final Profile EMPTY = new Profile(null, null, "", "");

        /** JLPT を数字にする（N1=1 … N5=5、なし=9、未設定=null） */
        public Integer jlptLevel() {
            if (jlpt == null) {
                return null;
            }
            return "NONE".equals(jlpt) ? 9 : Integer.parseInt(jlpt.substring(1));
        }
    }

    /** 列がなかったとき、次に調べるまでの間（SQL を実行したあと、再起動しなくても使えるように） */
    static final long RECHECK_MILLIS = 5 * 60 * 1000;

    private final JdbcTemplate jdbc;
    private volatile Boolean available;
    private volatile long checkedAt;

    public StudentProfileService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** DB に列があるか（あれば覚える。なければ 5 分ごとに調べ直す） */
    public boolean available() {
        if (available == null || (!available && System.currentTimeMillis() - checkedAt > RECHECK_MILLIS)) {
            checkedAt = System.currentTimeMillis();
            // 列を直接 SELECT して失敗させると、PostgreSQL ではその時のトランザクション全体が使えなくなる
            // （デモのリセットの途中で呼ぶと、リセットごと失敗した）。だから information_schema で調べる
            try {
                Integer n = jdbc.queryForObject("""
                        SELECT count(*) FROM information_schema.columns
                        WHERE table_name = 'users' AND table_schema = current_schema()
                          AND column_name IN ('jlpt', 'course_years', 'student_number', 'class_name')
                        """, Integer.class);
                available = n != null && n == 4;
            } catch (DataAccessException e) {
                available = false;
            }
            if (!available) {
                log.warn("student profile columns are missing (run database/postgres/07_student_profile.sql)");
            }
        }
        return available;
    }

    public Profile get(User user) {
        if (!available()) {
            return Profile.EMPTY;
        }
        return jdbc.query("SELECT jlpt, course_years, student_number, class_name FROM users WHERE id = ?",
                rs -> rs.next()
                        ? new Profile(rs.getString(1), (Integer) rs.getObject(2, Integer.class),
                        nz(rs.getString(3)), nz(rs.getString(4)))
                        : Profile.EMPTY,
                user.getId());
    }

    public void save(User user, Profile p) {
        saveById(user.getId(), p);
    }

    public void saveById(Long userId, Profile p) {
        if (!available()) {
            return;
        }
        jdbc.update("UPDATE users SET jlpt = ?, course_years = ?, student_number = ?, class_name = ? WHERE id = ?",
                JLPT_LEVELS.contains(p.jlpt()) ? p.jlpt() : null, p.courseYears(),
                blankToNull(p.studentNumber()), blankToNull(p.className()), userId);
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
