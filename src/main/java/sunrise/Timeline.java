package sunrise;

import java.time.*;
import java.util.Map;

public record Timeline(Clock clock, int riseOffset, int setOffset) {
    public static final ZoneId KST = ZoneId.of("Asia/Seoul");
    public enum Season { SPRING, SUMMER, AUTUMN, WINTER }

    public record Sun(LocalTime rise, LocalTime set, String source, Instant fetched) {
        public Sun {
            if (!rise.isBefore(LocalTime.NOON) || !set.isAfter(LocalTime.NOON))
                throw new IllegalArgumentException("sunrise/sunset");
        }
    }

    public record Phase(long millis, long sub, Instant next) {
        public int ticks(int duration) {
            return java.math.BigInteger.valueOf(millis).multiply(java.math.BigInteger.valueOf(duration))
                    .divide(java.math.BigInteger.valueOf(12 * sub)).intValueExact();
        }
        public Season season() { return Season.values()[ticks(4)]; }
        public int part() { return ticks(12) % 3 + 1; }
    }

    public LocalDate today() { return LocalDate.now(clock.withZone(KST)); }

    // Number days by the sunrise starting each solar cycle, including the night after it.
    public long sky(Map<LocalDate,Sun> days) {
        var now = LocalDateTime.now(clock.withZone(KST));
        var date = now.toLocalDate();
        var sun = days.get(date);
        if (sun == null) throw new IllegalStateException(date.toString());
        long base = date.toEpochDay() * 24000;
        if (now.toLocalTime().isBefore(sun.rise())) {
            var prev = days.get(date.minusDays(1));
            if (prev == null) throw new IllegalStateException(date.minusDays(1).toString());
            return base + interpolate(now, date.minusDays(1).atTime(prev.set()),
                    date.atTime(sun.rise()), setOffset - 12000, riseOffset);
        }
        if (now.toLocalTime().isBefore(sun.set()))
            return base + interpolate(now, date.atTime(sun.rise()), date.atTime(sun.set()),
                    riseOffset, 12000 + setOffset);
        var next = days.get(date.plusDays(1));
        if (next == null) throw new IllegalStateException(date.plusDays(1).toString());
        return base + interpolate(now, date.atTime(sun.set()), date.plusDays(1).atTime(next.rise()),
                12000 + setOffset, 24000 + riseOffset);
    }

    private static long interpolate(LocalDateTime at, LocalDateTime start, LocalDateTime end, int a, int b) {
        return a + Duration.between(start, at).toMillis() * (b - a) / Duration.between(start, end).toMillis();
    }
}
