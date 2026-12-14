package br.com.seudominio.perishrescue.core.validation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.seudominio.perishrescue.core.validation.exception.ValidationException;

import org.junit.jupiter.api.Test;

class AbstractValidatorTest {

    private static final class NameNotBlankValidator extends AbstractValidator<String> {
        @Override
        protected void doValidate(String entity) {
            if (entity == null || entity.isBlank()) {
                addError("name is required", "name", entity, "NAME_REQUIRED");
            }
        }
    }

    @Test
    void passesWhenNoErrorsAccumulated() {
        new NameNotBlankValidator().validate("Maria");
    }

    @Test
    void throwsValidationExceptionCarryingAccumulatedErrors() {
        NameNotBlankValidator validator = new NameNotBlankValidator();

        assertThatThrownBy(() -> validator.validate(" "))
                .isInstanceOf(ValidationException.class)
                .satisfies(ex -> {
                    ValidationException validationException = (ValidationException) ex;
                    assertThat(validationException.getErrors()).hasSize(1);
                    assertThat(validationException.getErrors().get(0).code()).isEqualTo("NAME_REQUIRED");
                });
    }

    @Test
    void clearsErrorsBetweenValidateCalls() {
        NameNotBlankValidator validator = new NameNotBlankValidator();

        assertThatThrownBy(() -> validator.validate(" ")).isInstanceOf(ValidationException.class);

        validator.validate("Maria");
    }

    @Test
    void doesNotLeakErrorsBetweenConcurrentThreads() throws Exception {
        NameNotBlankValidator validator = new NameNotBlankValidator();
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(8);
        try {
            java.util.List<java.util.concurrent.Future<Boolean>> results = new java.util.ArrayList<>();
            for (int i = 0; i < 2000; i++) {
                final boolean valid = i % 2 == 0;
                results.add(pool.submit(() -> {
                    try {
                        validator.validate(valid ? "Maria" : " ");
                        return valid;
                    } catch (ValidationException ex) {
                        return !valid && ex.getErrors().size() == 1;
                    }
                }));
            }
            for (var f : results) {
                assertThat(f.get()).isTrue();
            }
        } finally {
            pool.shutdownNow();
        }
    }
}
