package za.co.oip.documents;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.model.ServerSideEncryption;

import java.io.FileNotFoundException;
import java.io.UncheckedIOException;

/**
 * Documents in a private S3 bucket ({@code OIP_STORAGE_BUCKET}), encrypted at rest (SSE-S3). Credentials come from
 * the default AWS chain: on the shared Bluetank server, its instance role (bluetank-infra {@code storage_bucket}).
 * <p>
 * Moving from local storage: while {@code legacy} is set (the old storage directory), keys not yet in the bucket are
 * read from it, deletes remove both copies, and {@link #migrateLegacy()} uploads what is left and removes the local
 * copy once it is in the bucket.
 */
public class S3DocumentStorage implements DocumentStorage {

    private static final Logger log = LoggerFactory.getLogger(S3DocumentStorage.class);

    public record Migration(int moved, int failed) {
    }

    private final S3Client s3;
    private final String bucket;
    private final LocalDocumentStorage legacy;

    public S3DocumentStorage(S3Client s3, String bucket, LocalDocumentStorage legacy) {
        if (bucket == null || bucket.isBlank()) {
            throw new IllegalStateException("OIP_STORAGE_BUCKET must be set when OIP_STORAGE=s3");
        }
        this.s3 = s3;
        this.bucket = bucket;
        this.legacy = legacy;
    }

    @Override
    public void put(String key, byte[] data) {
        DocumentStorage.checkKey(key);
        s3.putObject(b -> b.bucket(bucket).key(key).serverSideEncryption(ServerSideEncryption.AES256),
                RequestBody.fromBytes(data));
    }

    @Override
    public byte[] get(String key) {
        DocumentStorage.checkKey(key);
        try {
            return s3.getObjectAsBytes(b -> b.bucket(bucket).key(key)).asByteArray();
        } catch (NoSuchKeyException e) {
            if (legacy != null && legacy.exists(key)) return legacy.get(key);
            throw new UncheckedIOException("Could not read " + key, new FileNotFoundException(key));
        }
    }

    @Override
    public boolean exists(String key) {
        DocumentStorage.checkKey(key);
        if (inBucket(key)) return true;
        return legacy != null && legacy.exists(key);
    }

    @Override
    public void delete(String key) {
        DocumentStorage.checkKey(key);
        s3.deleteObject(b -> b.bucket(bucket).key(key));
        if (legacy != null) legacy.delete(key);
    }

    private boolean inBucket(String key) {
        try {
            s3.headObject(b -> b.bucket(bucket).key(key));
            return true;
        } catch (NoSuchKeyException e) {
            return false;
        } catch (S3Exception e) {
            if (e.statusCode() == 404) return false;
            throw e;
        }
    }

    /** Uploads the documents still in the old storage directory and removes each local copy once it is in the bucket. */
    public Migration migrateLegacy() {
        if (legacy == null) return new Migration(0, 0);
        int moved = 0, failed = 0;
        for (String key : legacy.keys()) {
            try {
                if (!inBucket(key)) put(key, legacy.get(key));
                legacy.delete(key);
                moved++;
            } catch (RuntimeException e) {
                failed++;
                log.warn("Could not move {} to S3: {}", key, e.getMessage());
            }
        }
        return new Migration(moved, failed);
    }
}
