package com.freelanceplatform.backend.account

import java.util.concurrent.ThreadPoolExecutor
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.mail.SimpleMailMessage
import org.springframework.mail.javamail.JavaMailSender
import org.springframework.scheduling.annotation.Async
import org.springframework.scheduling.annotation.EnableAsync
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor
import org.springframework.stereotype.Service

@Configuration
@EnableAsync
class AccountMailConfig {
    @Bean
    fun accountMailExecutor(): ThreadPoolTaskExecutor = ThreadPoolTaskExecutor().apply {
        corePoolSize = 1
        maxPoolSize = 2
        queueCapacity = 100
        setThreadNamePrefix("account-mail-")
        setRejectedExecutionHandler(ThreadPoolExecutor.DiscardPolicy())
    }
}

@Service
class AccountMailDelivery(
    private val emailService: AccountEmailService,
    private val mailSender: JavaMailSender,
    @param:Value("\${app.mail.from}") private val fromAddress: String,
    @param:Value("\${app.mail.frontend-url}") private val frontendUrl: String,
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    @Async("accountMailExecutor")
    fun sendLink(email: String, purpose: AccountEmailPurpose) {
        try {
            val token = emailService.issue(email, purpose) ?: return
            val link = "${frontendUrl.trimEnd('/')}${purpose.path}#token=$token"
            mailSender.send(SimpleMailMessage().apply {
                from = fromAddress
                setTo(email.trim())
                subject = purpose.subject
                text = "${purpose.subject} по ссылке:\n$link\n\n" +
                    "Ссылка действует ${if (purpose == AccountEmailPurpose.VERIFY_EMAIL) "24 часа" else "30 минут"}. " +
                    "Если вы не отправляли запрос, проигнорируйте это письмо."
            })
        } catch (_: Exception) {
            logger.warn("Could not deliver account email for {}", purpose)
        }
    }
}
