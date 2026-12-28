package com.citafacil.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.time.Duration;

/**
 * El backend sirve también la web: http://localhost:8080 abre la portada.
 * La carpeta frontend se busca junto a la del backend o en la carpeta desde la que se arranca.
 */
@Configuration
public class FrontendConfig implements WebMvcConfigurer {

    private static final String[] FOLDERS = {"css", "js", "pages", "assets"};

    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        registry.addViewController("/").setViewName("forward:/index.html");
    }

    // El navegador guarda los archivos y pregunta si han cambiado: si no, no los vuelve a descargar.
    // Las letras no cambian nunca, así que ni pregunta. Los datos (/api) no se guardan.
    // Solo se publican estas carpetas, no todo lo que haya en frontend
    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/*.html", "/robots.txt", "/sitemap.xml")
                .addResourceLocations("file:../frontend/", "file:frontend/")
                .setCacheControl(CacheControl.noCache());

        registry.addResourceHandler("/assets/fonts/**")
                .addResourceLocations("file:../frontend/assets/fonts/", "file:frontend/assets/fonts/")
                .setCacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable());

        for (String folder : FOLDERS) {
            registry.addResourceHandler("/" + folder + "/**")
                    .addResourceLocations("file:../frontend/" + folder + "/", "file:frontend/" + folder + "/")
                    .setCacheControl(CacheControl.noCache());
        }
    }
}
