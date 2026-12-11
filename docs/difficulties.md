# JobTrack – Nhật ký khó khăn（苦労した点）

Ghi lại các vấn đề gặp phải trong quá trình làm, nguyên nhân và cách giải quyết.
Dùng để ôn lại và trả lời câu hỏi phỏng vấn「開発で苦労した点は？」.

---

## Tổng kết（3 tuần đầu: 2026-10-12 〜 11-01）

### Phân loại theo chủ đề

| Chủ đề | Mục | Điểm chính |
|---|---|---|
| Môi trường / DB | 1, 2, 3, 6 | Bảng mã `utf8mb4` trên Windows, script chạy lại được (冪等性), dọn user MySQL, cấu hình SQL dialect của IDE |
| Quản lý bí mật / Git | 4, 5, 21, 22 | Không commit mật khẩu thật, dùng biến môi trường; đổi email commit sang noreply trước khi public; ký tự xuống dòng (CRLF/LF) |
| Spring cơ bản | 7, 8, 11, 25 | Thiếu annotation thì Spring bỏ qua class; đọc kỹ package khi import; đường dẫn class + method được nối lại |
| Spring Security | 9 | Trang login riêng, logout bằng POST (CSRF) |
| Validation / dữ liệu nhập | 10, 12, 14 | Giới hạn theo cột DB và BCrypt (72 byte); chuỗi rỗng → `NULL`; kiểm tra trùng trừ chính nó (`IdNot`) |
| JPA / SQL | 13, 17, 23, 24, 27 | Sắp xếp ổn định bằng `id`; `@EntityGraph` chống N+1; `@JoinColumn` cho quan hệ; tên method = đường đi qua field; `@Query` + `GROUP BY` |
| Controller / màn hình | 15, 16, 25 | Chiều copy `entity ⇄ form`, PRG (`redirect:`), thêm lại dữ liệu Model khi hiện lại form |
| **Bảo mật** | **18**, 19 | **IDOR** qua URL và qua form, kiểm tra quyền ở server; không lộ stack trace |
| Java cơ bản | 26 | `int` không tự đổi thành `Long` (`0` vs `0L`) |
| Test | 28, 29 | Kiểm tra điều kiện test có đúng không; unit test bằng Mock, `contextLoads` cần DB |
| **Định vị sản phẩm** | **20** | Giải thích khác biệt với Google Calendar / ChatGPT; tài liệu phải khớp với thực tế |

### Bài học chung

| # | Bài học |
|---|---|
| 1 | **"Chạy được" chưa phải là "đúng"** (mục 8, 12, 13): phải mở DB, đọc log SQL để kiểm tra dữ liệu thật |
| 2 | **Không tin dữ liệu từ client** (mục 18): mọi ID từ URL / form / request đều phải kiểm tra chủ sở hữu ở server |
| 3 | **Ràng buộc ở DB phải lặp lại ở tầng ứng dụng** (mục 10, 12): `VARCHAR(100)` ↔ `@Size(max = 100)` để người dùng nhận thông báo dễ hiểu thay vì lỗi 500 |
| 4 | **Copy code cũ phải liệt kê chỗ khác biệt trước** (mục 11, 15): tên biến, URL, chiều gán dữ liệu |
| 5 | **Thử tấn công chính ứng dụng của mình** (mục 18): sửa URL, sửa HTML bằng F12 |

### 5 câu trả lời phỏng vấn nên học thuộc

| Chủ đề | Câu trả lời |
|---|---|
| Bảo mật (mục 18) | 「他のユーザーのデータにアクセスできないよう、全ての検索条件にログインユーザーのIDを含めました。URLのIDだけでなく、フォームから送られる企業IDもサーバー側で所有者を確認し、開発者ツールでHTMLを書き換えて攻撃できないことも確認しました。」 |
| パフォーマンス (mục 17) | 「一覧画面でN+1問題が起きないよう、@EntityGraphで関連データを一度のSQLで取得し、実際のSQLもログで確認しました。」 |
| データ品質 (mục 12) | 「未入力の項目が空文字で保存されていたため、前後の空白を除去し空文字をNULLに変換する処理を追加しました。」 |
| 入力チェック (mục 10) | 「入力チェックでは、DBの列の長さやBCryptの制限（72バイト）に合わせて文字数を制限しました。」 |
| 環境構築 (mục 1, 2) | 「Windows環境で日本語データの文字化けが発生したため、接続の文字コードをutf8mb4に統一しました。また、seedスクリプトは何度実行しても同じ結果になるよう改善しました。」 |

---

## Tuần 1

### 1. Lỗi tiếng Nhật khi nạp seed data (ERROR 1366)

- **Ngày:** 2026-10-12
- **Hiện tượng:** `mysql -u root -p jobtrack < seed.sql` → `ERROR 1366 (HY000): Incorrect string value: '\x86\xE3\x83...' for column 'name'`
- **Nguyên nhân:** Trên Windows, MySQL client mặc định gửi dữ liệu theo bảng mã của Windows (cp932), không phải UTF-8 → chữ Nhật trong file bị đọc sai.
- **Cách giải quyết:** Thêm `SET NAMES utf8mb4;` vào đầu `seed.sql` (hoặc chạy với `--default-character-set=utf8mb4`).
- **Bài học:** Luôn chỉ định bảng mã kết nối là `utf8mb4` khi làm việc với tiếng Nhật.
- **Câu trả lời phỏng vấn:**
  「Windows環境で日本語のテストデータを投入した際、文字コードの違いでエラーが発生しました。接続の文字コードをutf8mb4に指定して解決しました。」

### 2. Chạy lại seed bị lỗi trùng khóa (ERROR 1062)

- **Ngày:** 2026-10-12
- **Hiện tượng:** Chạy lại `seed.sql` → `ERROR 1062: Duplicate entry '1' for key 'users.PRIMARY'`
- **Nguyên nhân:** Lần chạy đầu, bảng `users` (chỉ có chữ ASCII) đã INSERT thành công, lỗi xảy ra ở bảng `companies` → dữ liệu bị lưu một nửa.
- **Cách giải quyết:** Thêm `TRUNCATE TABLE` cho tất cả bảng ở đầu `seed.sql` (tạm tắt `FOREIGN_KEY_CHECKS`) → chạy lại bao nhiêu lần cũng được.
- **Bài học:** Script dữ liệu nên viết sao cho chạy lại được nhiều lần (冪等性 – idempotent).
- **Câu trả lời phỏng vấn:**
  「途中で失敗しても再実行できるように、seedスクリプトの先頭で既存データを削除するよう改善しました。」

### 3. Dọn dẹp user MySQL cũ

- **Ngày:** 2026-10-12
- **Hiện tượng:** MySQL có nhiều user không rõ nguồn gốc (`capybara`, `SMCS`, `inventory_user`…), một số có host `%` (kết nối được từ mọi máy).
- **Cách giải quyết:** Dùng `SHOW GRANTS FOR` để xem user thuộc DB nào → `SHOW DATABASES` kiểm tra DB còn tồn tại không → `DROP USER` các user không còn dùng.
- **Bài học:** Tạo user riêng cho từng ứng dụng với quyền tối thiểu (最小権限の原則), xóa user khi bỏ dự án.

### 4. Mật khẩu suýt bị commit lên Git

- **Ngày:** 2026-10-12
- **Hiện tượng:** `create_app_user.sql` chứa mật khẩu thật ngay trước khi commit lần đầu.
- **Cách giải quyết:** Đổi lại thành `CHANGE_ME` trước khi commit. Spring Boot đọc mật khẩu từ biến môi trường `${DB_PASSWORD}` (đặt trong Run Configuration của IntelliJ).
- **Bài học:** Không bao giờ ghi mật khẩu thật vào file được quản lý bởi Git. Đã commit thì dù xóa sau vẫn còn trong lịch sử.

### 5. Biến môi trường có dấu nháy

- **Ngày:** 2026-10-12
- **Hiện tượng:** Nhập `DB_PASSWORD='xxx'` trong IntelliJ.
- **Nguyên nhân:** IntelliJ không tự bỏ dấu nháy → mật khẩu thành `'xxx'` (có cả dấu nháy).
- **Cách giải quyết:** Nhập không có dấu nháy: `DB_PASSWORD=xxx`.

### 6. File SQL bị IntelliJ format lại thành nhiều dòng

- **Ngày:** 2026-10-12
- **Hiện tượng:** `DROP DATABASE ...` bị tách thành `DROP` / `DATABASE ...`; xuất hiện 19 lỗi "Unable to resolve table" khi commit.
- **Nguyên nhân:** IntelliJ chưa biết SQL dialect (MySQL) và chưa kết nối DB.
- **Cách giải quyết:** Settings → SQL Dialects → Project SQL Dialect = MySQL; kết nối Data Source `jobtrack@localhost` trong bảng Database.
- **Bài học:** Cảnh báo của IDE không phải lúc nào cũng là lỗi thật — cần đọc nội dung để phân biệt.

### 7. Quên `@Configuration` → `@Bean` không chạy

- **Ngày:** 2026-10-15
- **Hiện tượng:** Viết `SecurityConfig` có `@Bean PasswordEncoder` nhưng thiếu `@Configuration` trên class.
- **Nguyên nhân:** Spring chỉ quét class có annotation (`@Configuration`, `@Service`, `@Controller`…). Không có nhãn → class bị bỏ qua, `@Bean` bên trong không được tạo.
- **Cách giải quyết:** Thêm `@Configuration`.
- **Bài học:** Annotation là "nhãn" để Spring nhận diện class — thiếu là Spring coi như không tồn tại.

### 8. `withUsername(user.getName())` thay vì email

- **Ngày:** 2026-10-16
- **Hiện tượng:** Đăng nhập vẫn chạy, nhưng danh tính người đăng nhập là tên ("Demo User") chứ không phải email.
- **Nguyên nhân:** Spring chỉ so mật khẩu khi đăng nhập; chuỗi trong `withUsername` là định danh dùng về sau (`authentication.getName()`).
- **Cách giải quyết:** Đổi thành `user.getEmail()` (email là UNIQUE, dùng được với `findByEmail`).
- **Bài học:** Lỗi "chạy được nhưng sai" là loại khó phát hiện nhất — cần hiểu dữ liệu sẽ được dùng ở đâu sau này.

### 9. Trang login riêng không hiện / `/logout` báo 404

- **Ngày:** 2026-10-16
- **Hiện tượng:** Đã có `login.html` nhưng vẫn hiện trang login mặc định; sau khi cấu hình thì mở `/logout` bằng URL bị 404.
- **Nguyên nhân:** Chưa có `securityFilterChain` với `loginPage("/login")`. Khi dùng trang login riêng, Spring không tạo trang xác nhận logout; logout phải gửi bằng **POST** (chống CSRF).
- **Cách giải quyết:** Thêm `securityFilterChain` (`loginPage`, `usernameParameter("email")`, `permitAll`); thêm form `th:action="@{/logout}" method="post"` vào trang chủ.
- **Câu trả lời phỏng vấn:**
  「ログアウトはCSRF対策のためPOSTで送信する必要があり、Thymeleafのth:actionで自動的にCSRFトークンを付与しています。」

### 10. Ô mật khẩu hiện 2 thông báo lỗi cùng lúc

- **Ngày:** 2026-10-16
- **Hiện tượng:** Để trống mật khẩu → hiện cả 「パスワードを入力してください」 và 「8文字以上…」.
- **Nguyên nhân:** Chuỗi rỗng vi phạm cả `@NotBlank` và `@Size(min = 8)`.
- **Cách giải quyết:** Bỏ `@NotBlank`, chỉ giữ `@Size(min = 8, max = 72)`. `max = 72` vì BCrypt chỉ xử lý tối đa 72 byte (quá dài sẽ lỗi 500).
- **Câu trả lời phỏng vấn:**
  「入力チェックでは、DBの列の長さやBCryptの制限（72バイト）に合わせて文字数を制限しました。」

---

## Tuần 2

### 11. Import nhầm `Model` và URL bị lặp `/companies/companies`

- **Ngày:** 2026-10-19
- **Hiện tượng:** Controller báo lỗi khi gọi `model.addAttribute`; sau khi sửa thì mở `/companies` bị 404.
- **Nguyên nhân:** (1) IntelliJ tự import `ch.qos.logback.core.model.Model` thay vì `org.springframework.ui.Model`. (2) Class có `@RequestMapping("/companies")` mà method lại ghi `@GetMapping("/companies")` → URL thực tế là `/companies/companies`.
- **Cách giải quyết:** Đổi import; method chỉ ghi `@GetMapping` (không có đường dẫn).
- **Bài học:** Khi IntelliJ gợi ý import, phải đọc **tên package**. Đường dẫn ở class và ở method được **nối lại** với nhau.

