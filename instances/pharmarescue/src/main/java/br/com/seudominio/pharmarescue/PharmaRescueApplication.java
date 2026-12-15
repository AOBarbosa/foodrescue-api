package br.com.seudominio.pharmarescue;

import br.com.seudominio.perishrescue.rest.boot.EnablePerishRescue;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import java.util.Locale;

/**
 * PharmaRescue: instance 3 of the PerishRescue framework, passing on
 * medicines and pharmacy products close to their expiry date.
 *
 * <p>{@link EnablePerishRescue} plugs in the framework kernel; this module only
 * adds the medicine resource and its implementation of every hot spot.</p>
 *
 * @author Clovis Medeiros
 * @since 1.0.0
 */
@SpringBootApplication
@EnablePerishRescue
public class PharmaRescueApplication {

    public static void main(String[] args) {
        // Keeps validation messages in English regardless of the host machine's locale.
        Locale.setDefault(Locale.US);
        SpringApplication.run(PharmaRescueApplication.class, args);
    }
}
