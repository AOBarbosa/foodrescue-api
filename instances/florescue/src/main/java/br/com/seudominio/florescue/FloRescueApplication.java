package br.com.seudominio.florescue;

import br.com.seudominio.perishrescue.rest.boot.EnablePerishRescue;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import java.util.Locale;

/**
 * FloRescue: instance 2 of the PerishRescue framework, rescuing cut flowers,
 * potted plants and arrangements before they wilt.
 *
 * <p>{@link EnablePerishRescue} plugs in the framework kernel; this module only
 * adds the flower resource and its implementation of every hot spot.</p>
 *
 * @author André Barbosa
 * @since 1.0.0
 */
@SpringBootApplication
@EnablePerishRescue
public class FloRescueApplication {

    public static void main(String[] args) {
        // Keeps validation messages in English regardless of the host machine's locale.
        Locale.setDefault(Locale.US);
        SpringApplication.run(FloRescueApplication.class, args);
    }
}
