package com.finxguard.consumer_service.service;

import org.springframework.stereotype.Service;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;

@Service
public class TransactionMetrics {

    private int processedTransactions = 0;
    private int flaggedTransactions = 0;

    private final Counter processedCounter;
    private final Counter flaggedCounter;

    public TransactionMetrics(MeterRegistry meterRegistry) {
        this.processedCounter = Counter.builder("finxguard.transactions.processed")
                .description("Total number of processed transactions")
                .register(meterRegistry);
        this.flaggedCounter = Counter.builder("finxguard.transactions.flagged")
                .description("Total number of flagged transactions")
                .register(meterRegistry);

        meterRegistry.gauge("finxguard.transactions.processed.current", this, TransactionMetrics::getProcessedTransactions);
        meterRegistry.gauge("finxguard.transactions.flagged.current", this, TransactionMetrics::getFlaggedTransactions);
    }

    public synchronized void transactionProcessed() {
        processedTransactions++;
        processedCounter.increment();
    }

    public synchronized void transactionFlagged() {
        flaggedTransactions++;
        flaggedCounter.increment();
    }

    public synchronized int getProcessedTransactions() {
        return processedTransactions;
    }

    public synchronized int getFlaggedTransactions() {
        return flaggedTransactions;
    }
}
