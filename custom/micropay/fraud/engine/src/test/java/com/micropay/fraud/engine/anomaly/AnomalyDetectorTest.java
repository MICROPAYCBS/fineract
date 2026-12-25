/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fraud.engine.anomaly;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.micropay.fraud.engine.config.FraudEngineProperties;
import com.micropay.fraud.engine.feature.BehaviourFeatures;
import com.micropay.fraud.engine.store.TransactionRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

class AnomalyDetectorTest {

    private final TransactionRepository transactions = mock(TransactionRepository.class);

    private AnomalyDetector detector(boolean enabled) {
        return new AnomalyDetector(transactions,
                new Binder(new MapConfigurationPropertySource(
                        Map.of("fraud.anomaly.enabled", String.valueOf(enabled), "fraud.anomaly.min-training-samples", "50")))
                        .bindOrCreate("fraud", FraudEngineProperties.class));
    }

    private static BehaviourFeatures features(long amount, Double zScore, int lastHour, int hour) {
        return new BehaviourFeatures(BigDecimal.valueOf(amount), true, zScore, 20, lastHour, lastHour, BigDecimal.ZERO, 1L, hour, null, 0);
    }

    private static List<String> ordinary(int count) {
        return IntStream.range(0, count)
                .mapToObj(i -> BehaviourFeatures.encode(features(50_000 + i * 100L, (i % 10) / 10.0, i % 2, 9 + i % 8).vector())).toList();
    }

    @Test
    void theModelScoresTheUnusualAboveTheOrdinary() {
        when(transactions.recentFeatureVectors(eq("default"), anyInt())).thenReturn(ordinary(300));
        final AnomalyDetector detector = detector(true);

        final double usual = detector.score("default", features(60_000, 0.4, 1, 12)).orElseThrow();
        final double unusual = detector.score("default", features(90_000_000, 18.0, 25, 2)).orElseThrow();

        assertThat(unusual).isGreaterThan(usual).isGreaterThan(0.62);
        verify(transactions, times(1)).recentFeatureVectors(anyString(), anyInt());
    }

    @Test
    void withTooLittleHistoryItStaysSilentAndDoesNotTryEachTime() {
        when(transactions.recentFeatureVectors(anyString(), anyInt())).thenReturn(ordinary(49));
        final AnomalyDetector detector = detector(true);
        assertThat(detector.score("default", features(1, null, 0, 1))).isEmpty();
        assertThat(detector.score("default", features(1, null, 0, 1))).isEmpty();
        verify(transactions, times(1)).recentFeatureVectors(anyString(), anyInt());

        // the scheduled training picks the tenant up once there is enough
        when(transactions.tenants()).thenReturn(List.of("default"));
        when(transactions.recentFeatureVectors(anyString(), anyInt())).thenReturn(ordinary(50));
        detector.retrainAll();
        assertThat(detector.score("default", features(1, null, 0, 1))).isPresent();
    }

    @Test
    void switchedOffItReadsNothing() {
        final AnomalyDetector detector = detector(false);
        assertThat(detector.score("default", features(1, null, 0, 1))).isEmpty();
        detector.retrainAll();
        verify(transactions, never()).tenants();
        verify(transactions, never()).recentFeatureVectors(anyString(), anyInt());
    }
}
