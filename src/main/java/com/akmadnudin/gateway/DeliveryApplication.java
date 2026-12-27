package com.akmadnudin.gateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class DeliveryApplication {
    public static void main(String[] args) {
        var app = new SpringApplication(DeliveryApplication.class);
        if (args.length == 0) {
            app.run();
            return;
        }
        if (args.length != 1 || !args[0].equals("profile")) {
            throw new IllegalArgumentException("Usage: java -jar delivery.jar [profile]");
        }
        app.setWebApplicationType(WebApplicationType.NONE);
        try (var context = app.run()) {
            context.getBean(Profiles.class).edit();
        } catch (Exception ignored) {
            System.err.println("Profile gagal disimpan. Periksa input, kunci, dan akses database.");
            System.exit(1);
        }
    }
}
