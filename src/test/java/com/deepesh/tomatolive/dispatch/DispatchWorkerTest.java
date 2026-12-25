package com.deepesh.tomatolive.dispatch;

import com.deepesh.tomatolive.dispatch.service.DispatchService;
import com.deepesh.tomatolive.dispatch.worker.DispatchWorker;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.*;

class DispatchWorkerTest {
    @Test
    void idlePollingBacksOffAndResumesAtOnceAfterAClaim() {
        var service = mock(DispatchService.class);
        var worker = new DispatchWorker(service);
        for (int i = 0; i < 13; i++) worker.poll();
        verify(service, times(10)).processNextJob();
        when(service.processNextJob()).thenReturn(true, false);
        worker.poll();
        verify(service, times(12)).processNextJob();
        worker.poll();
        verify(service, times(13)).processNextJob();
    }
}
