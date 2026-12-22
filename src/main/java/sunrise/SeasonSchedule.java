package sunrise;

import java.time.Instant;
import java.util.Properties;
import static sunrise.Timeline.*;

public record SeasonSchedule(Instant anchor, int days) {
    public static final int DEFAULT_DAYS = 3;
    public SeasonSchedule {
        if (days < 1 || days > 365) throw new IllegalArgumentException("seasonDays");
    }

    public long sub() { return days * 28_800_000L; }

    public Phase phase(Instant now, Season first) {
        long part = sub();
        long ms = Math.floorMod(now.toEpochMilli() - anchor.toEpochMilli()
                + first.ordinal() * 3 * part, 12 * part);
        return new Phase(ms, part, Instant.ofEpochMilli(now.toEpochMilli() + part - ms % part));
    }

    public SeasonSchedule resize(Instant now, int length) {
        long elapsed = Math.floorMod(now.toEpochMilli()-anchor.toEpochMilli(),12*sub());
        return new SeasonSchedule(now.minusMillis(elapsed*length/days),length);
    }

    public static SeasonSchedule read(Properties state, Instant origin) {
        return new SeasonSchedule(Instant.parse(state.getProperty("anchor",origin.toString())),
                Integer.parseInt(state.getProperty("seasonDays",String.valueOf(DEFAULT_DAYS))));
    }

    public void write(Properties state) {
        state.setProperty("anchor",anchor.toString());
        state.setProperty("seasonDays",Integer.toString(days));
    }
}
