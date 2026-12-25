package com.deepesh.tomatolive.dispatch.worker;

import com.deepesh.tomatolive.dispatch.service.DispatchService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "app.dispatch", name = "worker-enabled", havingValue = "true")
public class DispatchWorker {

    private final DispatchService dispatchService;

    public DispatchWorker(DispatchService dispatchService) {
        this.dispatchService = dispatchService;
    }

    @Scheduled(fixedDelayString = "${app.dispatch.poll-interval-ms:500}")
    public void poll() {
        for (int processed = 0; processed < 10 && dispatchService.processNextJob(); processed++) {
        }
    }
}
