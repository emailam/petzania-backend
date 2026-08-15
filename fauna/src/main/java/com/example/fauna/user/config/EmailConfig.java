package com.example.fauna.user.config;

import com.sendgrid.SendGrid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration
@Profile("!dev & !test")
@Slf4j
public class EmailConfig {

    @Value("${spring.sendgrid.key}")
    private String key;
    
    @Bean
    public SendGrid getSendgrid(){
        if (key == null || key.trim().isEmpty()) {
            log.error("sendgrid key missing");
            throw new IllegalArgumentException("SendGrid API key is required");
        }
        
        if (!key.startsWith("SG.")) {
            log.error("sendgrid key invalid");
            throw new IllegalArgumentException("Invalid SendGrid API key format");
        }
        
        return new SendGrid(key);
    }
}
