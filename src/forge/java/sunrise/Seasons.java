package sunrise;

import java.lang.reflect.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.*;
import net.minecraft.world.level.saveddata.SavedData;

// SS classes are supplied by the server. Minecraft names are mapped by ForgeGradle.
final class Seasons {
    final GameRules.Key<GameRules.BooleanValue> cycle;
    private final Method data, send, duration;
    private final Field ticks;
    private final Object zero;

    @SuppressWarnings("unchecked")
    Seasons() throws ReflectiveOperationException {
        cycle = (GameRules.Key<GameRules.BooleanValue>)Class.forName("sereneseasons.api.SSGameRules")
                .getField("RULE_DOSEASONCYCLE").get(null);
        Class<?> handler = Class.forName("sereneseasons.season.SeasonHandler");
        data = handler.getMethod("getSeasonSavedData",Level.class);
        send = handler.getMethod("sendSeasonUpdate",Level.class);
        ticks = data.getReturnType().getField("seasonCycleTicks");
        Class<?> time = Class.forName("sereneseasons.season.SeasonTime");
        zero = time.getField("ZERO").get(null);
        duration = time.getMethod("getCycleDuration");
    }

    void sync(ServerLevel level, Timeline.Phase phase, boolean notify) throws ReflectiveOperationException {
        int length = (int)duration.invoke(zero);
        if (length <= 0) throw new IllegalStateException("Serene Seasons cycle");
        SavedData state = (SavedData)data.invoke(null,level);
        int target = phase.ticks(length);
        int old = ticks.getInt(state);
        if (old != target) {
            ticks.setInt(state,target);
            state.setDirty();
        }
        if (notify || old/(length/12) != target/(length/12)) send.invoke(null,level);
    }
}
