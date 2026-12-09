package za.co.oip.common.mail;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.springframework.mail.MailException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import software.amazon.awssdk.core.SdkBytes;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.services.sesv2.SesV2Client;
import software.amazon.awssdk.services.sesv2.model.EmailContent;
import software.amazon.awssdk.services.sesv2.model.RawMessage;
import software.amazon.awssdk.services.sesv2.model.SendEmailRequest;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Sends mail through the Amazon SES API instead of SMTP. Some regions (af-south-1) have no SES SMTP endpoint,
 * and the API authenticates with the server's IAM role, so no SMTP password is needed. Messages are built
 * exactly as for SMTP (subject, sender, recipients, MIME body) and handed to SES as raw MIME.
 */
public class SesMailSender extends JavaMailSenderImpl {

    private final SesV2Client ses;

    public SesMailSender(SesV2Client ses) {
        this.ses = ses;
    }

    @Override
    protected void doSend(MimeMessage[] mimeMessages, Object[] originalMessages) throws MailException {
        Map<Object, Exception> failed = new LinkedHashMap<>();
        for (int i = 0; i < mimeMessages.length; i++) {
            MimeMessage message = mimeMessages[i];
            try {
                message.saveChanges();
                ByteArrayOutputStream raw = new ByteArrayOutputStream();
                message.writeTo(raw);
                ses.sendEmail(SendEmailRequest.builder()
                        .content(EmailContent.builder().raw(RawMessage.builder().data(SdkBytes.fromByteArray(raw.toByteArray())).build()).build())
                        .build());
            } catch (MessagingException | IOException | SdkException e) {
                failed.put(originalMessages != null ? originalMessages[i] : message, e);
            }
        }
        if (!failed.isEmpty()) {
            throw new MailSendException(failed);
        }
    }

    @Override
    public void testConnection() {
        // Nothing to connect to: each send is one HTTPS call.
    }
}
