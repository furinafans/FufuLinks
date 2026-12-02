package blog.furina.links.config;

import blog.furina.links.modules.distribution.DistributionController;
import cn.dev33.satoken.interceptor.SaInterceptor;
import cn.dev33.satoken.stp.StpUtil;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new SaInterceptor(handler -> StpUtil.checkLogin()))
                .addPathPatterns("/api/v1/admin/**")
                .excludePathPatterns("/api/v1/admin/login");
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        // 博客可跨域读取已发布数据，投稿与管理操作走同源接口。
        for (String path : new String[]{"/api/v1/links", "/api/v1/links/*",
                "/api/v1/categories", "/api/v1/stats"}) {
            registry.addMapping(path).allowedOrigins("*").allowedMethods("GET", "HEAD")
                    .exposedHeaders(DistributionController.NEXT_CURSOR_HEADER);
        }
    }
}