### 12. Ô để trống được lưu thành chuỗi rỗng, dấu cách lọt qua kiểm tra trùng

- **Ngày:** 2026-10-22
- **Hiện tượng:** Để trống 業界/URL thì DB lưu `''` chứ không phải `NULL`. Nhập 「テスト株式会社␣」 (có dấu cách) thì không bị báo trùng.
- **Nguyên nhân:** Form HTML luôn gửi mọi ô, ô trống được gửi thành `""`; Spring gán nguyên giá trị đó, không cắt khoảng trắng.
- **Cách giải quyết:** `@InitBinder` + `StringTrimmerEditor(true)` trong Controller: cắt khoảng trắng, chuỗi rỗng → `null`.
- **Bài học:** Lỗi "chạy được nhưng dữ liệu sai". Phải **mở DB kiểm tra** chứ không chỉ nhìn màn hình.
- **Câu trả lời phỏng vấn:**
  「未入力の項目が空文字で保存されていたため、前後の空白を除去し空文字をNULLに変換する処理を追加しました。」

### 13. Thứ tự danh sách thay đổi mỗi lần tải lại

- **Ngày:** 2026-10-22
- **Hiện tượng:** 5 công ty mẫu hiển thị theo thứ tự khác nhau giữa các lần.
- **Nguyên nhân:** `seed.sql` INSERT trong cùng 1 giây → `created_at` bằng nhau → MySQL không đảm bảo thứ tự.
- **Cách giải quyết:** Thêm điều kiện sắp xếp phụ: `OrderByCreatedAtDescIdDesc`.
- **Bài học:** Khi sắp xếp, luôn thêm một cột duy nhất (id) ở cuối để kết quả ổn định (quan trọng khi phân trang).

### 14. Sửa công ty bị báo trùng tên với chính nó

- **Ngày:** 2026-10-22
- **Hiện tượng:** Giữ nguyên tên, chỉ sửa メモ → 「この企業は既に登録されています」.
- **Nguyên nhân:** `existsByUserIdAndName` tìm thấy chính bản ghi đang sửa.
- **Cách giải quyết:** Thêm `existsByUserIdAndNameAndIdNot` (`id <> ?`) dùng riêng cho chức năng sửa.

### 15. Copy dữ liệu ngược chiều, quên `redirect:`

- **Ngày:** 2026-10-22
- **Hiện tượng:** (1) Form sửa hiện trống. (2) Sau khi lưu bị lỗi 500 "template might not exist".
- **Nguyên nhân:** (1) Viết `company.setName(form.getName())` thay vì `form.setName(company.getName())`. (2) `return "/companies"` → Spring hiểu là **tên template**, không phải URL.
- **Cách giải quyết:** Đảo chiều copy; POST thành công thì `return "redirect:/companies"` (PRG pattern).
- **Bài học:** `A.setX(B.getX())` = lấy từ B ghi vào A. Nếu nằm trong `@Transactional`, copy ngược sẽ **xoá trắng dữ liệu DB** (dirty checking).

### 16. Hiện lại form khi có lỗi thì mất dữ liệu trong Model

- **Ngày:** 2026-10-22, 2026-10-24
- **Hiện tượng:** Form sửa khi báo lỗi lại biến thành form thêm mới; dropdown 企業/ステータス bị trống.
- **Nguyên nhân:** `return "xxx/form"` ở nhánh lỗi tạo request mới, Model không còn `companyId` / `companies` / `statuses` từ lần GET trước.
- **Cách giải quyết:** Thêm lại vào Model ở **mọi chỗ** `return` về form; gom vào method `addFormOptions()` (DRY).

### 17. Lazy loading và vấn đề N+1

- **Ngày:** 2026-10-23
- **Hiện tượng:** Danh sách 応募 cần hiện tên công ty (`a.company.name`) trong khi `company` là `LAZY` và `open-in-view=false`.
- **Nguyên nhân:** Không tải trước thì sẽ bị `LazyInitializationException`, hoặc (nếu bật open-in-view) mỗi dòng phát sinh thêm 1 câu SQL (N+1).
- **Cách giải quyết:** `@EntityGraph(attributePaths = "company")` → chỉ 1 câu SQL có JOIN. Đã xác nhận bằng log SQL (`show-sql=true`).
- **Câu trả lời phỏng vấn:**
  「一覧画面でN+1問題が起きないよう、@EntityGraphで関連する企業を一度のSQLで取得しました。実際に発行されるSQLもログで確認しています。」

### 18. IDOR: truy cập / gắn dữ liệu vào tài khoản người khác

- **Ngày:** 2026-10-22, 2026-10-24
- **Hiện tượng (nếu không chặn):** (S1) Đổi số trên URL `/applications/1/edit` → xem/sửa hồ sơ người khác. (S2) Dùng F12 sửa `<option value>` của dropdown 企業 → hồ sơ bị gắn vào công ty người khác.
- **Nguyên nhân:** Server tin vào ID do client gửi lên (URL, form, hoặc request gửi thẳng bằng curl).
- **Cách giải quyết:** Mọi truy vấn đều lọc theo user đăng nhập: `findByIdAndUserId`, `findByIdAndCompanyUserId`; `companyId` trong form cũng phải qua `companyService.findOwned()`. Không thuộc user → 404.
- **Bài học:** Broken Access Control là #1 OWASP Top 10. Kiểm tra quyền phải làm ở **server**, giao diện không phải là bảo mật.
- **Câu trả lời phỏng vấn:**
  「他のユーザーのデータにアクセスできないよう、全ての検索条件にログインユーザーのIDを含めました。URLのIDだけでなく、フォームから送られる企業IDもサーバー側で所有者を確認しています。開発者ツールでHTMLを書き換えて実際に攻撃できないことも確認しました。」

### 19. Trang lỗi hiển thị stack trace

- **Ngày:** 2026-10-22, 2026-10-26
- **Hiện tượng:** Lỗi 404 hiện Whitelabel Error Page kèm tên package, class, số dòng.
- **Nguyên nhân:** Chưa có trang lỗi riêng; DevTools bật hiển thị chi tiết lỗi.
- **Cách giải quyết:** Tạo `templates/error/404.html` và `error/error.html` (Spring Boot tự dùng, không cần code Java).
- **Bài học:** Không để lộ thông tin nội bộ cho người dùng.

---

## Tuần 3

### 20. Thầy hỏi: "Khác gì Google Calendar / ChatGPT?" và 企画書 không khớp thực tế

- **Ngày:** 2026-10-26
- **Hiện tượng:** Khi thầy kiểm tra dự án, không giải thích được rõ JobTrack khác gì Google Calendar, ChatGPT. Thầy hỏi 企画書 có viết bằng AI không. Một số dòng trong 企画書 không đúng thực tế (ghi MySQL dùng Docker, ghi đã chặn đổi trạng thái không hợp lệ).
- **Nguyên nhân:** Chưa phân tích công cụ có sẵn; định vị AI là "chatbot" nên trùng với ChatGPT; 企画書 viết theo kế hoạch, không cập nhật theo thực tế.
- **Cách giải quyết:** Định vị lại: Calendar quản lý "thời gian", JobTrack quản lý "tiến độ xin việc"; AI không trò chuyện mà xử lý dữ liệu đã lưu và trả kết quả thành dữ liệu (trích hạn nộp → tạo task); kết nối Calendar thay vì cạnh tranh. Sửa 企画書 v2 cho khớp thực tế, ghi rõ có dùng AI để chỉnh văn bản.
- **Bài học:** Câu 「既存サービスとの違いは？」 chắc chắn sẽ bị hỏi. Tài liệu phải viết ở mức mình **giải thích được bằng lời**.
- **Câu trả lời phỏng vấn:**
  「Googleカレンダーは“時間”を管理しますが、JobTrackは企業ごとの選考状況や締切タスクなど“就活の進み具合”を管理します。予定はカレンダーに出力して連携します。」

### 21. Email cá nhân nằm trong lịch sử commit

- **Ngày:** 2026-10-26
- **Hiện tượng:** Trước khi public lên GitHub, 12 commit đều ghi email Gmail thật.
- **Cách giải quyết:** Bật 「Keep my email addresses private」 trên GitHub, `git config user.email` sang email noreply, sửa lại tác giả toàn bộ commit bằng `git filter-branch --env-filter`, xoá bản sao lưu `refs/original`. Kiểm tra lại toàn bộ lịch sử không có mật khẩu trước khi push.
- **Bài học:** Viết lại lịch sử chỉ an toàn **trước** khi push. Public repo thì kiểm tra cả **lịch sử**, không chỉ file hiện tại.

### 22. File không sửa gì nhưng Git báo thay đổi toàn bộ

- **Ngày:** 2026-10-27
- **Hiện tượng:** `Company.java`, `User.java` hiện "sửa 90 dòng" dù nội dung code giống hệt.
- **Nguyên nhân:** Ký tự xuống dòng bị đổi (Windows `CRLF` ⇄ `LF`).
- **Cách giải quyết:** Rollback 2 file, không đưa vào commit.
- **Bài học:** Trước khi commit phải xem **danh sách file và diff**, không tick tất cả.

### 23. Dùng sai annotation trong Entity

- **Ngày:** 2026-10-27
- **Hiện tượng:** `Task.java` dùng `@Column` cho quan hệ `@ManyToOne`, và `@NotNull` thay cho `@Column(nullable = false)`.
- **Nguyên nhân:** Nhầm giữa annotation của JPA (mô tả DB) và Bean Validation (kiểm tra dữ liệu nhập).
- **Cách giải quyết:** Quan hệ dùng `@JoinColumn(name = "application_id", nullable = false)`; NOT NULL ở DB dùng `@Column(nullable = false)`; `@NotNull` để ở Form.
- **Bài học:** **Entity mô tả DB, Form kiểm tra người dùng nhập.** `@NotNull` trên kiểu `boolean` là vô nghĩa (kiểu nguyên thuỷ không bao giờ `null`).

### 24. Tên method Repository sai đường đi

- **Ngày:** 2026-10-27, 10-29
- **Hiện tượng:** `findByUserId` cho Task, `countByUserId` cho Application → app không khởi động (`No property 'user' found`). Lỗi chính tả `CreateAt`. Quên `extends JpaRepository`.
- **Nguyên nhân:** Task / Application không có field `user`; phải đi qua các quan hệ.
- **Cách giải quyết:** Tên method = **đường đi qua các field**: Company → `UserId`, Application → `CompanyUserId`, Task → `ApplicationCompanyUserId`.
- **Bài học:** Tên method dựa vào **tên field trong Entity**, không phải tên cột DB hay URL. Spring kiểm tra lúc khởi động nên restart là biết ngay.

### 25. Copy Controller nhưng sót tên Model và annotation

- **Ngày:** 2026-10-27
- **Hiện tượng:** (1) Bấm 登録 → **405** (thiếu `@PostMapping` ở `create`). (2) `/tasks` lỗi 500 (thiếu `today` trong Model). (3) Form lỗi 500 (`addFormOptions` đưa `tasks` thay vì `applications`).
- **Nguyên nhân:** Copy từ `ApplicationController` mà không đối chiếu với spec của HTML.
- **Cách giải quyết:** Đối chiếu **tên trong Model** với `${...}` trong HTML.
- **Bài học:** Field được inject mà **không dùng ở đâu** (IntelliJ tô xám) là dấu hiệu còn thiếu một bước.

### 26. `0` và `0L`

- **Ngày:** 2026-10-29
- **Hiện tượng:** `Map<ApplicationStatus, Long>.put(status, 0)` báo lỗi compile.
- **Nguyên nhân:** `0` là `int`, chỉ tự đóng gói thành `Integer`, không thành `Long`.
- **Cách giải quyết:** `0L`.

### 27. Đếm theo trạng thái: tên method không diễn tả được `GROUP BY`

- **Ngày:** 2026-10-29
- **Nội dung:** Dashboard cần số hồ sơ theo từng trạng thái.
- **Cách giải quyết:** Viết JPQL bằng `@Query` (`SELECT a.status AS status, COUNT(a) AS count ... GROUP BY a.status`), nhận kết quả bằng interface projection `StatusCount`. Trạng thái không có trong DB thì bù 0 bằng `EnumMap` (giữ đúng thứ tự enum).
- **Câu trả lời phỏng vấn:**
  「単純な検索はメソッド名から自動生成し、集計（GROUP BY）は@QueryでJPQLを書きました。DBに存在しないステータスも0件で表示するため、EnumMapで全ステータスを初期化しています。」

