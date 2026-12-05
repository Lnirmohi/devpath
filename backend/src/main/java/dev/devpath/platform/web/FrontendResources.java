package dev.devpath.platform.web;

import java.io.IOException;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.PathResourceResolver;

/** Serves the built frontend, answering client-side routes with {@code index.html}. */
@Configuration
class FrontendResources implements WebMvcConfigurer {

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/**")
                .addResourceLocations("classpath:/static/")
                .resourceChain(false)
                .addResolver(new PathResourceResolver() {
                    @Override
                    protected Resource getResource(String path, Resource location) throws IOException {
                        Resource found = super.getResource(path, location);
                        if (found != null) {
                            return found;
                        }
                        // A missing file stays a 404; only page addresses fall back to the app.
                        boolean file = path.substring(path.lastIndexOf('/') + 1).contains(".");
                        Resource index = new ClassPathResource("static/index.html");
                        return !file && FrontendPaths.isFrontend(path) && index.exists() ? index : null;
                    }
                });
    }
}
