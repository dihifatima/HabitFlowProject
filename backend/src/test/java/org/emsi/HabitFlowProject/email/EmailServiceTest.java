package org.emsi.HabitFlowProject.email;

import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.emsi.HabitFlowProject.entity.Client;
import org.emsi.HabitFlowProject.testutil.TestData;
import org.emsi.HabitFlowProject.user.Token;
import org.emsi.HabitFlowProject.user.TokenRepository;
import org.emsi.HabitFlowProject.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;

import java.time.LocalDateTime;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class EmailServiceTest {

    @Mock
    private JavaMailSender mailSender;
    @Mock
    private SpringTemplateEngine templateEngine;
    @Mock
    private TokenRepository tokenRepository;
    @Mock
    private UserRepository userRepository;

    private EmailService emailService;
    private MimeMessage mimeMessage;
    private Client user;

    @BeforeEach
    void setUp() {
        emailService = new EmailService(mailSender, templateEngine, tokenRepository, userRepository);
        ReflectionTestUtils.setField(emailService, "activationUrl", "http://localhost:4200/activate-account");
        ReflectionTestUtils.setField(emailService, "resetPasswordUrl", "http://localhost:4200/reset-password");
        ReflectionTestUtils.setField(emailService, "mailUsername", "");

        mimeMessage = new MimeMessage(Session.getInstance(new Properties()));
        when(mailSender.createMimeMessage()).thenReturn(mimeMessage);
        when(templateEngine.process(anyString(), any(Context.class))).thenReturn("<html><body>ok</body></html>");
        when(tokenRepository.save(any(Token.class))).thenAnswer(inv -> inv.getArgument(0));

        user = TestData.client(1L, "fatima@emsi.ma");
    }

    // ---------- generateActiveCode ----------

    @Test
    void generateActiveCode_hasRequestedLengthAndOnlyDigits() {
        assertThat(emailService.generateActiveCode(6)).hasSize(6).matches("\\d{6}");
        assertThat(emailService.generateActiveCode(10)).hasSize(10).matches("\\d{10}");
    }

    @Test
    void generateActiveCode_zeroLength_returnsEmptyString() {
        assertThat(emailService.generateActiveCode(0)).isEmpty();
    }

    @Test
    void generateActiveCode_isNotConstant() {
        // 30 codes de 6 chiffres : la probabilité qu'ils soient tous identiques est de 10^-174
        long distinct = java.util.stream.IntStream.range(0, 30)
                .mapToObj(i -> emailService.generateActiveCode(6))
                .distinct().count();

        assertThat(distinct).isGreaterThan(1);
    }

    // ---------- sendValidationEmail ----------

    @Test
    void sendValidationEmail_success_storesFifteenMinuteCodeAndSendsMail() throws Exception {
        LocalDateTime before = LocalDateTime.now();

        emailService.sendValidationEmail(user);

        LocalDateTime after = LocalDateTime.now();
        ArgumentCaptor<Token> tokenCaptor = ArgumentCaptor.forClass(Token.class);
        verify(tokenRepository).save(tokenCaptor.capture());
        Token saved = tokenCaptor.getValue();
        assertThat(saved.getToken()).matches("\\d{6}");
        assertThat(saved.getUser()).isSameAs(user);
        assertThat(saved.getExpiredAt()).isBetween(before.plusMinutes(15), after.plusMinutes(15));

        ArgumentCaptor<Context> contextCaptor = ArgumentCaptor.forClass(Context.class);
        verify(templateEngine).process(eq("activate_account"), contextCaptor.capture());
        Context context = contextCaptor.getValue();
        assertThat(context.getVariable("activation_code")).isEqualTo(saved.getToken());
        assertThat(context.getVariable("username")).isEqualTo("Fatima Dihi");
        assertThat(context.getVariable("confirmationUrl")).isEqualTo("http://localhost:4200/activate-account");

        verify(mailSender).send(mimeMessage);
        assertThat(mimeMessage.getSubject()).isEqualTo("Account activation");
        assertThat(mimeMessage.getRecipients(Message.RecipientType.TO)[0].toString()).isEqualTo("fatima@emsi.ma");
    }

    @Test
    void sendValidationEmail_smtpFailure_rollsBackTokenAndUserThenThrows() {
        doThrow(new MailSendException("smtp down")).when(mailSender).send(any(MimeMessage.class));

        assertThatThrownBy(() -> emailService.sendValidationEmail(user))
                .isInstanceOf(MessagingException.class)
                .hasMessageContaining("fatima@emsi.ma");

        verify(tokenRepository).deleteByUserId(1L);
        verify(userRepository).deleteById(1L);
    }

    // ---------- sendPasswordResetEmail ----------

    @Test
    void sendPasswordResetEmail_usesResetTemplateAndGivenCode() throws Exception {
        emailService.sendPasswordResetEmail(user, "424242");

        ArgumentCaptor<Context> contextCaptor = ArgumentCaptor.forClass(Context.class);
        verify(templateEngine).process(eq("reset_password"), contextCaptor.capture());
        assertThat(contextCaptor.getValue().getVariable("activation_code")).isEqualTo("424242");
        assertThat(contextCaptor.getValue().getVariable("confirmationUrl")).isEqualTo("http://localhost:4200/reset-password");
        assertThat(mimeMessage.getSubject()).isEqualTo("Password Reset Request");
        verify(mailSender).send(mimeMessage);
        // l'envoi d'un reset ne doit pas créer de token d'activation ni toucher aux comptes
        verify(tokenRepository, never()).save(any(Token.class));
        verify(userRepository, never()).deleteById(any());
    }

    // ---------- sendEmail ----------

    @Test
    void sendEmail_nullTemplate_fallsBackToConfirmEmailTemplate() throws Exception {
        emailService.sendEmail("to@emsi.ma", "User", null, "http://x", "123456", "Hello");

        verify(templateEngine).process(eq("confirm-email"), any(Context.class));
    }

    @Test
    void sendEmail_withoutConfiguredUsername_usesLocalNoReplyAddress() throws Exception {
        emailService.sendEmail("to@emsi.ma", "User", EmailTemplateName.ACTIVATE_ACCOUNT, "http://x", "123456", "Hello");

        assertThat(mimeMessage.getFrom()[0].toString()).contains("HabitFlow").contains("noreply@HabitFlow.local");
    }

    @Test
    void sendEmail_withConfiguredUsername_usesItAsSender() throws Exception {
        ReflectionTestUtils.setField(emailService, "mailUsername", "bot@habitflow.app");

        emailService.sendEmail("to@emsi.ma", "User", EmailTemplateName.ACTIVATE_ACCOUNT, "http://x", "123456", "Hello");

        assertThat(mimeMessage.getFrom()[0].toString()).contains("bot@habitflow.app");
    }

    @Test
    void sendEmail_mailException_isWrappedInMessagingException() {
        doThrow(new MailSendException("boom")).when(mailSender).send(any(MimeMessage.class));

        assertThatThrownBy(() -> emailService.sendEmail("to@emsi.ma", "User",
                EmailTemplateName.ACTIVATE_ACCOUNT, "http://x", "123456", "Hello"))
                .isInstanceOf(MessagingException.class)
                .hasMessage("Failed to send email");
    }
}
