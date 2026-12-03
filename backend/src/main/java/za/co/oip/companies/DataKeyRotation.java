package za.co.oip.companies;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import za.co.oip.companies.domain.CompanyDirector;
import za.co.oip.companies.domain.CompanyDirectorRepository;
import za.co.oip.security.FieldEncryptor;

/**
 * Finishes an encryption key rotation: when {@code OIP_DATA_ENCRYPTION_PREVIOUS_KEYS} is set, re-encrypts every
 * stored identity number that is still under an old key with the current one, a page per transaction, at start-up.
 * It is safe to run again (values already under the current key are left alone) and to interrupt. When it reports
 * nothing left under an old key, the previous keys can be removed from the secret. See docs/SECURITY.md.
 */
@Component
public class DataKeyRotation {

    private static final Logger log = LoggerFactory.getLogger(DataKeyRotation.class);
    static final int PAGE_SIZE = 200;

    public record Result(int checked, int reEncrypted, int unreadable) {
    }

    private final CompanyDirectorRepository directors;
    private final FieldEncryptor encryptor;
    private final TransactionTemplate tx;

    public DataKeyRotation(CompanyDirectorRepository directors, FieldEncryptor encryptor,
                           PlatformTransactionManager transactionManager) {
        this.directors = directors;
        this.encryptor = encryptor;
        this.tx = new TransactionTemplate(transactionManager);
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onStartup() {
        if (!encryptor.isConfigured() || !encryptor.hasPreviousKeys()) return;
        try {
            Result r = rotate();
            if (r.unreadable() > 0) {
                log.error("Key rotation: {} identity number(s) could not be read with the current or previous keys; "
                        + "keep the previous keys until they are resolved", r.unreadable());
            } else {
                log.info("Key rotation: {} identity number(s) re-encrypted, {} checked. Nothing is left under a previous "
                        + "key: OIP_DATA_ENCRYPTION_PREVIOUS_KEYS can be removed.", r.reEncrypted(), r.checked());
            }
        } catch (RuntimeException e) {
            log.error("Key rotation stopped; it resumes at the next start", e);
        }
    }

    /** Re-encrypts what is still under a previous key. */
    public Result rotate() {
        int checked = 0, reEncrypted = 0, unreadable = 0;
        for (int page = 0; ; page++) {
            final int p = page;
            int[] counts = tx.execute(status -> {
                Page<CompanyDirector> batch = directors.findByIdNumberEncryptedIsNotNull(
                        PageRequest.of(p, PAGE_SIZE, Sort.by("id")));
                int c = 0, r = 0, u = 0;
                for (CompanyDirector d : batch) {
                    c++;
                    try {
                        String rotated = encryptor.reEncryptIfNeeded(d.getIdNumberEncrypted());
                        if (rotated != null) {
                            d.setIdNumberEncrypted(rotated);
                            r++;
                        }
                    } catch (IllegalStateException e) {
                        log.warn("Key rotation: director {} has an identity number no configured key can read", d.getId());
                        u++;
                    }
                }
                return new int[]{c, r, u, batch.hasNext() ? 1 : 0};
            });
            checked += counts[0];
            reEncrypted += counts[1];
            unreadable += counts[2];
            if (counts[3] == 0) break;
        }
        return new Result(checked, reEncrypted, unreadable);
    }
}
