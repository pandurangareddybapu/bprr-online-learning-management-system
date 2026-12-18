package com.bprr.lms.media.internal.messaging;

import com.bprr.lms.media.contracts.MediaQueues;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * RabbitMQ topology for the media pipeline. Both queues are durable, quorum-type and dead-lettered so poison messages
 * are parked for inspection instead of being redelivered forever.
 */
@Configuration(proxyBeanMethods = false)
class MediaMessagingConfig {
    private static final Logger log = LoggerFactory.getLogger(MediaMessagingConfig.class);

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnProperty(name = "lms.media.messaging", havingValue = "rabbitmq")
    static class Rabbit {
        @Bean
        MessageConverter amqpJsonConverter() {
            return new JacksonJsonMessageConverter();
        }

        @Bean
        Declarables mediaTopology() {
            DirectExchange ex = new DirectExchange(MediaQueues.EXCHANGE, true, false);
            DirectExchange dlx = new DirectExchange(MediaQueues.DLX, true, false);
            Queue jobs = QueueBuilder.durable(MediaQueues.JOB_QUEUE).quorum()
                    .deadLetterExchange(MediaQueues.DLX).deadLetterRoutingKey(MediaQueues.JOB_ROUTING_KEY).build();
            Queue jobsDlq = QueueBuilder.durable(MediaQueues.JOB_DLQ).quorum().build();
            Queue results = QueueBuilder.durable(MediaQueues.RESULT_QUEUE).quorum()
                    .deadLetterExchange(MediaQueues.DLX).deadLetterRoutingKey(MediaQueues.RESULT_ROUTING_KEY).build();
            Queue resultsDlq = QueueBuilder.durable(MediaQueues.RESULT_DLQ).quorum().build();
            return new Declarables(ex, dlx, jobs, jobsDlq, results, resultsDlq,
                    BindingBuilder.bind(jobs).to(ex).with(MediaQueues.JOB_ROUTING_KEY),
                    BindingBuilder.bind(results).to(ex).with(MediaQueues.RESULT_ROUTING_KEY),
                    BindingBuilder.bind(jobsDlq).to(dlx).with(MediaQueues.JOB_ROUTING_KEY),
                    BindingBuilder.bind(resultsDlq).to(dlx).with(MediaQueues.RESULT_ROUTING_KEY));
        }

        @Bean
        MediaJobPublisher rabbitMediaJobPublisher(RabbitTemplate rabbit) {
            return req -> rabbit.convertAndSend(MediaQueues.EXCHANGE, MediaQueues.JOB_ROUTING_KEY, req, m -> {
                m.getMessageProperties().setDeliveryMode(MessageDeliveryMode.PERSISTENT);
                m.getMessageProperties().setMessageId(req.jobId() + ":" + req.attempt());
                return m;
            });
        }
    }

    @Bean
    @ConditionalOnProperty(name = "lms.media.messaging", havingValue = "none")
    MediaJobPublisher loggingMediaJobPublisher() {
        return req -> log.info("Media messaging disabled; job {} attempt {} not dispatched", req.jobId(), req.attempt());
    }
}
