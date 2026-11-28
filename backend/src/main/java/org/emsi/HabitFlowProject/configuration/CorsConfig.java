package org.emsi.HabitFlowProject.configuration;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;



@Configuration
public class CorsConfig implements WebMvcConfigurer {
    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/**")
                .allowedOriginPatterns(
                        "http://10.82.73.215:*",
                        "http://localhost:*",
                        "http://192.168.*.*:*" ,  // optionnel : pour tout réseau local
                        "https://*.ngrok-free.dev",   //  ajouté
                        "https://*.ngrok-free.app"    //  au cas où (autre domaine ngrok possible)


                )
                .allowedMethods("GET", "POST", "PUT", "DELETE", "PATCH", "OPTIONS")
                .allowedHeaders("*")
                .allowCredentials(true)
                .maxAge(3600);
    }
}