### 28. Test bảo mật bị sai điều kiện

- **Ngày:** 2026-10-29
- **Hiện tượng:** Test S1 ra 404, nhưng URL là `localhost:8080/localhost:8080/tasks/1/edit`. Một lần khác thì đang đăng nhập bằng **demo** (chủ của dữ liệu) nên mở được.
- **Nguyên nhân:** 404 do **URL không tồn tại**, không phải do kiểm tra quyền.
- **Bài học:** Kết quả đúng chưa chắc test đúng. Phải kiểm tra **điều kiện test** (tài khoản, URL) trước khi kết luận.

### 29. Unit test với JUnit + Mockito

- **Ngày:** 2026-10-29
- **Nội dung:** Viết 4 unit test cho `TaskService`, `DashboardService` bằng Mock (không cần DB). Test mặc định `contextLoads` cần MySQL nên lỗi khi chạy toàn bộ.
- **Cách giải quyết:** Thêm `DB_PASSWORD` vào template JUnit của IntelliJ (không lưu vào Git) → 5 test xanh. Thử "phá code" (xoá dòng kiểm tra quyền) để thấy test chuyển đỏ.
- **Câu trả lời phỏng vấn:**
  「JUnitとMockitoでServiceの単体テストを書きました。他人の応募IDではタスクが保存されないことをテストで確認しています。」

---

## Tuần 4

### 30. Thuật toán trùng giờ: nhầm điều kiện "trùng" và "không trùng"

- **Ngày:** 2026-11-05
- **Hiện tượng:** Viết `aStart.isAfter(bEnd) && aEnd.isAfter(bStart)` → test 「一部が重なる」 đỏ.
- **Nguyên nhân:** `aStart > bEnd` là điều kiện **không trùng** (A nằm hẳn sau B). Ngoài ra 2 trường hợp không trùng phải nối bằng `||` (không thể vừa trước vừa sau).
- **Cách giải quyết:** Không trùng = `aStart >= bEnd || aEnd <= bStart` → lấy phủ định (De Morgan) → `aStart.isBefore(bEnd) && aEnd.isAfter(bStart)`. Dùng `<` (không phải `<=`) nên chạm biên (13:00 kết thúc / 13:00 bắt đầu) không tính là trùng.
- **Bài học:** Điều kiện khó thì nghĩ từ trường hợp ngược lại rồi phủ định. Vẽ trục thời gian ra giấy.
- **Câu trả lời phỏng vấn:**
  「重ならない条件（完全に前／完全に後）を考え、ド・モルガンの法則で否定して重複条件を導きました。境界が接するだけのケースもテストで確認しています。」

### 31. Dùng `+` / `<` với `LocalDateTime`

- **Ngày:** 2026-11-05
- **Hiện tượng:** `iStart + INTERVIEW_DURATION` báo lỗi compile.
- **Nguyên nhân:** Toán tử `+ < >` chỉ dùng cho số (và `+` cho String). `LocalDateTime` là object.
- **Cách giải quyết:** `iStart.plus(INTERVIEW_DURATION)`; so sánh bằng `isBefore` / `isAfter`.

### 32. Khai báo `Duration` thay vì `double`

- **Ngày:** 2026-11-05
- **Hiện tượng:** `Duration hours = Duration.between(...).toMinutes() / 60.0;` → `merge` báo lỗi.
- **Nguyên nhân:** Kiểu thay đổi qua chuỗi gọi: `Duration` → `.toMinutes()` = `long` → `/ 60.0` = `double`.
- **Cách giải quyết:** `double hours = ...`.
- **Bài học:** Kiểu của biến = kiểu của **kết quả cuối cùng** bên phải dấu `=`.

### 33. Gom giờ theo tuần bằng `Map.merge` và lặp `Map`

- **Ngày:** 2026-11-05
- **Nội dung:** Cộng giờ ca theo tuần (thứ Hai = `previousOrSame(MONDAY)`), cảnh báo > 28 giờ.
- **Khó khăn:** Chưa hiểu `merge`; viết `for (Map<...> total : totals)` → lỗi.
- **Cách giải quyết:** `merge(key, v, Double::sum)` = chưa có key thì `put`, có rồi thì cộng dồn. Lặp map bằng `for (Map.Entry<K,V> e : map.entrySet())`. Dùng `TreeMap` để tuần tự sắp xếp theo ngày.
- **Điểm chưa xử lý:** Ca qua nửa đêm CN→T2 bị tính hết vào tuần cũ (hiếm, chấp nhận).
- **Câu trả lời phỏng vấn:**
  「留学生の資格外活動は週28時間までなので、シフトを週（月曜始まり）ごとに集計し、超過したら警告します。TreeMapとmergeで週ごとに合計しています。」

### 34. IntelliJ báo `Unable to resolve table 'part_time_shifts'` khi commit

- **Ngày:** 2026-11-05
- **Hiện tượng:** Commit báo 3 errors trong `seed.sql`.
- **Nguyên nhân:** IntelliJ kiểm tra SQL theo cấu trúc DB đã lưu từ trước, chưa biết bảng mới. MySQL thật đã có bảng (seed chạy ra 8 dòng).
- **Cách giải quyết:** Commit Anyway. Refresh tab Database để hết báo.
- **Bài học:** Đọc nội dung lỗi trước khi quyết định bỏ qua; build + test xanh là bằng chứng code Java không lỗi.

### 35. Viết test trước, code sau

- **Ngày:** 2026-11-05
- **Nội dung:** `ShiftServiceTest` (8 test) có sẵn trước khi viết thuật toán → ban đầu 5 đỏ → sửa từng method đến 13/13 xanh. Sau đó kiểm tra trên trình duyệt: thêm/sửa/xoá ca thì tổng giờ cập nhật đúng (29 → 34 → 31 → 29), thêm phỏng vấn 20:10 vào ca 17–22 thì hiện 「面接と重複」.
- **Câu trả lời phỏng vấn:**
  「先にテストを用意し、赤から緑になるまで実装しました。部分的な重複・包含・境界・別の日など、境界値を意識してテストケースを作りました。」

---

## Tuần 5

### 36. Trang AI lỗi 500: `application` là tên dành riêng của Thymeleaf

- **Ngày:** 2026-11-12
- **Hiện tượng:** Mở `/applications/{id}/ai-tasks` → 500. Log: `Property or field 'name' cannot be found on null` ở `${application.company.name}`.
- **Nguyên nhân:** Trong Thymeleaf + Spring, `${application}` trỏ tới **ServletContext** (phạm vi application), không phải biến trong Model. Nên `application.company` = `null`.
- **Cách giải quyết:** Đổi tên Model thành `jobApplication`.
- **Bài học:** Unit test chỉ kiểm tra Service, không bắt được lỗi ở màn hình → phải chạy thử trên trình duyệt. Tránh đặt tên Model là `application`, `session`, `request`, `param`.
- **Câu trả lời phỏng vấn:**
  「単体テストはすべて通っていましたが、画面で500エラーが出ました。Thymeleafでは application が予約された名前だったのが原因で、Modelの名前を変えて解決しました。テストだけでなく実際に動かして確認する大切さを学びました。」

### 37. AI trả về 404: model đã bị nhà cung cấp ngừng

- **Ngày:** 2026-11-12
- **Hiện tượng:** Bấm 「AIで締切を抽出する」 → 「AIへのリクエストが拒否されました（404）」.
- **Nguyên nhân:** Model mặc định `llama-3.3-70b-versatile` đã bị Groq ngừng từ 2026-08-16.
- **Cách giải quyết:** Đổi sang `openai/gpt-oss-120b` (Groq khuyến nghị). Tên model để trong `application.properties` và có thể ghi đè bằng biến môi trường `GROQ_MODEL` → đổi model không cần sửa code.
- **Bài học:** Model AI có "hạn sử dụng". Kiểm tra trang deprecations của nhà cung cấp; để tên model ở cấu hình, không viết cứng trong code. Nhờ đã đổi lỗi HTTP thành `AiException` nên app không sập mà hiện thông báo dễ hiểu.
- **Câu trả lời phỏng vấn:**
  「AIのモデルが提供終了になっていて404になりました。モデル名を設定ファイルと環境変数で変えられるようにしていたので、コードを変えずに対応できました。」

### 38. API key bị lộ trong chat

- **Ngày:** 2026-11-12
- **Hiện tượng:** Dán Groq API key vào chat để nhờ cài đặt.
- **Cách giải quyết:** Xoá key cũ trên console.groq.com → tạo key mới → tự đặt vào Run Configuration của IntelliJ (`GROQ_API_KEY`). Kiểm tra repo: key chỉ nằm trong `.idea/workspace.xml`, mà `.idea` đã có trong `.gitignore`.
- **Bài học:** Key đã lộ ở đâu (chat, ảnh chụp màn hình, Git) thì coi như đã bị lộ → thu hồi ngay, không chỉ xoá chỗ bị lộ. Che mật khẩu/key trước khi chụp màn hình.
- **Câu trả lời phỏng vấn:**
  「APIキーを誤って共有してしまったことがあり、すぐに無効化して新しいキーを発行しました。キーは環境変数で管理し、Gitに含まれないことも確認しています。」

### 39. Đọc và kiểm tra kết quả AI

- **Ngày:** 2026-11-09
- **Nội dung:** Thiết kế prompt (ngày hôm nay, mẫu JSON, cấm bịa, không có thì `{"tasks":[]}`) và `parse` (bỏ ngày sai định dạng, ngày quá khứ, title rỗng, tối đa 10). Cache bằng `ai_results`.
- **Bài học:** Kết quả AI = dữ liệu bên ngoài, giống input người dùng → luôn kiểm tra lại. AI chỉ đề xuất, người dùng xác nhận rồi mới lưu.
- **Câu trả lời phỏng vấn:**
  「AIの回答は必ず正しいとは限らないので、提案だけにして、利用者の確認後に保存します。コード側でも日付の形式や過去日を検証しています。」

---

## Tuần 6

### 40. Ba tính năng AI lặp lại cùng một đoạn cache → tách class dùng chung

- **Ngày:** 2026-11-16
- **Nội dung:** Tuần 5 viết cache (`findOrCallAi`) bên trong `AiTaskService`. Tuần 6 thêm 2 tính năng AI nữa → nếu copy thì 3 chỗ giống nhau.
- **Cách giải quyết:** Tách ra `AiResultCacheService.getOrGenerate(application, type, prompt)`. Mỗi tính năng chỉ còn phần riêng: `buildPrompt` + `parse`. Test cache chuyển sang `AiResultCacheServiceTest`, test của từng tính năng chỉ cần mock `AiResultCacheService`.
- **Bài học:** Refactor khi thấy lặp lại lần thứ 2–3 (DRY). Có test sẵn nên dám sửa code cũ: sửa xong chạy lại thấy xanh là yên tâm.
- **Câu trả lời phỏng vấn:**
  「AI機能が3つに増えたときに、キャッシュの処理を共通のクラスに切り出しました。機能ごとに違うのはプロンプトと回答のチェックだけになり、テストも書きやすくなりました。」

### 41. Truy vấn 面接 theo `applicationId` không có userId → phải kiểm tra quyền trước

- **Ngày:** 2026-11-16
- **Nội dung:** `InterviewRepository.findByApplicationIdOrderByRoundAscIdAsc` chỉ lọc theo ID 応募, không có điều kiện user.
- **Cách giải quyết:** Luôn gọi `applicationService.findOwned(user, id)` (404 nếu không phải của mình) **trước** khi đọc 面接. Test: `/applications/9999/ai-questions` → 404.
- **Bài học:** Khi một query không chứa userId, chỗ gọi nó phải chịu trách nhiệm kiểm tra quyền. Ghi rõ trong comment của repository.

### 42. AI hỏi về 「実務」 dù người dùng là sinh viên → cải thiện prompt

- **Ngày:** 2026-11-16
- **Hiện tượng:** Chạy thử với サクラシステム: câu Q5 là 「Java、SQLの基礎知識を**実務で**どのように活かしてきたか」. Sinh viên mới tốt nghiệp không trả lời được.
- **Nguyên nhân:** Prompt không nói người dùng là ai → AI tự giả định là người đã đi làm.
- **Cách giải quyết:** Thêm vào prompt: 「応募者は新卒の学生…実務経験を前提にした質問はせず、授業・個人開発・チーム開発・アルバイトの経験を聞く」. Thêm assert `contains("新卒")` vào test.
- **Bài học:** Unit test chỉ kiểm tra được **hình thức** (JSON đúng, đủ phần). **Chất lượng** câu trả lời của AI phải đọc kết quả thật mới thấy → chạy thử, đọc, sửa prompt.
- **Câu trả lời phỏng vấn:**
  「実際に動かしてみると、学生なのに『実務経験』を聞く質問が出ました。プロンプトに応募者が新卒の留学生であることを書き、授業や個人開発の経験を聞くように改善しました。」

