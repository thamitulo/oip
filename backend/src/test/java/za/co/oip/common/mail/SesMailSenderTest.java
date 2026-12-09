package za.co.oip.common.mail;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import software.amazon.awssdk.services.sesv2.SesV2Client;
import software.amazon.awssdk.services.sesv2.model.MessageRejectedException;
import software.amazon.awssdk.services.sesv2.model.SendEmailRequest;
import software.amazon.awssdk.services.sesv2.model.SendEmailResponse;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SesMailSenderTest {

    @Test
    void sendsTheMessageAsRawMimeThroughTheSesApi() {
        SesV2Client ses = mock(SesV2Client.class);
        when(ses.sendEmail(any(SendEmailRequest.class))).thenReturn(SendEmailResponse.builder().messageId("m-1").build());
        SimpleMailMessage m = new SimpleMailMessage();
        m.setFrom("OIP <no-reply@example.test>");
        m.setTo("someone@example.test");
        m.setSubject("Reset your password");
        m.setText("TEST DATA: open the link to reset your password.");

        new SesMailSender(ses).send(m);

        ArgumentCaptor<SendEmailRequest> req = ArgumentCaptor.forClass(SendEmailRequest.class);
        verify(ses).sendEmail(req.capture());
        String raw = req.getValue().content().raw().data().asString(StandardCharsets.UTF_8);
        assertThat(raw).contains("To: someone@example.test", "From: OIP <no-reply@example.test>",
                "Subject: Reset your password", "TEST DATA: open the link");
    }

    @Test
    void reportsARejectedMessageAsAMailSendException() {
        SesV2Client ses = mock(SesV2Client.class);
        when(ses.sendEmail(any(SendEmailRequest.class))).thenThrow(MessageRejectedException.builder().message("Email address is not verified").build());
        SimpleMailMessage m = new SimpleMailMessage();
        m.setFrom("no-reply@example.test");
        m.setTo("someone@example.test");
        m.setSubject("Hello");
        m.setText("TEST DATA");

        assertThatThrownBy(() -> new SesMailSender(ses).send(m))
                .isInstanceOf(MailSendException.class)
                .hasMessageContaining("not verified");
    }
}
