package com.khang.jobtrack.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.VersionResourceResolver;

import java.time.Duration;

/**
 * CSS・JS・アイコンのキャッシュ（表示を速くする）。
 *
 * - CSS・JS：ファイルの中身から作ったハッシュを URL に付ける（例 /css/jobtrack-3f2a….css）。
 *   中身が変われば URL も変わるので、ブラウザに 1 年キャッシュさせても、デプロイ後すぐ新しいものが使われる。
 *   テンプレートの @{/css/jobtrack.css} は自動でハッシュ付きの URL に書き換わる。
 * - アイコン：めったに変わらないので 7 日。
 * - sw.js・manifest・offline.html は、ここに入れない（いつも新しいものを取りに行く）。
 * これを書かないと、Spring Security が全部に「no-store」を付けるため、ページを開くたびに CSS・JS を取り直していた。
 */
@Configuration
public class WebConfig implements WebMvcConfigurer {

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        CacheControl longCache = CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable();
        registry.addResourceHandler("/css/**")
                .addResourceLocations("classpath:/static/css/")
                .setCacheControl(longCache)
                .resourceChain(true)
                .addResolver(new VersionResourceResolver().addContentVersionStrategy("/**"));
        registry.addResourceHandler("/js/**")
                .addResourceLocations("classpath:/static/js/")
                .setCacheControl(longCache)
                .resourceChain(true)
                .addResolver(new VersionResourceResolver().addContentVersionStrategy("/**"));
        registry.addResourceHandler("/icons/**", "/favicon.svg")
                .addResourceLocations("classpath:/static/icons/", "classpath:/static/")
                .setCacheControl(CacheControl.maxAge(Duration.ofDays(7)).cachePublic());
    }
}