### 43. Kết quả AI tiếng Việt vẫn giữ thuật ngữ tiếng Nhật

- **Ngày:** 2026-11-16
- **Nội dung:** Giải thích bằng tiếng Việt nhưng giữ 「エントリーシート」「自己PR」「説明会」 trong ngoặc.
- **Lý do thiết kế:** Có chủ ý (`SummaryLanguage.VI`): du học sinh hiểu nghĩa bằng tiếng Việt, nhưng khi đi 就活 thật vẫn phải biết từ tiếng Nhật.

### 44. AI chỉnh câu trả lời nhưng tự bịa thêm thành quả

- **Ngày:** 2026-11-16
- **Hiện tượng:** Câu trả lời gốc chỉ có 「Spring Boot+MySQLで就活管理アプリ、ステータス別の件数を数えるSQL、むずかしかった」. 修正例 lại thêm 「パフォーマンスチューニングを学びました」「ユーザーからは操作性が向上したとの評価をいただきました」.
- **Nguyên nhân:** Prompt chỉ ghi chung chung 「書かれていない経験や数字を作らないで」 → AI vẫn "làm đẹp" câu trả lời bằng thành quả tưởng tượng.
- **Cách giải quyết:** Viết prompt cụ thể hơn:
  - Liệt kê rõ những thứ **không được thêm**: 成果、評価、数字、使った技術、学んだこと、気持ち.
  - Giải thích **lý do** (bị hỏi sâu sẽ không trả lời được).
  - Chỗ thiếu → 【ここに苦労をどう解決したか】.
  - Cuối prompt bắt AI **tự kiểm tra lại**.
  
  → Lần chạy lại: 修正例 chỉ còn sự thật của người dùng + 【どのように苦労を解決したか】.
- **Bài học:** Lệnh cấm mơ hồ thì AI dễ bỏ qua; phải **cụ thể + có lý do + tự kiểm tra**. Tính năng "sửa câu trả lời phỏng vấn" mà bịa kinh nghiệm thì có hại cho người dùng.
- **Câu trả lời phỏng vấn:**
  「回答の添削で、AIが本人の書いていない成果を足してしまいました。面接で深く聞かれると答えられなくなるので、足してはいけないものを具体的に並べ、足りない部分は【 】で本人が書き足すようにプロンプトを改善しました。」

### 45. Câu hỏi giống hệt nhau mỗi lần tạo

- **Ngày:** 2026-11-16
- **Nguyên nhân:** Cache theo prompt + `temperature: 0` → cùng đầu vào thì luôn ra cùng kết quả. Tốt cho tính năng trích deadline, nhưng không hợp với luyện phỏng vấn.
- **Cách giải quyết:** Nút 「別の質問を作る」: gửi các câu đã ra (hidden input, tối đa 20 câu, đã lọc trùng / cắt dài) → thêm vào prompt 「これらとは違う質問を」 → prompt khác → cache khác → câu hỏi mới. Không cần sửa `AiClient` hay temperature.
- **Bài học:** Dùng lại cơ chế có sẵn (cache theo prompt) thay vì thêm tham số mới. Giá trị gửi từ màn hình (`excluded`) phải được lọc trước khi đưa vào prompt.

### 46. Ý tưởng "đưa cả tài liệu vào, tự tra web" → giữ đúng 企画書

- **Ngày:** 2026-11-16
- **Nội dung:** Muốn đưa file thông báo 説明会 của trường (Word, 9 công ty) vào app để tự sắp xếp, nếu thiếu thì tự tra web.
- **Quyết định:** Làm phần "AI sắp xếp tài liệu của người dùng thành dữ liệu" (đúng 企画書: AI xử lý dữ liệu của người dùng). **Không** tự tra web (lệch 企画書, cần API tìm kiếm, dễ sai) → thay bằng link 「🔍 公式サイト・採用情報を検索」 để người dùng tự kiểm tra.
- **Bài học:** Ý tưởng mới → so với 企画書 và thời gian còn lại trước khi làm. Chọn phần cốt lõi, để phần rủi ro sau.

### 47. AI bỏ sót 7/9 công ty khi tài liệu dài

- **Ngày:** 2026-11-16
- **Hiện tượng:** Tài liệu có 9 công ty (①〜⑨) nhưng AI chỉ trả về 2 công ty, không báo lỗi gì.
- **Cách giải quyết:**
  - Prompt: 「1社も省略せずに、①②③…の番号すべて」.
  - Bắt AI trả thêm `totalCount` (số công ty nó đếm được) → nếu số công ty trả về ít hơn → hiện cảnh báo vàng.
  - Tăng `max_completion_tokens` lên 8192 để câu trả lời dài không bị cắt.
  
  → Chạy lại: đủ 9 công ty, ngày tháng đúng (kể cả 1/15 → 2027-01-15).
- **Bài học:** AI có thể "lười" mà vẫn trả JSON đúng định dạng → test đơn vị không bắt được. Cần **kiểm tra số lượng** (AI tự đếm, code so sánh).
- **Câu trả lời phỏng vấn:**
  「9社の資料なのに、AIが2社だけ返すことがありました。AIに企業数も数えさせ、返ってきた数と比べて足りなければ注意を表示するようにしました。」

### 48. Đọc file Word không dùng thư viện + an toàn

- **Ngày:** 2026-11-16
- **Nội dung:** .docx = file ZIP; nội dung ở `word/document.xml`. Đọc bằng `ZipInputStream` + DOM của JDK, không thêm Apache POI.
- **Bảo mật:**
  - **XXE**: XML có thể chứa `<!DOCTYPE … SYSTEM "file:///etc/passwd">` để đọc file trên server → cấm DOCTYPE.
  - **ZIP bomb**: file nhỏ nhưng giải nén ra rất lớn → giới hạn 10MB khi đọc.
  - Upload tối đa 5MB, chỉ nhận .docx / .txt.
  - Có test cho trường hợp DOCTYPE.
- **Câu trả lời phỏng vấn:**
  「アップロードされたファイルは信頼できないデータとして扱い、XXEとZIP爆弾の対策をしています。」

### 49. Các lỗi nhỏ khi chạy với tài liệu thật

- **Ngày:** 2026-11-16
- 職種 của DMM dài hơn 100 ký tự → bị cắt giữa chữ. → Prompt bảo viết tên 職種 ngắn; nếu vẫn dài thì không cắt giữa chữ mà thêm 「ほか」.
- 「N1以上」 bị AI đưa vào 「留学生の条件」 thay vì 「日本語」 → code tự chuyển sang 「日本語」 (regex `N[1-5](以上)?`).
- **Bài học:** Phải chạy với **dữ liệu thật** mới thấy những lỗi này.

### 50. Import cùng tài liệu 2 lần → 応募 và タスク bị trùng

- **Ngày:** 2026-11-16
- **Hiện tượng:** DMM.com, KDDIアイレット đã import 1 lần; import lại cả tài liệu → mỗi công ty có **2 応募 giống hệt** + 2 task 説明会.
- **Nguyên nhân:** Chỉ chống trùng **công ty** (theo tên), chưa chống trùng **応募** và **タスク**.
- **Cách giải quyết:**
  - 応募: cùng công ty + cùng 職種 → dùng lại (`findFirstByCompanyIdAndPosition`).
  - タスク: cùng 応募 + cùng tên + cùng ngày → không tạo (`existsByApplicationIdAndTitleAndDueDate`).
  - Màn hình xác nhận: công ty 「登録済み」 mặc định **không tick**.
  - Thông báo: 「応募 X 件（既存 Y 件）」.
  - Test 「2回取り込んでも二重にならない」.
- **Bài học:** Thao tác "nhập hàng loạt" phải nghĩ tới việc **chạy lại nhiều lần** (idempotent). Người dùng rất hay import lại cùng một file.
- **Phát hiện thêm khi test lại:** AI mỗi lần viết 職種 hơi khác (「インフラ**領域**」 vs 「インフラ**エンジニア**」) → so sánh chính xác không nhận ra trùng. → Với công ty 登録済み: lấy 職種 của 応募 đã có làm giá trị mặc định + hiện 「既存の応募：…」 để người dùng chọn. **Không dựa vào việc AI trả lời giống nhau mỗi lần.**
- **Câu trả lời phỏng vấn:**
  「同じ資料を2回取り込むと応募が二重になる不具合がありました。企業・応募・タスクそれぞれで既存のデータを確認し、何回取り込んでも同じ結果になるようにしました。」

---

## Tuần 7

### 51. Đổi nơi deploy: AWS → Supabase + Vercel（MySQL → PostgreSQL）

- **Ngày:** 2026-11-16
- **Quyết định:** Dùng dịch vụ miễn phí: Supabase（PostgreSQL）+ Vercel（Container Runtime, Beta）. Không cài DB trên máy: `jobtrack-dev` / `jobtrack-prod`.
- **Những gì phải đổi:**

| MySQL | PostgreSQL |
|---|---|
| `AUTO_INCREMENT` | `GENERATED BY DEFAULT AS IDENTITY` |
| `DATETIME` | `TIMESTAMP` |
| `ON UPDATE CURRENT_TIMESTAMP` | trigger `set_updated_at()` |
| `'...\n...'` | `E'...\n...'` |
| `SET FOREIGN_KEY_CHECKS=0; TRUNCATE` | `TRUNCATE ... RESTART IDENTITY CASCADE` |
| Chèn id cố định | Phải `setval` để lần INSERT sau không trùng id |

- **Vấn đề của serverless:** Vercel tắt app sau 5 phút không có truy cập → session trong bộ nhớ mất → bị đăng xuất. → **Spring Session JDBC** (lưu session trong bảng `spring_session`).
- **Giờ của server:** Server dùng UTC → 「今日」 bị lệch → `TZ=Asia/Tokyo` trong Dockerfile.
- **Bảo mật Supabase:** Bảng trong `public` bị công khai qua REST API → bật RLS + thu hồi quyền `anon/authenticated` + user riêng `jobtrack_app`.
- **Bài học:** Nhờ dùng JPA nên code Java gần như không đổi; chỉ có SQL và cấu hình. Đổi môi trường chạy (serverless) thì phải xem lại những thứ "nằm trong bộ nhớ" (session, cache).
- **Câu trả lời phỏng vấn:**
  「無料で公開するために、MySQL から PostgreSQL（Supabase）へ移行し、Vercel にデプロイしました。サーバーレスではアプリが止まるとセッションが消えるので、Spring Session でセッションを DB に保存しました。」

---

### 52. Kết nối Supabase: chọn cách kết nối miễn phí + lỗi mật khẩu

- **Ngày:** 2026-11-19
- **Hiện tượng 1:** Màn hình Connect của Supabase mặc định là **Direct connection** → chỉ có IPv6; muốn dùng IPv4 phải mua **IPv4 add-on (tốn tiền)**.
- **Cách giải quyết 1:** Dùng **Session pooler**（`aws-0-ap-northeast-1.pooler.supabase.com:5432`）→ IPv4 miễn phí. Username phải có dạng `jobtrack_app.<project-ref>` để pooler biết là project nào.
- **Hiện tượng 2:** App không khởi động: `Unable to determine Dialect without JDBC metadata`. Lỗi này không nói rõ nguyên nhân.
- **Nguyên nhân 2:** Xem **Logs → Pooler** trên Supabase thấy `password authentication failed for user "jobtrack_app"`. Mật khẩu trong IntelliJ khác mật khẩu trong DB (SQL Editor có hộp xác nhận "Potential issue" → lệnh chưa chạy mà tưởng đã chạy).
- **Cách giải quyết 2:** `ALTER ROLE jobtrack_app WITH PASSWORD '...'`; soạn mật khẩu ở 1 chỗ rồi copy sang SQL Editor và biến `DB_PASSWORD` → 2 nơi chắc chắn giống nhau. Sau khi chạy luôn xác nhận dòng "Success".
- **Kiểm tra sau khi chuyển DB (chạy trên localhost với Supabase):** INSERT（id tiếp theo = 6 → `setval` đúng）, UPDATE（trigger `updated_at`）, boolean `done`, chuỗi có xuống dòng, xoá theo CASCADE, session lưu trong `spring_session`, cache AI（lần 2: 3.1 giây → 0.25 giây）, test 64/64.
- **Bài học:** Lỗi của framework thường chỉ là "hậu quả" → tìm `Caused by` cuối cùng hoặc xem log phía server（DB）để biết nguyên nhân thật. Trước khi chọn tuỳ chọn mặc định của dịch vụ cloud, kiểm tra xem có tốn tiền không.
- **Câu trả lời phỏng vấn:**
  「起動時のエラーメッセージだけでは原因が分からなかったので、Supabase 側のログを確認し、パスワード認証の失敗だと特定しました。エラーの表面だけでなく、接続先のログも見て原因を切り分けるようにしています。」

