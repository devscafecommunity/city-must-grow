package com.devscafe.citymustgrow.core.kernel;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class CommandQueueTest {

    @Test
    void drains_in_fifo_order_up_to_the_limit() {
        var queue = new CommandQueue<Integer>();
        IntStream.range(0, 5).forEach(queue::submit);
        var applied = new ArrayList<Integer>();

        int count = queue.drain(3, applied::add);

        assertThat(count).isEqualTo(3);
        assertThat(applied).containsExactly(0, 1, 2);
        assertThat(queue.size()).isEqualTo(2);
    }

    @Test
    void accepts_commands_from_worker_threads_without_losing_any() throws Exception {
        var queue = new CommandQueue<Integer>();
        ExecutorService pool = Executors.newFixedThreadPool(4);
        try {
            List<CompletableFuture<Void>> producers = IntStream.range(0, 4)
                    .mapToObj(p -> CompletableFuture.runAsync(
                            () -> IntStream.range(0, 1_000).forEach(queue::submit), pool))
                    .toList();
            CompletableFuture.allOf(producers.toArray(CompletableFuture[]::new)).get();
        } finally {
            pool.shutdown();
        }

        assertThat(queue.drain(Integer.MAX_VALUE, c -> { })).isEqualTo(4_000);
    }
}
