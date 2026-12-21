package com.lab.reservation;

import com.lab.reservation.security.PasswordService;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PasswordServiceTest {

    private final PasswordService service = new PasswordService();

    @Test
    void hashesAndVerifiesPassword() {
        String hash = service.hash("FixtureOnly!2");
        assertThat(hash).startsWith("pbkdf2_sha256$120000$");
        assertThat(service.verify("FixtureOnly!2", hash)).isTrue();
    }

    @Test
    void rejectsWrongPassword() {
        String hash = service.hash("FixtureOnly!2");
        assertThat(service.verify("Wrong@123", hash)).isFalse();
    }

    @Test
    void producesDifferentHashesForSamePassword() {
        assertThat(service.hash("FixtureOnly!2")).isNotEqualTo(service.hash("FixtureOnly!2"));
    }

    @Test
    void verifiesExistingPythonHash() {
        String stored = "pbkdf2_sha256$120000$ca0d8454fb17a80123526d958528c287$4463f921c7f0756291604005377975ab734a3b3b40f82d83753b6b5dbedf7488";
        assertThat(service.verify("FixtureOnly!2", stored)).isTrue();
    }

    @Test
    void rejectsMalformedHash() {
        assertThat(service.verify("FixtureOnly!2", "not-a-hash")).isFalse();
        assertThat(service.verify("FixtureOnly!2", "pbkdf2_sha256$bad")).isFalse();
    }
}