---

### 53. Thiết kế lại giao diện（和モダン）+ sáng/tối + 3 ngôn ngữ（JA / EN / VI）

- **Ngày:** 2026-11-19
- **Cách làm:** Vẽ 3 mẫu Dashboard → chọn mẫu B（藍 × 朱）→ áp vào app bằng **biến CSS của Bootstrap 5.3**（`data-bs-theme="light|dark"`）, không đổi thư viện.
- **Sáng/tối:** Lưu trong `localStorage`; lần đầu theo cài đặt của máy（`prefers-color-scheme`）. Script nhỏ trong `<head>` đặt theme **trước khi vẽ trang** → không bị nháy trắng.
- **Đa ngôn ngữ:** `MessageSource` + `messages.properties`（ja, mặc định）/ `_en` / `_vi`, `LocaleChangeInterceptor`（`?lang=en`）, `CookieLocaleResolver`（nhớ 1 năm）. 240 key; viết script đối chiếu để 3 file không thiếu key.
- **Những chỗ dễ sót:**
  - Nhãn của enum（`status.label`）đang viết cứng tiếng Nhật → đổi sang `#messages.msg('status.' + s.name())`; `getLabel()` giữ lại cho prompt của AI.
  - Thông báo validation: `message = "{valid.max100}"` → Spring Boot tự tra trong `messages*.properties` theo ngôn ngữ đang chọn.
  - `rejectValue(field, code, "câu tiếng Nhật")` → chỉ truyền **code**（key）.
  - Hộp `confirm('...')` viết trong HTML → chuyển sang `data-confirm` + JS chung.
  - Ngày tháng: mẫu định dạng cũng là message（`fmt.date`）→ JA `2026/11/19`, EN `Nov 19, 2026`, VI `19/11/2026`.
  - Số ít/số nhiều tiếng Anh: `{0,choice,1#1 day|1<{0} days}`.
  - Font Nhật không đủ dấu tiếng Việt → khi `lang=vi` đổi sang Be Vietnam Pro / Noto Serif.
  - Thymeleaf 3.1 không cho dùng `request` trong template → `@ControllerAdvice` truyền `currentPath` để tô sáng menu.
- **Chưa làm:** Thông báo lỗi do AI / service sinh ra vẫn là tiếng Nhật（nằm trong service và test）.
- **Bài học:** Đa ngôn ngữ nên làm từ đầu; viết cứng chữ trong template rồi sửa sau thì phải đụng vào mọi file.
- **Câu trả lời phỏng vấn:**
  「留学生の就活も想定して、画面を日本語・英語・ベトナム語で切り替えられるようにしました。Spring の MessageSource で文言を外部ファイルに分け、入力チェックのメッセージや日付の形式も言語ごとに変わります。ダークモードは Bootstrap の CSS 変数で実装しました。」

---

### 54. Thông báo lỗi của AI / service vẫn là tiếng Nhật
- **Ngày:** 2026-11-23
- **Hiện tượng:** Đổi giao diện sang EN/VI nhưng lỗi của AI（"APIキーが設定されていません"…）và lỗi đọc file .docx vẫn hiện tiếng Nhật.
- **Nguyên nhân:** Service ném `new AiException("câu tiếng Nhật")` – service không biết người dùng đang chọn ngôn ngữ nào.
- **Cách giải quyết:** Exception chỉ mang **mã lỗi + tham số**（interface `LocalizedError`）. Controller/template dịch bằng `#messages.msgWithParams(code, args)`. Test vẫn kiểm tra được mã lỗi.
- **Bài học:** Tầng service không nên trả về câu chữ hiển thị; trả về mã, tầng hiển thị lo việc dịch.
- **Câu trả lời phỏng vấn:** 「エラーはコードとパラメータだけを持たせ、画面側で利用者の言語に翻訳しています。Service は表示の言語を知らなくてよくなりました。」

### 55. Xác nhận email & quên mật khẩu（Brevo）
- **Ngày:** 2026-11-23
- **Hiện tượng:** Ai cũng đăng ký được bằng email giả; quên mật khẩu thì không có cách lấy lại.
- **Chọn dịch vụ:** Brevo gói Free（300 mail/ngày, không cần tên miền riêng）. Gửi bằng **HTTP API（HTTPS 443）** thay vì SMTP vì môi trường serverless thường chặn cổng SMTP. Không có `BREVO_API_KEY` → chỉ in mail ra log（dev không cần tài khoản）.
- **Thiết kế token:** 32 byte ngẫu nhiên（`SecureRandom`）trong link; DB chỉ lưu **SHA-256**. Có hạn（xác nhận 24h, đặt lại 30 phút）, dùng 1 lần, tạo link mới thì link cũ bị vô hiệu, gửi lại tối đa 1 lần/phút.
- **Không để lộ email đã đăng ký:** "Quên mật khẩu" và "gửi lại mail xác nhận" luôn trả cùng một màn hình.
- **Sau khi đổi/đặt lại mật khẩu:** xoá các phiên đăng nhập khác（Spring Session JDBC: `findByPrincipalName` → `deleteById`）.
- **Lỗi gặp phải:** Đặt tên biến model là `application` → Thymeleaf báo `Property 'name' cannot be found on null` vì `application` trùng tên đối tượng có sẵn → đổi thành `jobApplication`.
- **Câu trả lời phỏng vấn:** 「確認メールのリンクには推測できない乱数を入れ、DB にはハッシュだけを保存しています。DB の中身が漏れても、リンクを作り直すことはできません。」

### 56. Khoá đăng nhập & giới hạn AI
- **Ngày:** 2026-11-23
- **Khoá đăng nhập:** Sai 5 lần liên tiếp → khoá 15 phút（cột `failed_login_count`, `locked_until`）. Dùng `AuthenticationFailureHandler` để phân biệt: sai mật khẩu / chưa xác nhận email（`DisabledException`）/ đang bị khoá（`LockedException`）. Tài khoản demo không bị khoá（nếu không, 1 người có thể khoá demo của mọi người）.
- **Giới hạn AI 30 lần/ngày:** Đếm và kiểm tra trong **1 câu SQL**: `INSERT ... ON CONFLICT DO UPDATE SET count = count + 1 WHERE count < 30 RETURNING count` → không trả dòng nào = hết lượt. Bấm 2 lần cùng lúc cũng không vượt giới hạn（không có race condition）. Kết quả lưu sẵn thì không tính.
- **Bài học:** Kiểm tra rồi mới cập nhật bằng 2 câu SQL riêng thì có khe hở khi chạy đồng thời; gộp vào 1 câu thì DB đảm bảo.
- **Câu trả lời phỏng vấn:** 「無料の API キーの枠を守るため、1人1日の回数に上限を付けました。数える処理と上限の確認を1つの SQL にして、同時に押されても上限を超えないようにしています。」

### 57. CSP và script nội tuyến
- **Ngày:** 2026-11-23
- **Hiện tượng:** Bật `Content-Security-Policy: script-src 'self'` thì script đặt theme trong `<head>` bị chặn.
- **Cách giải quyết:** Tách ra file `/js/theme-init.js`（tải đồng bộ để không nháy）. `style=""` vẫn cho phép（`'unsafe-inline'` chỉ cho style）vì Bootstrap dùng nhiều. Thêm `Referrer-Policy` để token trong URL đặt lại mật khẩu không bị gửi sang trang khác.
- **Câu trả lời phỏng vấn:** 「CSP でページ内のスクリプトを禁止し、XSS があっても外部のスクリプトが動かないようにしました。」

### 58. Tài khoản demo ai cũng sửa được → reset mỗi sáng
- **Ngày:** 2026-11-23
- **Cách giải quyết:** Vercel Cron（gói Hobby: 1 lần/ngày, lệch trong vòng 1 giờ）gọi `GET /internal/cron/daily` kèm `Authorization: Bearer <CRON_SECRET>`; sai/thiếu → 404. Việc làm: reset dữ liệu demo（ngày tháng tính theo **hôm nay** nên lúc nào cũng có "phỏng vấn sắp tới", "việc quá hạn", "tuần vượt 28h"）, gửi mail nhắc hạn, xoá token hết hạn và tài khoản không xác nhận sau 7 ngày. So sánh secret bằng `MessageDigest.isEqual`（thời gian so sánh không lộ nội dung）.
- **Câu trả lời phỏng vấn:** 「デモ用アカウントは誰でも書き換えられるので、毎朝 Cron で元に戻しています。日付は今日を基準に作るので、いつ見ても機能が分かる画面になります。」

### 59. Giao diện: thông báo, hộp thoại xác nhận, điện thoại
- **Ngày:** 2026-11-23
- **Thay đổi:** Toast sau khi thêm/sửa/xoá（flash attribute chỉ mang **key** → dịch trong template）; thay `confirm()` của trình duyệt bằng `<dialog>`（mặc định focus vào "Huỷ"）; hiệu ứng chờ khi gọi AI（khoá nút, chống bấm 2 lần）; bảng thành dạng thẻ dưới 768px（`td[data-label]::before`）; màu trạng thái（4 nhóm）; màn hình trống có nút hành động; trang chi tiết ứng tuyển; tìm kiếm/lọc/sắp xếp bằng GET（URL giữ điều kiện）; xuất CSV（BOM cho Excel, chống CSV injection）.
- **Lỗi gặp phải:** `th:if` và `th:replace` trên cùng một thẻ → `th:replace` chạy trước nên `th:if` bị bỏ qua → bọc bằng `<th:block th:if>`. Menu trên điện thoại tràn ngang → thêm `min-width: 0` cho phần tử flex.
- **Câu trả lời phỏng vấn:** 「スマートフォンでは表をカード表示にし、削除の確認もブラウザの confirm ではなく、画面の言語とデザインに合わせたダイアログにしました。」

---

### 60. Nút đổi theme khó hiểu + header điện thoại bị 3 dòng
- **Ngày:** 2026-11-30
- **Hiện tượng:** Nút theme là 1 nút xoay vòng, icon hiển thị theme *tiếp theo* → người dùng tưởng icon "sai sáng/tối", không biết đang ở theme thứ 3 (matcha). Trên điện thoại (390px) nút ログアウト rơi xuống dòng thứ 3; ô cảnh báo trùng lịch ở trang シフト bị bóp hẹp; thông tin tài khoản demo bị ngắt giữa chữ.
- **Nguyên nhân:** 1 nút cho 3 trạng thái không cho thấy trạng thái hiện tại. `.alert-danger` dùng `display:flex` (cho icon "!") nên ô cảnh báo mềm cũng bị chia cột.
- **Cách giải quyết:** Đổi thành 3 nút rõ ràng (☀ / 🍵 / ☾), nút đang chọn được tô đậm, có `aria-pressed`. Nút đăng xuất chỉ hiện icon trên điện thoại (chữ vẫn còn cho trình đọc màn hình). `.jt-alert-soft { display:block }`, `text-nowrap` cho email/mật khẩu demo. Chụp tự động 30 màn hình × 3 theme × 2 kích thước (Playwright) để kiểm tra, không có tràn ngang.
- **Bài học:** Công tắc có hơn 2 trạng thái → dùng segmented control, không dùng nút xoay vòng. Kiểm tra giao diện bằng ảnh chụp tự động thay vì xem tay từng trang.
- **Câu trả lời phỏng vấn:** 「テーマ切り替えは最初1つのボタンで順番に変わる方式でしたが、今どのテーマかが分かりにくかったので、3つのボタンを並べて選択中を強調する形に変えました。全画面を3テーマ×PC・スマホで自動スクリーンショットして確認しています。」

---

