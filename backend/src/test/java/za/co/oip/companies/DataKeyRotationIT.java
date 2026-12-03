package za.co.oip.companies;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.transaction.PlatformTransactionManager;
import za.co.oip.companies.domain.CompanyDirector;
import za.co.oip.companies.domain.CompanyDirectorRepository;
import za.co.oip.security.FieldEncryptor;
import za.co.oip.support.IntegrationTest;
import za.co.oip.support.TestApi.Session;

import java.util.Base64;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Rotating OIP_DATA_ENCRYPTION_KEY re-encrypts stored identity numbers. All data is fake. */
class DataKeyRotationIT extends IntegrationTest {

    @Autowired
    CompanyDirectorRepository directors;
    @Autowired
    PlatformTransactionManager transactionManager;
    @Value("${oip.security.data-encryption-key}")
    String currentKey;

    @Test
    void reEncryptsIdentityNumbersUnderTheOldKey() throws Exception {
        Session s = api().registerTenant("Rotation Test (Pty) Ltd");
        api().put("/api/v1/companies/profile", s, CompanyFormDetailsIT.details("Rotation Test (Pty) Ltd")).andExpect(status().isOk());
        String created = api().post("/api/v1/companies/profile/directors", s, Map.of("fullName", "Thandi Example",
                        "role", "DIRECTOR", "idType", "SA_ID", "idNumber", CompanyFormDetailsIT.FAKE_ID))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        UUID id = UUID.fromString(json.readTree(created).get("id").asString());

        byte[] raw = new byte[32];
        raw[31] = 42;
        String newKey = Base64.getEncoder().encodeToString(raw);
        String before = directors.findById(id).orElseThrow().getIdNumberEncrypted();
        try {
            DataKeyRotation.Result first = new DataKeyRotation(directors, new FieldEncryptor(newKey, currentKey), transactionManager).rotate();
            assertThat(first.reEncrypted()).isPositive();
            assertThat(first.unreadable()).isZero();

            CompanyDirector after = directors.findById(id).orElseThrow();
            assertThat(after.getIdNumberEncrypted()).isNotEqualTo(before);
            assertThat(new FieldEncryptor(newKey).decrypt(after.getIdNumberEncrypted())).isEqualTo(CompanyFormDetailsIT.FAKE_ID);
            assertThatThrownBy(() -> new FieldEncryptor(currentKey).decrypt(after.getIdNumberEncrypted()))
                    .isInstanceOf(IllegalStateException.class);

            DataKeyRotation.Result again = new DataKeyRotation(directors, new FieldEncryptor(newKey, currentKey), transactionManager).rotate();
            assertThat(again.reEncrypted()).as("nothing left under the old key").isZero();
        } finally {
            // Other tests share this database and the application's key: rotate back.
            new DataKeyRotation(directors, new FieldEncryptor(currentKey, newKey), transactionManager).rotate();
        }
        assertThat(new FieldEncryptor(currentKey).decrypt(directors.findById(id).orElseThrow().getIdNumberEncrypted()))
                .isEqualTo(CompanyFormDetailsIT.FAKE_ID);
    }
}
