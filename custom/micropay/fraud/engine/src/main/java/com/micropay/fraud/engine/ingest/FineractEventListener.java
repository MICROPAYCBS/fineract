/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fraud.engine.ingest;

import com.micropay.fraud.engine.scoring.TransactionProcessor;
import java.io.IOException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Consumes Fineract's external events topic. A record that cannot be decoded is logged and skipped so one bad message
 * never blocks the stream; a scoring failure is rethrown so Kafka redelivers it.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class FineractEventListener {

    private final FineractMessageDecoder decoder;
    private final TransactionProcessor processor;

    @KafkaListener(topics = "${fraud.kafka.topic:external-events}", groupId = "${fraud.kafka.group-id:fraud-engine}", autoStartup = "${fraud.kafka.enabled:true}")
    public void onMessage(ConsumerRecord<Long, byte[]> record) {
        try {
            // One transaction per event, so a duplicate inside a bulk message never undoes its siblings
            decoder.decode(record.value()).forEach(processor::process);
        } catch (IOException e) {
            log.error("Skipping undecodable record at {}-{} offset {}: {}", record.topic(), record.partition(), record.offset(),
                    e.getMessage());
        }
    }
}