### 61. Header chung cho trang đăng nhập → lỗi "Cannot create a session after the response has been committed"
- **Ngày:** 2026-11-30
- **Hiện tượng:** Trang đăng nhập/đăng ký dùng thanh chuyển ngôn ngữ/theme khác với trong app → gộp lại dùng chung header. Sau đó trang /login (chưa có session) bị lỗi 500 trong test.
- **Nguyên nhân:** Thymeleaf gửi HTML dần dần. Header to hơn → bộ đệm đầy, phần đầu trang đã gửi cho trình duyệt. Khi tới `<form>`, Spring Security mới cần tạo session để lưu token CSRF, nhưng response đã "commit" nên không thể gửi cookie session nữa.
- **Cách giải quyết:** `spring.thymeleaf.servlet.produce-partial-output-while-processing=false` → tạo xong cả trang rồi mới gửi.
- **Bài học:** Lỗi chỉ xuất hiện với người dùng *chưa có session* (khách mới) — nếu chỉ thử bằng tài khoản đã đăng nhập sẽ không thấy. Test tự động bắt được trước khi lên prod.
- **Câu trả lời phỏng vấn:** 「ヘッダーを共通化したら、未ログインのページで CSRF トークン用のセッションが作れないエラーが出ました。Thymeleaf がページを少しずつ送るため、フォームに着く前にレスポンスが確定していたのが原因で、ページ全体を作ってから送る設定に変えました。自動テストで本番前に気づけました。」

---

### 62. Kiểm tra nhập liệu bất thường (fuzz test) → 10 lỗi, trong đó 5 lỗi 500
- **Ngày:** 2026-11-30
- **Cách làm:** Script Playwright gửi thẳng 91 request "xấu" lên server (bỏ qua `required`/`maxlength` của trình duyệt): rỗng, quá dài, ngày vô lý, số tràn int, ký tự NUL, XSS, emoji, ID của người khác (IDOR), file quá lớn/sai loại. Thêm dữ liệu dài tối đa rồi chụp màn hình để xem vỡ layout.
- **Lỗi tìm thấy và cách sửa:**
  | Lỗi | Nguyên nhân | Cách sửa |
  |---|---|---|
  | Ký tự NUL (`\u0000`) → 500 | PostgreSQL không lưu được NUL | `NulCharFilter` xoá NUL ở mọi input (cả form đăng nhập) |
  | Mật khẩu tiếng Nhật 30 chữ → 500 | BCrypt chỉ nhận tối đa **72 byte** (「あ」= 3 byte) | `@MaxBytes(72)` → báo lỗi dưới ô nhập |
  | `items[999999]` → 500 | Vượt giới hạn tự mở rộng list của Spring (256) | `BadRequestAdvice` trả 400 |
  | Mọi lỗi 400/500 hiện trang Whitelabel tiếng Anh | Trang lỗi đặt ở `error/error.html`, nhưng Spring Boot tìm `error.html` | Chuyển file, tách lời nhắn 4xx/5xx |
  | Memo/求人票 không giới hạn (đã lưu được 200.000 ký tự) | Thiếu `@Size` cho cột TEXT | memo 2000, 求人票 20000 (= giới hạn gửi AI) |
  | Năm 0001, vòng phỏng vấn 2.147.483.647, ca làm 72 giờ | Không kiểm tra khoảng giá trị | `@DateRange` (2000–2100), `@Max(20)`, ca ≤ 24 giờ |
  | Chuỗi dài không dấu cách → trang tràn ngang tới 898.205px | Trình duyệt không tự ngắt từ dài | `overflow-wrap:anywhere`, memo trong bảng 3 dòng, URL 1 dòng "…" |
  | File 7MB → trang trắng | Lỗi xảy ra ở Tomcat trước controller | Chặn bằng JS khi chọn file |
- **Đã an toàn từ trước:** IDOR (sửa/xoá/xem dữ liệu người khác → 404), XSS (Thymeleaf escape), SQL injection (JPA tham số hoá), CSRF.
- **Thêm cho người dùng:** `maxlength`/`min`/`max` trên form, bộ đếm ký tự「123 / 2000」(đỏ khi ≥90%).
- **Bài học:** Kiểm tra ở trình duyệt chỉ để tiện cho người dùng; server phải tự kiểm tra lại mọi thứ. Giới hạn của DB và thư viện (TEXT, BCrypt 72 byte, NUL) cần được phản ánh vào validation.
- **Câu trả lời phỏng vấn:** 「ブラウザのチェックを通さずにリクエストを直接送る自動テストで、91パターンのおかしな入力を試しました。NUL文字や全角の長いパスワード（BCryptは72バイトまで）で500エラーになる箇所が見つかったので、入力の入り口で弾くようにして、テストも追加しました。」

---

### 63. Thêm bảng mới khi app dùng `ddl-auto=validate` → nguy cơ cả app không khởi động
- **Ngày:** 2026-12-03
- **Tình huống:** Làm chức năng đổi email cần lưu email mới + token. Cách "bình thường" là thêm cột/entity JPA.
- **Vấn đề:** `spring.jpa.hibernate.ddl-auto=validate` kiểm tra bảng khi khởi động. Nếu code mới lên Vercel trước khi chạy SQL trên Supabase prod → Hibernate báo thiếu cột/bảng → **toàn bộ app không chạy**, không chỉ chức năng mới.
- **Cách giải quyết:** Bảng riêng `email_changes`, đọc/ghi bằng `JdbcTemplate` (không phải entity) → validate bỏ qua. Chưa chạy `05_email_change.sql` thì chỉ chức năng đổi email báo "現在ご利用いただけません" (bắt `DataAccessException`), các chức năng khác vẫn dùng được.
- **Thiết kế bảo mật:** xác nhận bằng mật khẩu hiện tại → link gửi tới **email mới** (chứng minh nhận được mail ở đó) → gửi thông báo tới **email cũ** (phát hiện bị chiếm tài khoản) → đổi xong thì đăng xuất mọi thiết bị (tên đăng nhập = email đã đổi). Kiểm tra lại "email đã bị người khác đăng ký chưa" lúc bấm link (có thể có người đăng ký trong 24 giờ chờ).
- **Lỗi gặp khi test:** Trong test `@Transactional`, JPA vẫn giữ object User cũ trong bộ nhớ dù DB đã đổi bằng JDBC → kiểm tra bằng SQL trực tiếp.
- **Bài học:** Khi thay đổi DB trên hệ thống đang chạy, phải nghĩ tới **thứ tự deploy** (code trước hay SQL trước) và thiết kế sao cho thứ tự nào cũng không làm sập app.
- **Câu trả lời phỏng vấn:** 「メールアドレスの変更では、新しいアドレスに届いたリンクを開いたときだけ変更し、前のアドレスにもお知らせを送ります。DBの表を追加しましたが、本番のDBに表を作る前にデプロイしてもアプリ全体が止まらないように、この表だけJDBCで扱うようにしました。」

---

### 64. Thêm kiểm tra nhưng quên chỗ hiện câu báo lỗi → ô đỏ mà không biết sai gì
- **Ngày:** 2026-12-03
- **Phát hiện khi:** Thử dùng app cho 5 buổi 説明会 như người dùng thật, rồi gửi dữ liệu sai lên prod. Ô 応募日 với năm 0001 bị viền đỏ nhưng **không có câu báo lỗi**.
- **Nguyên nhân:** Ở mục 62, mình thêm `@DateRange` / `@Size` cho 7 ô (応募日, メモ, 面接メモ, ô ngày/memo/求人票 trong 取り込み) nhưng template chưa có `th:errors` cho các ô đó. Test cũ chỉ kiểm tra "có lỗi trong model", không kiểm tra "lỗi có hiện ra màn hình".
- **Cách giải quyết:** Thêm `th:errors`. Viết `TemplateErrorsTest` quét mọi template: ô nào có `th:field` mà thiếu `th:errors` thì test đỏ. Lần đầu test bỏ sót trang 取り込み vì tên ô `items[__${stat.index}__].memo` có `{}` lồng nhau → sửa biểu thức chính quy, rồi kiểm tra lại với bản cũ: bắt đủ 7 chỗ.
- **Bài học:** Test phải kiểm tra điều người dùng thấy, không chỉ trạng thái bên trong. Khi viết test để bắt lỗi, chạy thử test đó với code **có lỗi** để chắc nó thực sự đỏ.
- **Câu trả lời phỏng vấn:** 「入力チェックを追加したとき、エラー文を表示する部分を書き忘れて、赤い枠だけが出る画面がありました。同じミスを防ぐために、すべての入力欄にエラー表示があるかを調べるテストを作り、修正前のコードで失敗することも確認しました。」

---

### 65. Thymeleaf 3.1：`th:href` の中で `@bean` を呼ぶと、画面を開いたときに 500
- **Ngày:** 2026-12-07
- **Tình huống:** Nút "Thêm vào Google Calendar" viết `th:href="${@calendarLinks.task(t)}"`. Build và unit test đều qua, nhưng mở trang タスク thì lỗi: *Instantiation of new objects and access to static classes or parameters is forbidden in this context*.
- **Nguyên nhân:** Thymeleaf 3.1 chạy biểu thức trong một số thuộc tính (link, sự kiện…) ở **chế độ hạn chế** để chống tấn công chèn biểu thức → không cho tham chiếu bean `@...`. Lỗi chỉ xuất hiện khi render, nên test service không thấy.
- **Cách giải quyết:** Controller đưa đối tượng vào model (`model.addAttribute("calendarLinks", …)`) → template dùng `${calendarLinks.task(t)}`.
- **Phòng lỗi tái diễn:** `PagesRenderWebTest` mở **mọi trang × 3 ngôn ngữ** bằng MockMvc và yêu cầu 200. Đã thử với template có lỗi → test đỏ.
- **Câu trả lời phỏng vấn:** 「Thymeleaf 3.1 の制限で、リンクの中から Bean を呼ぶと画面を開いたときにエラーになりました。コンパイルや単体テストでは見つからないので、全画面を3言語で開くテストを追加し、同じ種類のミスを自動で見つけられるようにしました。」

---

### 67. Chuẩn bị 展示会: nhiều người dùng chung 1 tài khoản demo
- **Ngày:** 2026-12-10
- **Rủi ro tìm thấy khi diễn tập:** Khách thử trên điện thoại bằng tài khoản demo có thể xoá/sửa dữ liệu → người thuyết trình mất dữ liệu mẫu giữa buổi (dữ liệu chỉ tự làm mới lúc 6 giờ sáng). Hạn mức AI 30 lượt/ngày cũng dùng chung.
- **Cách giải quyết:** Nút「デモのデータを元に戻す」ở trang 設定, chỉ hiện với tài khoản demo. Không xoá số lượt AI đã dùng (nếu xoá, bấm nút là dùng AI vô hạn). Giới hạn 1 lần/phút cho mọi người (`AtomicReference<Instant>` + `compareAndSet` để 2 người bấm cùng lúc chỉ 1 lần chạy). ID của user demo không đổi → người đang đăng nhập không bị đá ra.
- **Hạn mức AI:** kết quả AI được cache theo nội dung → chạy lại cùng 求人票 không tốn lượt. Buổi sáng chạy thử 1 lượt các chức năng AI → lúc trình bày hiện ngay và không tốn thêm lượt.
- **Lỗi test:** test của nút ban đầu so sánh với "số công ty hiện tại", nhưng lúc diễn tập mình đã nhập thêm 5 công ty vào demo → test sai. Sửa: test tự gọi `reset()` để về trạng thái chuẩn trước khi đo.
- **Câu trả lời phỏng vấn:** 「展示会では多くの人が同じお試し用アカウントを使うので、データを消されても画面から元に戻せるボタンを作りました。AIの利用回数は戻さないようにして、上限を超えて使われないようにし、同時に押されても1回だけ動くようにしています。」

---

