package za.co.oip.documents;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import software.amazon.awssdk.core.ResponseBytes;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.ServerSideEncryption;

import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** S3 storage against an in-memory stand-in for the bucket, including the move from local storage. */
@SuppressWarnings("unchecked")
class S3DocumentStorageTest {

    @TempDir
    Path dir;

    final Map<String, byte[]> bucket = new HashMap<>();
    final Map<String, PutObjectRequest> puts = new HashMap<>();
    S3Client s3;

    @BeforeEach
    void fakeBucket() {
        s3 = mock(S3Client.class);
        when(s3.putObject(any(Consumer.class), any(RequestBody.class))).thenAnswer(inv -> {
            PutObjectRequest.Builder b = PutObjectRequest.builder();
            ((Consumer<PutObjectRequest.Builder>) inv.getArgument(0)).accept(b);
            PutObjectRequest req = b.build();
            RequestBody body = inv.getArgument(1);
            bucket.put(req.key(), body.contentStreamProvider().newStream().readAllBytes());
            puts.put(req.key(), req);
            return null;
        });
        when(s3.getObjectAsBytes(any(Consumer.class))).thenAnswer(inv -> {
            GetObjectRequest.Builder b = GetObjectRequest.builder();
            ((Consumer<GetObjectRequest.Builder>) inv.getArgument(0)).accept(b);
            byte[] data = bucket.get(b.build().key());
            if (data == null) throw NoSuchKeyException.builder().message("missing").build();
            return ResponseBytes.fromByteArray(GetObjectResponse.builder().build(), data);
        });
        when(s3.headObject(any(Consumer.class))).thenAnswer(inv -> {
            HeadObjectRequest.Builder b = HeadObjectRequest.builder();
            ((Consumer<HeadObjectRequest.Builder>) inv.getArgument(0)).accept(b);
            if (!bucket.containsKey(b.build().key())) throw NoSuchKeyException.builder().message("missing").build();
            return HeadObjectResponse.builder().build();
        });
        when(s3.deleteObject(any(Consumer.class))).thenAnswer(inv -> {
            DeleteObjectRequest.Builder b = DeleteObjectRequest.builder();
            ((Consumer<DeleteObjectRequest.Builder>) inv.getArgument(0)).accept(b);
            bucket.remove(b.build().key());
            return null;
        });
    }

    static String key() {
        return "documents/" + UUID.randomUUID();
    }

    @Test
    void storesEncryptedReadsAndDeletes() {
        S3DocumentStorage storage = new S3DocumentStorage(s3, "oip-files", null);
        String key = key();
        storage.put(key, new byte[]{1, 2, 3});

        assertThat(puts.get(key).bucket()).isEqualTo("oip-files");
        assertThat(puts.get(key).serverSideEncryption()).isEqualTo(ServerSideEncryption.AES256);
        assertThat(storage.exists(key)).isTrue();
        assertThat(storage.get(key)).containsExactly(1, 2, 3);

        storage.delete(key);
        assertThat(storage.exists(key)).isFalse();
        assertThatThrownBy(() -> storage.get(key)).isInstanceOf(UncheckedIOException.class);
    }

    @Test
    void rejectsUnsafeKeysAndAMissingBucket() {
        S3DocumentStorage storage = new S3DocumentStorage(s3, "oip-files", null);
        assertThatThrownBy(() -> storage.put("../etc/passwd", new byte[0])).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new S3DocumentStorage(s3, " ", null)).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("OIP_STORAGE_BUCKET");
    }

    @Test
    void readsLocalDocumentsUntilTheyAreMovedThenMovesThem() {
        LocalDocumentStorage local = new LocalDocumentStorage(dir.toString());
        String old = key();
        String alreadyCopied = "bid/" + UUID.randomUUID() + "/" + UUID.randomUUID();
        local.put(old, new byte[]{9});
        local.put(alreadyCopied, new byte[]{8});
        bucket.put(alreadyCopied, new byte[]{8});

        S3DocumentStorage storage = new S3DocumentStorage(s3, "oip-files", local);
        assertThat(storage.exists(old)).isTrue();
        assertThat(storage.get(old)).containsExactly(9);

        S3DocumentStorage.Migration m = storage.migrateLegacy();
        assertThat(m.moved()).isEqualTo(2);
        assertThat(m.failed()).isZero();
        assertThat(bucket.get(old)).containsExactly(9);
        assertThat(local.keys()).isEmpty();
        assertThat(storage.get(old)).containsExactly(9);
    }
}
