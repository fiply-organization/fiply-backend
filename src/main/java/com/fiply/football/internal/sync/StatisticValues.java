package com.fiply.football.internal.sync;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import com.fiply.football.internal.client.dto.fixture.FixtureStatisticsDto;

final class StatisticValues {

    private StatisticValues() {
    }

    static Integer intOf(List<FixtureStatisticsDto.Statistic> statistics, String type) {
        Object raw = rawOf(statistics, type);
        return switch (raw) {
            case null -> null;
            case Number number -> number.intValue();
            case String text -> parseInt(text);
            default -> null;
        };
    }

    static Integer countOf(List<FixtureStatisticsDto.Statistic> statistics, String type, boolean absentIsZero) {
        Optional<FixtureStatisticsDto.Statistic> entry = entryOf(statistics, type);
        if (entry.isEmpty()) {
            return absentIsZero ? Integer.valueOf(0) : null;
        }
        return entry.get().value() == null ? Integer.valueOf(0) : intOf(statistics, type);
    }

    static boolean lists(List<FixtureStatisticsDto.Statistic> statistics, String type) {
        return entryOf(statistics, type).isPresent();
    }

    static BigDecimal decimalOf(List<FixtureStatisticsDto.Statistic> statistics, String type) {
        Object raw = rawOf(statistics, type);
        return switch (raw) {
            case null -> null;
            case Number number -> BigDecimal.valueOf(number.doubleValue());
            case String text -> parseDecimal(text);
            default -> null;
        };
    }

    private static Object rawOf(List<FixtureStatisticsDto.Statistic> statistics, String type) {
        return entryOf(statistics, type).map(FixtureStatisticsDto.Statistic::value).orElse(null);
    }

    private static Optional<FixtureStatisticsDto.Statistic> entryOf(List<FixtureStatisticsDto.Statistic> statistics,
                                                                   String type) {
        if (statistics == null) {
            return Optional.empty();
        }
        return statistics.stream()
                .filter(statistic -> statistic != null && type.equalsIgnoreCase(statistic.type()))
                .findFirst();
    }

    private static Integer parseInt(String text) {
        String cleaned = text.replace("%", "").trim();
        if (cleaned.isEmpty()) {
            return null;
        }
        try {
            return Integer.valueOf(cleaned);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static BigDecimal parseDecimal(String text) {
        String cleaned = text.replace("%", "").trim();
        if (cleaned.isEmpty()) {
            return null;
        }
        try {
            return new BigDecimal(cleaned);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