### 68. Đổi hướng sản phẩm: app "làm xong nhưng không ai cần"
- **Ngày:** 2026-12-10
- **Hiện tượng:** App đủ chức năng (CRUD công ty/đơn/phỏng vấn/task, AI, シフト) nhưng khi bạn cùng lớp hỏi thì không cho thấy được "app này giúp gì". Nhiều bạn người Nhật đã có 内定 → chức năng quản lý lịch không có ý nghĩa với họ. Bản thân cũng nhập tay quá nhiều nên không muốn dùng.
- **Nguyên nhân:** Bắt đầu từ "chức năng" (quản lý) chứ không phải từ "khó khăn thật" của người dùng. Khó khăn thật của du học sinh: đọc mail công ty toàn 敬語, không biết phải làm gì, không biết trả lời thế nào.
- **Cách giải quyết:** Xoá hẳn chức năng シフト (kể cả phần logic trùng lịch tự viết — chấp nhận bỏ vì không còn phục vụ mục tiêu). Đặt luồng mới làm trung tâm: **dán mail → AI giải thích (やさしい日本語 + tiếng mẹ đẻ) → 1 click lưu lịch → AI viết mail trả lời đúng 敬語**, cộng trang 敬語チェック. Trang chủ = ô dán mail + 「次にやること」. Dữ liệu quản lý bây giờ "tự sinh ra" từ mail, không phải nhập tay.
- **Bài học:** Tính năng nhiều không phải là giá trị. Cần 1 câu chuyện 10 giây: 「メールを貼るだけ」.
- **Câu trả lời phỏng vấn:** 「最初は管理アプリとして作りましたが、入力が面倒で自分でも使わなくなりました。留学生が本当に困っているのは、企業からの敬語のメールを読むことと返信することだと気づき、メールを貼るだけで説明・登録・返信まで進む形に作り直しました。使わない機能（シフト管理）は思い切って削除しました。」

---

### 69. AI trả JSON "lệch kiểu" làm hỏng cả kết quả
- **Ngày:** 2026-12-10
- **Hiện tượng:** Test với câu trả lời AI có `"reply":"yes"` → Jackson báo lỗi cho cả JSON → người dùng thấy "AI lỗi" dù 95% nội dung đúng.
- **Nguyên nhân:** Khai báo `Boolean reply`, `Integer round`, `List<String> todo` quá chặt. AI hay trả `"true"`, `"2"`, hoặc 1 chuỗi thay vì mảng.
- **Cách giải quyết:** Nhận `Object` rồi tự chuyển (`isTrue`, `toInt`), bật `ACCEPT_SINGLE_VALUE_AS_ARRAY`. Giá trị lạ thì bỏ từng mục (ngày không đọc được, năm ngoài 2000–2100, giờ 25:00, vòng 99, loại không biết) thay vì bỏ cả kết quả. Unit test cho từng kiểu "lệch".
- **Câu trả lời phỏng vấn:** 「AIの答えは形が少しずつ違うので、厳しすぎる型にすると全体が読めなくなります。1つずつ読んで、おかしな項目だけ捨てるようにし、そのパターンをテストにしました。」

---

### 70. Đọc mail xong bấm F5 là tốn thêm 1 lượt AI / lưu 2 lần bị trùng
- **Ngày:** 2026-12-10
- **Cách giải quyết:**
  - Kết quả đọc mail để trong session rồi **redirect** sang `/inbox/result` (PRG) → F5 chỉ hiển thị lại, không gọi AI. Session lưu trong DB (Spring Session JDBC) nên record kết quả phải `Serializable`.
  - Lưu: công ty/đơn dùng lại nếu trùng tên, phỏng vấn cùng vòng thì **cập nhật giờ** (mail đổi lịch), task trùng tên + ngày thì bỏ qua. Trạng thái tuyển **không lùi** (dán mail cũ không làm 二次面接 quay về 一次面接); kết quả 内定/不合格/辞退 thì luôn cập nhật. `InboxWebTest` bấm lưu 2 lần và kiểm tra số dòng trong DB.
- **Câu trả lời phỏng vấn:** 「同じボタンを2回押しても、古いメールを貼っても、データが壊れないようにしました。選考の状況は前に戻さないルールにして、テストで確かめています。」

---

### 71. 展示会: nhiều người bấm cùng 1 mail mẫu → hết 30 lượt AI/ngày
- **Ngày:** 2026-12-10
- **Hiện tượng:** Khi test E2E nhiều lần, tài khoản demo hết hạn mức 30 lượt/ngày → trang báo lỗi. Ở 展示会 khách sẽ bấm cùng 4 mail mẫu liên tục → hết lượt trong vài phút.
- **Nguyên nhân:** Cache cũ (`ai_results`) gắn với 1 đơn ứng tuyển; chức năng đọc mail/trả lời/敬語 không có đơn nên không cache.
- **Cách giải quyết:** `AiMemo`: nhớ kết quả trong bộ nhớ theo **SHA-256 của prompt** (prompt có ngày hôm nay và ngôn ngữ UI nên qua ngày là tạo lại), tối đa 300 mục (LRU bằng `LinkedHashMap` accessOrder), chỉ nhớ kết quả **đọc được**. Trúng cache thì không gọi AI và không trừ lượt. Một lượt E2E 2 màn hình × (2 mail + trả lời + 敬語) chỉ tốn 5 lượt.
- **Câu trả lời phỏng vấn:** 「展示会では多くの人が同じ例のメールを試すので、同じ指示文の結果をメモリに覚えて、AIの回数を使わないようにしました。壊れた答えは覚えないこと、古いものから消えることをテストしています。」

---

### 72. CSS/JS bị tải lại mỗi lần chuyển trang
- **Ngày:** 2026-12-10
- **Hiện tượng:** Đo header: `/css/jobtrack.css` trả `Cache-Control: no-cache, no-store` → mỗi trang trình duyệt tải lại ~52KB CSS/JS. HTML cũng chưa nén.
- **Nguyên nhân:** Spring Security mặc định gắn "no-store" cho **mọi** response (kể cả file tĩnh) để trang có dữ liệu cá nhân không bị lưu.
- **Cách giải quyết:** `WebConfig`: CSS/JS có **hash nội dung trong URL** (`/css/jobtrack-048d….css`, Thymeleaf tự đổi link) + cache 1 năm `immutable` → sửa CSS là URL đổi, không bao giờ dùng bản cũ. Icon cache 7 ngày. HTML và `sw.js` vẫn không cache. Bật gzip (`server.compression`): trang login 3KB thay vì ~25KB. Test `SecurityLimitsWebTest.cacheHeaders` kiểm tra header.
- **Đã đo thêm:** số câu SQL mỗi trang 0–8, không có N+1 → không cần sửa query.
- **Câu trả lời phỏng vấn:** 「ヘッダーを確認したら、Spring Security の初期設定で CSS まで毎回ダウンロードされていました。ファイルの中身のハッシュを URL に付けて長くキャッシュし、HTML は今まで通り保存しないようにしました。」

---

### 73. Chống lạm dụng: gửi mail hàng loạt, dò mật khẩu nhiều tài khoản, đốt hạn mức AI
- **Ngày:** 2026-12-10
- **Rủi ro:** (1) gửi `/password/forgot` / `/register` liên tục → hết hạn mức gửi mail miễn phí; (2) thử 4 mật khẩu trên rất nhiều tài khoản (khoá theo tài khoản không chặn được); (3) tạo nhiều tài khoản để dùng hết hạn mức Groq miễn phí.
- **Cách giải quyết:** `RateLimitFilter` đếm theo IP (chỉ POST): đăng nhập 40 lần/5 phút (để rộng vì 展示会 nhiều người cùng Wi-Fi), đăng ký/quên mật khẩu/gửi lại 10 lần/15 phút → 429 + trang lỗi 3 ngôn ngữ. Bộ nhớ có giới hạn 20.000 IP. Thêm giới hạn AI **toàn hệ thống** 600 lượt/ngày (`AI_GLOBAL_DAILY_LIMIT`). Bootstrap từ CDN có `integrity` (SRI): file trên CDN bị sửa thì trình duyệt không chạy.
- **Bug khi viết test:** filter dùng `getServletPath()` → trong MockMvc luôn rỗng nên test không bắt được. Đổi sang `getRequestURI()` bỏ context path.
- **Câu trả lời phỏng vấn:** 「アカウントごとのロックだけでは、たくさんのアカウントを試す攻撃やメールの大量送信を防げないので、IP ごとの回数制限と、AI の全体の上限を追加しました。展示会で同じ Wi-Fi から多くの人がログインすることも考えて、数を決めました。」

---

### 74. Thông báo "Đã lưu" bị thẻ bên dưới che mất một nửa
- **Ngày:** 2026-12-10
- **Hiện tượng:** Khi tự chụp màn hình kịch bản 展示会, toast (`position: fixed; z-index: 1080`) ở góc phải bị thẻ「予定に登録する」đè lên.
- **Nguyên nhân:** Toast nằm trong `<header>`, mà header có `view-transition-name` (hiệu ứng chuyển trang) → header thành một **stacking context** riêng. z-index 1080 chỉ có nghĩa bên trong header; header đứng cùng tầng với nội dung nên phần `main` vẽ sau đè lên.
- **Cách giải quyết:** `.jt-header { position: relative; z-index: 1030; }`. Thêm kiểm tra E2E: `document.elementFromPoint` ở giữa toast phải trả về chính toast (chờ hiệu ứng chuyển trang xong rồi mới đo — lần đầu đo ngay nên test báo sai).
- **Cùng lúc sửa:** trên điện thoại, ô tick của từng dòng không có chữ → thêm nhãn「登録する」; "何次・形式" chỉ hiện khi loại là 面接.
- **Câu trả lời phỏng vấn:** 「自分で画面を撮って確認したら、通知がカードに隠れていました。原因は、ページ切り替えのアニメーション用の設定で重なり順のグループが分かれていたことでした。z-index の数字だけでは直らない理由を調べて直し、同じミスを自動テストで見つけられるようにしました。」

---

### 75. Mail thật đầu tiên không phải "mail tuyển dụng": thông báo 送信専用 của キャリアマップ
- **Ngày:** 2026-12-11
- **Hiện tượng:** Thử bằng mail thật (「新着メッセージのお知らせ」 từ info@careermap.jp). Bản cũ sẽ: (1) lưu 「ECCコンピュータ専門学校」 thành *công ty*, (2) vẫn gợi ý viết mail trả lời dù mail ghi「このメールは送信専用です」.
- **Nguyên nhân:** Lúc thiết kế chỉ nghĩ tới mail từ công ty (説明会・面接・結果). Mail thật của du học sinh còn rất nhiều thông báo từ trang tuyển dụng và trường.
- **Cách giải quyết:** Thêm loại `NOTICE` (thông báo từ trang tuyển dụng/trường) và cờ `noReply` (送信専用). Prompt: `company` chỉ là công ty tuyển dụng, không phải trang/trường. Màn hình: mail 送信専用 thì hiện cảnh báo, **không có form trả lời** và server cũng không gọi AI dù có ai gửi thẳng request; mail thông báo thì thu gọn phần lưu ("thường không cần lưu"). Đổi record trong session vẫn an toàn vì record của Java không kiểm tra `serialVersionUID`.
- **Câu trả lời phỏng vấn:** 「実際に届いたメールで試すと、学校からの通知メールを企業として登録しそうになり、送信専用なのに返信を作ろうとしていました。想定していなかった種類のメールに対応し、返信してはいけないメールでは画面にもサーバーにも返信の機能を出さないようにしました。」

---

### 76. Rút gọn: từ 8 tab còn 4 — chỉ giữ chức năng thực sự cần
- **Ngày:** 2026-12-11
- **Vấn đề:** App có quá nhiều chức năng (企業・応募 CRUD, 4 nút AI cho 求人票, 取り込み, mail nhắc, onboarding…). Người xem không biết app để làm gì; bản thân cũng khó giải thích hết code khi phỏng vấn.
- **Quyết định:** Giữ đúng luồng chính **Đọc mail → Lưu lịch → Trả lời 敬語**, cộng 敬語チェック và 1 trang **Lịch** (gộp phỏng vấn + hạn chót). Giữ thêm: Google Calendar / .ics, CSV (giờ xuất lịch), PWA. **Xoá hẳn code** (vẫn còn trong lịch sử git): Công ty, Ứng tuyển, Nhập tài liệu, AI giải thích tin tuyển dụng / tìm hạn / câu hỏi PV + chấm câu trả lời / câu hỏi ngược, mail nhắc mỗi sáng, onboarding. Java: 123 → 93 file; message: 720 → ~540 key; CSS: 40KB → 32KB.
- **Cách làm an toàn:** Xoá rồi để trình biên dịch chỉ ra chỗ còn tham chiếu; bảng trong DB giữ nguyên (`ddl-auto=validate` không lỗi khi DB thừa bảng) nên **không cần chạy SQL**. Đường dẫn cũ `/interviews`, `/tasks` chuyển sang `/schedule`. Test `PagesRenderWebTest` được nâng cấp: ngoài kiểm tra 200, còn bắt chữ `??key??` (message đã xoá nhưng màn hình vẫn dùng) trên mọi trang × 3 ngôn ngữ.
- **Lỗi gặp khi làm:** (1) `th:each` + `th:replace` trên cùng 1 thẻ → `th:replace` chạy trước nên biến vòng lặp chưa có → bọc bằng `<th:block th:each>`. (2) Để fragment "1 dòng lịch" ở cuối file trang → khi mở trang, Thymeleaf cũng xử lý luôn fragment đó → lỗi; tách ra `fragments/schedule.html`.
- **Câu trả lời phỏng vấn:** 「機能が多すぎて、見た人に何のアプリか伝わりませんでした。留学生が一番困っている『企業メールを読んで、予定に入れて、敬語で返す』に絞り、使わない機能はコードごと削除しました。削除しても壊れていないことを、全画面を3言語で開くテストで確認しています。」

