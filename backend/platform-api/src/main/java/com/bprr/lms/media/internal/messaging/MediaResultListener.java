package com.bprr.lms.media.internal.messaging;

import com.bprr.lms.media.contracts.MediaJobResult;
import com.bprr.lms.media.contracts.MediaQueues;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.function.Consumer;

@Component
@ConditionalOnProperty(name = "lms.media.messaging", havingValue = "rabbitmq")
class MediaResultListener {
    private final Consumer<MediaJobResult> handler;

    MediaResultListener(MediaResultHandler handler) {
        this.handler = handler::apply;
    }

    @RabbitListener(queues = MediaQueues.RESULT_QUEUE, concurrency = "2-4")
    void onResult(MediaJobResult result) {
        handler.accept(result);
    }
}
