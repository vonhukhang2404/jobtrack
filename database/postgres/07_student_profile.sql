-- =====================================================================
-- 07: 学生の情報（説明会の一覧で「申し込めるか」の判定と、申込メールに使う）
--   jlpt          … 日本語能力試験のレベル（N1〜N5、なし=NONE）
--   course_years  … 学校のコースの年数（2・3・4年制）
--   student_number… 学籍番号
--   class_name    … クラス名
-- すべて空でもよい。アプリは JDBC で読み書きするので、このSQLを実行する前にデプロイしても動く（その間は設定に出ない）。
-- Supabase の SQL Editor で、dev と prod の両方で実行する。何度実行しても大丈夫（IF NOT EXISTS）。
-- =====================================================================
ALTER TABLE users ADD COLUMN IF NOT EXISTS jlpt           VARCHAR(4);
ALTER TABLE users ADD COLUMN IF NOT EXISTS course_years   SMALLINT;
ALTER TABLE users ADD COLUMN IF NOT EXISTS student_number VARCHAR(20);
ALTER TABLE users ADD COLUMN IF NOT EXISTS class_name     VARCHAR(30);

ALTER TABLE users DROP CONSTRAINT IF EXISTS users_jlpt_check;
ALTER TABLE users ADD CONSTRAINT users_jlpt_check CHECK (jlpt IS NULL OR jlpt IN ('N1', 'N2', 'N3', 'N4', 'N5', 'NONE'));
ALTER TABLE users DROP CONSTRAINT IF EXISTS users_course_years_check;
ALTER TABLE users ADD CONSTRAINT users_course_years_check CHECK (course_years IS NULL OR course_years BETWEEN 1 AND 6);