---

### 77. File 説明会 thật của trường: 9 công ty trong 1 file — và chức năng vừa xoá lại là cái cần
- **Ngày:** 2026-12-11
- **Hiện tượng:** Thử bằng file thật「12月～1月の学内企業説明会のお知らせ」(.docx). "Đọc mail" chỉ nhận 1 công ty/mail → gộp sai. Chức năng hợp nhất (「資料の取り込み」) vừa bị xoá khi rút gọn.
- **Cách giải quyết:** Không thêm tab: "Đọc mail" nhận thêm loại `SESSION_LIST`. AI **chỉ trích dữ liệu** (công ty, tháng/ngày, giờ, hình thức, N1/N2, 4年制のみ, điều kiện khác, mail đăng ký, quy tắc hạn "1週間前15:30"). Những thứ cần chính xác thì **code Java tính**: năm (cửa sổ 60 ngày trước–305 ngày sau, nên 12/7 là năm nay đã qua, 1/15 là năm sau), hạn đăng ký, đủ/không đủ điều kiện so với thông tin trong Cài đặt (`SessionCheck`: PAST → CLOSED → NG → UNKNOWN → CHECK → OK). Mail đăng ký gửi キャリアセンター tạo bằng template (không AI): đúng mẫu 学籍番号＋クラス＋名前＋企業名 + 受講場所, có nút `mailto:`.
- **Kết quả với file thật:** 2 buổi đã qua, KDDIアイレット quá hạn (hạn 12/8), センコー・イントラマート cần N1 → ❌, còn 4 buổi đăng ký được — khớp với lúc tự đọc bằng tay.
- **Thêm cột DB an toàn:** 4 cột mới (`07_student_profile.sql`) đọc/ghi bằng JDBC, không đưa vào entity → deploy trước khi chạy SQL vẫn khởi động được.
- **Bug nghiêm trọng tìm được khi test "chưa chạy SQL":** kiểm tra cột bằng `SELECT jlpt ...` lỗi **bên trong transaction** reset demo → PostgreSQL huỷ cả transaction (`25P02 current transaction is aborted`) → cron 500. Sửa: kiểm tra qua `information_schema.columns` (không ném lỗi); khi chưa có cột thì 5 phút kiểm tra lại (chạy SQL xong không cần khởi động lại).
- **Fuzz bắt được:** số thứ tự -1/99 không bị chặn vì thiếu `@Valid` trên `List<Pick>` (ràng buộc của phần tử con không chạy).
- **Câu trả lời phỏng vấn:** 「学校から届いた実際の説明会の案内で試すと、1通に9社あり、作りが合っていませんでした。AIには文章から情報を取り出すことだけをさせ、年・締切・応募できるかの判定はコードで計算するようにしました。AIは毎回同じ答えを返すとは限らないので、間違えると困る部分はテストできるコードにしています。」

---

### 78. Tối ưu vòng 2: thời gian chờ AI
- **Ngày:** 2026-12-11
- **Phân tích:** Sau khi đã cache CSS/JS và gzip, chỗ người dùng chờ lâu nhất là lúc AI đọc mail. `openai/gpt-oss-120b` là model "suy nghĩ trước khi trả lời"; Groq cho chỉnh `reasoning_effort` (low/medium/high, mặc định medium).
- **Cách làm:** Gửi `reasoning_effort=low` (đặt được bằng `GROQ_REASONING_EFFORT`). Việc của AI chỉ là trích thông tin; năm, hạn, điều kiện đã chuyển sang code Java nên không cần AI suy nghĩ nhiều. **Phòng rủi ro**: nếu Groq trả 400 cho tham số này thì tự gửi lại không kèm và ghi nhớ (`AtomicBoolean`) → AI không bao giờ hỏng vì thay đổi này. Test bằng server HTTP giả (`com.sun.net.httpserver.HttpServer`) trong JUnit.
- **Thêm:** Spring Session mặc định chạy câu SQL xoá session hết hạn mỗi phút → đổi thành 10 phút. Đã kiểm tra: mọi khoá ngoại đều có index, nên không cần thêm index.
- **Câu trả lời phỏng vấn:** 「待ち時間が一番長いのは AI でした。AI にさせる仕事を『文章から取り出すだけ』に減らしたので、考える量を low にして速くしました。もし API がその設定を受け付けなくても、自動で設定なしで送り直すので、AI が使えなくなることはありません。」

### 79. Tối ưu vòng 3: khởi động lạnh (cold start) và CDN
- **Ngày:** 2026-12-11
- **Hiện tượng:** Lần đầu mở web sau một lúc không ai dùng, trang đầu tiên mất tới ~18 giây (đo bằng Performance API). Các lần sau chỉ ~0.1–0.4 giây.
- **Nguyên nhân:** Vercel tắt container khi rảnh → lần sau phải khởi động lại JVM + Spring (đọc hàng chục nghìn class). Ngoài ra Bootstrap tải từ cdn.jsdelivr.net: lần đầu phải nối thêm một máy chủ khác (~225ms, chặn hiển thị).
- **Cách giải quyết:**
  - **CDS (Class Data Sharing)** trong Dockerfile: lúc build chạy thử Spring tới bước khởi tạo xong rồi thoát (`-Dspring.context.exit=onRefresh`), lưu các class đã đọc vào `app.jsa`; lúc chạy thật dùng `-XX:SharedArchiveFile`. Build không có DB nên chạy thử với URL giả + `ddl-auto=none` + chỉ định dialect. Nếu chạy thử lỗi thì build vẫn tiếp tục, JVM khởi động bình thường (đã kiểm tra: thiếu file `.jsa` không gây lỗi). Đo local: **5.6s → 3.3s (−40%)**.
  - Bootstrap 5.3.9 đặt trong app (`/css/bootstrap.min.css`, cùng nội dung với file CDN — hash SRI trùng): URL có hash, cache 1 năm, gzip 30KB. Bỏ jsdelivr khỏi CSP (`script-src 'self'`).
  - Bỏ font weight 600 không dùng (Shippori Mincho, Noto Serif).
- **Bài học:** Đo trước khi sửa: lazy-init chỉ nhanh ~1s và đẩy thời gian sang request đầu → không dùng. CDS không dùng được với classpath dạng thư mục hay fat jar → phải `jarmode=tools extract`.
- **Câu trả lời phỏng vấn:** 「無料のサーバーは使わないと止まるので、最初のアクセスが遅いのが課題でした。Java の CDS という仕組みで、起動時に読むクラスをビルド時に準備しておき、起動を約 40% 短くしました。また Bootstrap を自分のサーバーから配信して、外部への接続を 1 つ減らしました。」

### 80. Tự tấn công app (pentest) và AI dự phòng khi hết lượt
- **Ngày:** 2026-12-11
- **Việc làm:** Viết `scripts/pentest.py` (74 mục) tấn công app chạy local: truy cập không đăng nhập, xem/sửa/xoá dữ liệu người khác bằng cách đổi ID (IDOR), tạo lịch gắn vào `applicationId` của người khác, CSRF (thiếu token, token giả, token của session khác), XSS lưu trong DB, CSV injection (`=HYPERLINK(...)`), chèn dòng vào file `.ics`, path traversal, `/actuator`, open redirect, đoán mật khẩu liên tục, dò xem email có tồn tại không (login / quên mật khẩu), chiếm tài khoản demo, gửi dữ liệu 5MB, đăng ký với email chứa xuống dòng (header injection).
- **Kết quả:** 74/74 chặn được. Khi chạy, chính bài test đoán mật khẩu đã khoá tài khoản test 15 phút và chặn IP (429) → các bài test sau bị lỗi; đó là bằng chứng cơ chế bảo vệ hoạt động. `X-Forwarded-For` giả không qua được vì Vercel ghi đè header này.
- **AI dự phòng:** Groq free plan giới hạn **theo từng mô hình** (theo tin ngày 1/12, từ 14/12/2026 còn 10 lần/phút, 100 lần/ngày — chưa thấy trên trang chính thức). Khi mô hình chính trả 429, app tự gửi lại bằng mô hình dự phòng (`GROQ_FALLBACK_MODELS`, mặc định `openai/gpt-oss-20b`), và tạm bỏ qua mô hình bị giới hạn trong thời gian `Retry-After`. Test bằng server giả trong JUnit.
- **Dọn code:** xoá các hàm không còn ai gọi (sau khi bỏ màn hình chi tiết ứng tuyển).
- **Thư viện:** Spring Boot 4.1.3 là bản vá mới nhất của 4.1. 4.2.0 đã ra nhưng là bản minor → để sau triển lãm, vì không build thử được ở môi trường này.
- **Câu trả lời phỏng vấn:** 「自分でアプリを攻撃するスクリプトを作り、他人のデータを見る・CSRF・XSS など 74 項目を確認しました。テストの途中で総当たり対策が働いてアカウントがロックされたのも、守りが動いている証拠でした。また、無料の AI には回数の上限があるので、上限に当たったら別のモデルに自動で切り替えるようにしました。」

### 81. Chạy thử bằng mail công ty thật (AI thật trên prod)
- **Ngày:** 2026-12-12
- **Việc làm:** Lấy thông tin tuyển dụng công khai của 4 công ty (ARアドバンストテクノロジ, 日本電子計算, SOLIZE PARTNERS, HENNGE) trên リクナビ / 外資就活, viết thành mail, cho AI thật (Groq) trên prod đọc. Mỗi mail khoảng 2 giây.
- **Phát hiện:**
  1. AI hiểu đúng loại mail, tên công ty, ngày giờ, địa điểm; buổi đã qua được code đánh dấu 「終了」 đúng.
  2. 日本電子計算: AI biết phải trả lời trước 12/16 nhưng **không đưa hạn trả lời vào lịch**.
  3. SOLIZE: **bỏ sót 応募締切 12/31** (không vào lịch, không có trong tóm tắt).
  4. ARI: mail cho chọn 1 trong 2 ngày → app không lưu (đúng thiết kế), nhưng **không cho người dùng thấy 2 ngày đó** trong 「すること」.
  5. HENNGE: cả 3 buổi đã qua, nhưng tóm tắt của AI vẫn viết 「申し込んでください」.
  6. Từ katakana (マイページ) được gắn furigana hiragana — thừa.
  7. Chạy lại lần 2, AI đọc HENNGE thành mail thường và trả ngày **năm 2026 (đã qua)** thay vì 2027, rồi app tick sẵn để lưu. Cùng một mail mà mỗi lần AI trả khác nhau.
- **Cách sửa:** (2) code tự thêm 「返信の締切」 nếu AI quên (không thêm trùng); (3)(4) sửa prompt:締切 phải vào events, 候補日 phải ghi cả ngày giờ vào todo, tóm tắt phải nhắc 締切; (5) code hiện thông báo khi tất cả buổi đã qua / hết hạn; (6) code bỏ furigana cho từ chỉ có katakana/chữ Latin; (7) ngày đã qua thì code bỏ tick sẵn, gắn nhãn 「過ぎた日」 và hiện cảnh báo. Lần 3 AI lại trả **năm 2027** cho cùng mail → nếu trong mail không ghi năm đó, code tự quyết định năm bằng cùng quy tắc với danh sách buổi giới thiệu (60 ngày trước 〜 305 ngày sau). Thêm 4 test (104 test).
- **Bài học:** Phần nào "phải đúng" (lịch, hạn) thì không tin hoàn toàn vào AI — code kiểm tra lại. Test bằng dữ liệu thật tìm được lỗi mà mail mẫu tự viết không thấy.
- **Câu trả lời phỏng vấn:** 「実際の企業の募集情報でテストしたところ、AI が返信の締切を予定に入れないことがありました。大事な締切はプログラムでも確認して、足りなければ自動で追加するようにしました。」

---

<!-- Thêm mục mới theo mẫu:
### N. Tiêu đề
- **Ngày:**
- **Hiện tượng:**
- **Nguyên nhân:**
- **Cách giải quyết:**
- **Bài học:**
- **Câu trả lời phỏng vấn:**
-->
