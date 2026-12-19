package com.bprr.lms.worker;

import com.bprr.lms.media.contracts.MediaJobRequest;
import com.bprr.lms.media.contracts.MediaJobResult;
import com.bprr.lms.media.contracts.MediaQueues;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.stereotype.Component;

/**
 * Consumes jobs with prefetch=1 (one long-running transcode per consumer thread) and always replies with a result,
 * so retry policy stays centralised in the platform API. Only undeserialisable messages are dead-lettered.
 */
@Component
@ConditionalOnProperty(name = "worker.listener.enabled", havingValue = "true", matchIfMissing = true)
class JobListener {
    private final JobProcessor processor;
    private final RabbitTemplate rabbit;

    JobListener(JobProcessor processor, RabbitTemplate rabbit) {
        this.processor = processor;
        this.rabbit = rabbit;
    }

    @RabbitListener(queues = MediaQueues.JOB_QUEUE, concurrency = "${worker.concurrency:1}")
    void onJob(MediaJobRequest request) {
        MediaJobResult result = processor.process(request);
        rabbit.convertAndSend(MediaQueues.EXCHANGE, MediaQueues.RESULT_ROUTING_KEY, result, m -> {
            m.getMessageProperties().setDeliveryMode(MessageDeliveryMode.PERSISTENT);
            m.getMessageProperties().setMessageId(result.jobId() + ":" + result.attempt());
            return m;
        });
    }

    @Configuration(proxyBeanMethods = false)
    static class Converter {
        @Bean
        MessageConverter amqpJsonConverter() {
            return new JacksonJsonMessageConverter();
        }
    }
}
