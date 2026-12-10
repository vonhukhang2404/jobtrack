# =====================================================================
# JobTrack - Dockerfile（Vercel の Container Runtime 用）
#   ① build : Maven で jar を作る（テストは DB が必要なので、ここでは実行しない）
#   ② run   : JRE だけの小さいイメージで jar を実行する
#            起動を速くするため CDS（クラスデータ共有）アーカイブを作っておく
#            （ローカル計測: 起動 5.6秒 → 3.3秒。docs/difficulties.md #79）
# =====================================================================

# ---------- ① build ----------
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
# 依存関係だけ先にダウンロード（pom.xml が変わらなければキャッシュが使われ、ビルドが速くなる）
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src ./src
RUN mvn -B -q -DskipTests package
# fat jar を「app.jar ＋ lib/」に展開する（CDS は jar の中の jar を扱えないため）
RUN cp target/*.jar app.jar && java -Djarmode=tools -jar app.jar extract --destination /app/extracted

# ---------- ② run ----------
FROM eclipse-temurin:21-jre
WORKDIR /app

# 日本時間（LocalDateTime.now() や「今日」の判定を日本時間にする。サーバーは通常 UTC）
ENV TZ=Asia/Tokyo
# Vercel のプロジェクト設定でも PORT=8080 を指定する
ENV PORT=8080
# コンテナのメモリに合わせてヒープを決める・起動を少しでも速くする
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:TieredStopAtLevel=1 -Duser.timezone=Asia/Tokyo"

COPY --from=build /app/extracted/ ./

# CDS の「練習起動」: Spring の初期化まで進めて終了し、読み込んだクラスを app.jsa に保存する。
#   ビルド時は DB に接続できないので、接続しない設定で起動する（ダミーの URL・検証なし）。
#   失敗してもビルドは止めない（app.jsa が無ければ JVM は普通に起動する）。
RUN DB_URL=jdbc:postgresql://127.0.0.1:1/none DB_USERNAME=none DB_PASSWORD=none \
    java -XX:ArchiveClassesAtExit=app.jsa -Dspring.context.exit=onRefresh \
         -Dspring.jpa.hibernate.ddl-auto=none \
         -Dspring.jpa.properties.hibernate.boot.allow_jdbc_metadata_access=false \
         -Dspring.jpa.database-platform=org.hibernate.dialect.PostgreSQLDialect \
         -Dlogging.level.root=warn \
         -jar app.jar > /dev/null 2>&1 \
    || echo "CDS training skipped"

# root ではなく一般ユーザーで実行（セキュリティ）
RUN useradd --system --create-home app
USER app

EXPOSE 8080
ENTRYPOINT ["java", "-XX:SharedArchiveFile=/app/app.jsa", "-Xshare:auto", "-jar", "/app/app.jar"]
