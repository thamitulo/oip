package za.co.oip.common.mail;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mail.javamail.JavaMailSender;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.sesv2.SesV2Client;

/**
 * With {@code oip.mail.transport=ses} mail goes through the Amazon SES API using the server's IAM role. Otherwise
 * (the default, {@code smtp}) Spring Boot's SMTP sender is used with the {@code spring.mail.*} settings.
 */
@Configuration
@ConditionalOnProperty(name = "oip.mail.transport", havingValue = "ses")
public class MailTransportConfig {

    private static final Logger log = LoggerFactory.getLogger(MailTransportConfig.class);

    @Bean
    public SesV2Client sesClient(@Value("${oip.mail.ses-region:af-south-1}") String region) {
        return SesV2Client.builder().region(Region.of(region)).build();
    }

    @Bean
    public JavaMailSender javaMailSender(SesV2Client ses, @Value("${oip.mail.ses-region:af-south-1}") String region) {
        log.info("E-mail is sent through the Amazon SES API in {}", region);
        return new SesMailSender(ses);
    }
}
