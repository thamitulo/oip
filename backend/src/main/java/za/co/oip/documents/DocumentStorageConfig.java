package za.co.oip.documents;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.EventListener;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * Picks the document storage: {@code oip.documents.storage=local} (default) or {@code s3}. With {@code s3}, an
 * existing {@code oip.documents.storage-dir} is kept as the legacy store and moved into the bucket in the background
 * after start-up, so switching an installation over loses nothing.
 */
@Configuration
public class DocumentStorageConfig {

    private static final Logger log = LoggerFactory.getLogger(DocumentStorageConfig.class);

    @Bean
    public DocumentStorage documentStorage(@Value("${oip.documents.storage:local}") String type,
                                           @Value("${oip.documents.storage-dir:./data/storage}") String storageDir,
                                           @Value("${oip.documents.s3.bucket:}") String bucket,
                                           @Value("${oip.documents.s3.region:af-south-1}") String region) {
        return switch (type.trim().toLowerCase(Locale.ROOT)) {
            case "local" -> new LocalDocumentStorage(storageDir);
            case "s3" -> {
                LocalDocumentStorage legacy = Files.isDirectory(Path.of(storageDir)) ? new LocalDocumentStorage(storageDir) : null;
                S3Client client = S3Client.builder().region(Region.of(region)).build();
                log.info("Documents are stored in S3 bucket {} ({}){}", bucket, region,
                        legacy == null ? "" : "; files still in " + storageDir + " are moved there after start-up");
                yield new S3DocumentStorage(client, bucket, legacy);
            }
            default -> throw new IllegalStateException("oip.documents.storage must be local or s3, not " + type);
        };
    }

    @EventListener(ApplicationReadyEvent.class)
    public void moveLegacyDocuments(ApplicationReadyEvent event) {
        if (!(event.getApplicationContext().getBean(DocumentStorage.class) instanceof S3DocumentStorage s3)) return;
        Thread.ofVirtual().name("oip-storage-migration").start(() -> {
            try {
                S3DocumentStorage.Migration m = s3.migrateLegacy();
                if (m.moved() > 0 || m.failed() > 0) {
                    log.info("Moved {} document(s) from local storage to S3; {} failed and will be retried at the next start",
                            m.moved(), m.failed());
                }
            } catch (RuntimeException e) {
                log.error("Moving documents from local storage to S3 stopped; it resumes at the next start", e);
            }
        });
    }
}
