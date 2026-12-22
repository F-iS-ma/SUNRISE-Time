package sunrise;

import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.Collectors;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.*;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLPaths;
import static net.minecraft.commands.Commands.*;
import static sunrise.Timeline.*;
import static sunrise.SolarStore.*;

@Mod("sunrise_time")
public final class Sunrise {
    private static final Path ROOT = FMLPaths.CONFIGDIR.get().resolve("sunrise_time");
    private static final System.Logger LOG = System.getLogger("sunrise_time");
    private static final GameRules.Key<GameRules.BooleanValue> DAY = GameRules.RULE_DAYLIGHT;
    private MinecraftServer server;
    private ExecutorService worker;
    private Config cfg;
    private Seasons seasons;
    private Map<LocalDate,Sun> days = Map.of();
    private Path stateFile;
    private Properties state;
    private SeasonSchedule schedule;
    private boolean busy, force, active;
    private String status = "초기화 중";

    public Sunrise() { MinecraftForge.EVENT_BUS.register(this); }

    @SubscribeEvent
    public void start(ServerStartedEvent event) {
        server = event.getServer();
        worker = Executors.newSingleThreadExecutor();
        stateFile = server.getWorldPath(LevelResource.ROOT).resolve("sunrise_time.properties");
        state = new Properties();
        try {
            Files.createDirectories(ROOT);
            if (Files.notExists(ROOT.resolve("settings.properties"))) {
                try (var input = Sunrise.class.getResourceAsStream("/settings.properties")) {
                    Files.copy(input,ROOT.resolve("settings.properties"));
                }
            }
            if (Files.exists(stateFile)) {
                try (var reader = Files.newBufferedReader(stateFile)) { state.load(reader); }
            }
            seasons = new Seasons();
            if (state.containsKey("day")) {
                active = true;
                restore();
            }
            refresh(null,null,null);
        } catch (Exception e) {
            fail("월드 설정 또는 Serene Seasons API 확인 필요 " + e.getClass().getSimpleName());
        }
    }

    private void save() throws Exception {
        var writer = new java.io.StringWriter();
        state.store(writer,"SUNRISE Time");
        atomic(stateFile,writer.toString());
    }

    private void restore() throws Exception {
        if (!active) return;
        var rules = server.getGameRules();
        rules.getRule(DAY).set(Boolean.parseBoolean(state.getProperty("day")),server);
        rules.getRule(seasons.cycle).set(Boolean.parseBoolean(state.getProperty("cycle")),server);
        active = false;
        schedule = null;
        state.remove("day");
        state.remove("cycle");
        save();
    }

    @SubscribeEvent
    public void stop(ServerStoppingEvent event) {
        try { restore(); } catch (Exception e) { fail("게임 규칙 복구 확인 필요"); }
        if (worker != null) worker.shutdownNow();
        server = null;
        cfg = null;
        busy = false;
        seasons = null;
        days = Map.of();
    }

    private void fail(String reason) {
        status = reason;
        LOG.log(System.Logger.Level.ERROR,reason);
    }

    private static void tell(CommandSourceStack source,String message) {
        if (source == null) LOG.log(System.Logger.Level.INFO,message);
        else source.sendSuccess(() -> Component.literal(message),false);
    }

    private int refresh(CommandSourceStack source, LocalDate from, LocalDate to) {
        if (busy || seasons == null || (from != null && cfg == null)) {
            tell(source,"작업 중이거나 초기화 필요");
            return 0;
        }
        busy = true;
        var current = server;
        var previous = cfg;
        worker.submit(() -> {
            try {
                Config next = from == null ? load(ROOT,Clock.systemUTC()) : previous;
                int errors = from == null ? 0 : next.store().prefetch(from,to,System.getenv("KASI_SERVICE_KEY"));
                var records = new HashMap<>(next.store().read(next.from(),next.to()));
                if (from != null) records.putAll(next.store().read(from,to));
                current.execute(() -> {
                    if (server != current) return;
                    busy = false;
                    cfg = next;
                    schedule = null;
                    days = records;
                    sync(true);
                    tell(source,status+" / 조회 실패 "+errors+"일");
                });
            } catch (Exception e) {
                String field = e instanceof IllegalArgumentException ? e.getMessage() : "파일 또는 네트워크";
                current.execute(() -> {
                    if (server != current) return;
                    busy = false;
                    tell(source,"작업 실패, 기존 설정 유지 " + field);
                });
            }
        });
        return 1;
    }

    private void sync(boolean notify) {
        if (cfg == null) return;
        try {
            var level = server.overworld();
            var rules = server.getGameRules();
            var time = cfg.time();
            var today = time.today();
            if (!cfg.enabled() || today.isBefore(cfg.from()) || today.isAfter(cfg.to())) {
                // A disabled world can advance independently. Re-anchor on the next activation.
                boolean hadBase = state.remove("base") != null;
                if (active) restore();
                else if (hadBase) save();
                status = "비활성 또는 기간 밖";
                return;
            }
            if (!active) {
                state.setProperty("day",""+rules.getBoolean(DAY));
                state.setProperty("cycle",""+rules.getBoolean(seasons.cycle));
                active = true;
                notify = true;
            }
            if (notify && schedule == null) {
                Instant epoch = cfg.epoch() != null ? cfg.epoch() :
                        Instant.parse(state.getProperty("epoch",time.clock().instant().toString()));
                if (!epoch.toString().equals(state.getProperty("epoch"))) state.remove("anchor");
                state.setProperty("epoch",epoch.toString());
                schedule = SeasonSchedule.read(state,epoch);
                schedule.write(state);
                state.setProperty("first",cfg.first().name());
                save();
            }
            rules.getRule(seasons.cycle).set(false,server);
            seasons.sync(level,schedule.phase(time.clock().instant(),cfg.first()),notify || server.getTickCount()%20 == 0);
            long target;
            try { target = time.sky(days); }
            catch (IllegalStateException missing) {
                rules.getRule(DAY).set(Boolean.parseBoolean(state.getProperty("day")),server);
                String warning = "자료 누락 "+missing.getMessage()+" / 원래 낮밤 규칙 사용";
                if (!warning.equals(status)) LOG.log(System.Logger.Level.WARNING,warning);
                status = warning;
                return;
            }
            if (!state.containsKey("base")) {
                long base = Math.floorDiv(level.getDayTime(),24000)-Math.floorDiv(target,24000);
                state.setProperty("base",""+base);
                save();
            }
            rules.getRule(DAY).set(false,server);
            level.setDayTime(target + Long.parseLong(state.getProperty("base"))*24000);
            status = "동기화 중";
        } catch (Exception e) {
            try { restore(); } catch (Exception ignored) { LOG.log(System.Logger.Level.ERROR,"규칙 복구 확인 필요"); }
            cfg = null;
            fail("연동 중지 " + e.getClass().getSimpleName());
        }
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || cfg == null || server != event.getServer()) return;
        if (force || server.getTickCount()%cfg.interval()==0 || server.getTickCount()%20==0) {
            sync(force);
            force = false;
        }
    }

    @SubscribeEvent
    public void sleep(net.minecraftforge.event.level.SleepFinishedTimeEvent event) {
        if (active && server != null && event.getLevel() == server.overworld())
            event.setTimeAddition(server.overworld().getDayTime());
    }

    @SubscribeEvent public void join(PlayerEvent.PlayerLoggedInEvent e) { force = true; }
    @SubscribeEvent public void travel(PlayerEvent.PlayerChangedDimensionEvent e) { force = true; }

    private String forecast(LocalDate day) {
        var sun = days.get(day);
        return day+" "+(sun == null ? "누락" : sun.rise()+" ~ "+sun.set()+" KST "+sun.source()+" "+sun.fetched());
    }

    private String report() {
        if (cfg == null) return status;
        var time = cfg.time();
        String info = status+" "+ZonedDateTime.now(time.clock().withZone(KST))+" 강릉 "+cfg.store().coordinates()
                +" "+forecast(time.today())+" dayTime="+server.overworld().getDayTime();
        info += " / " + period();
        if (!active) return info;
        var p = schedule.phase(time.clock().instant(),cfg.first());
        return info+" "+p.season()+" "+p.part()+"/3 다음 세부 계절 "+p.next().atZone(KST);
    }

    private String period() {
        int daysPerSeason = Integer.parseInt(state.getProperty("seasonDays",String.valueOf(SeasonSchedule.DEFAULT_DAYS)));
        return "한 계절 "+daysPerSeason+"일, 전체 "+(4*daysPerSeason)+"일";
    }

    private int changePeriod(CommandSourceStack src, int length) {
        if (length < 1 || length > 365) {
            tell(src,"한 계절의 현실 일수를 1~365 사이 정수로 입력하세요.");
            return 0;
        }
        Properties previous = (Properties)state.clone();
        try {
            if (state.containsKey("epoch")) {
                var old = SeasonSchedule.read(state,Instant.parse(state.getProperty("epoch")));
                old.resize(cfg.time().clock().instant(),length).write(state);
            } else {
                state.setProperty("seasonDays",Integer.toString(length));
            }
            save();
        } catch (Exception e) {
            state = previous;
            tell(src,"주기 저장 실패, 기존 주기 유지");
            return 0;
        }
        schedule = null;
        sync(true);
        tell(src,period());
        return 1;
    }

    private int command(CommandSourceStack src,String input) {
        String[] a = input.strip().split("\\s+");
        try {
            if (a.length==1 && a[0].equals("reload")) return refresh(src,null,null);
            if (a.length==1 && a[0].equals("status")) { tell(src,report()); return 1; }
            if (cfg == null) { tell(src,status); return 0; }
            if (a[0].equalsIgnoreCase("seasonDays")) {
                if (a.length == 1) { tell(src,period()); return 1; }
                if (a.length == 2) return changePeriod(src,Integer.parseInt(a[1]));
            }
            if (a.length==3 && a[0].equals("prefetch"))
                return refresh(src,LocalDate.parse(a[1]),LocalDate.parse(a[2]));
            if (a.length==2 && a[0].equals("forecast")) tell(src,forecast(LocalDate.parse(a[1])));
            else if (a.length==1 && a[0].equals("validate")) {
                var missing = cfg.from().minusDays(1).datesUntil(cfg.to().plusDays(2))
                        .filter(d -> !days.containsKey(d)).map(Object::toString).collect(Collectors.joining(","));
                tell(src,"누락 "+(missing.isEmpty() ? "없음" : missing));
            } else if (a.length==1 && a[0].equals("resync")) { sync(true); tell(src,report()); }
            else throw new IllegalArgumentException();
            return 1;
        } catch (RuntimeException e) {
            tell(src,"status | seasonDays [1~365] | forecast YYYY-MM-DD | prefetch 시작일 종료일 | validate | reload | resync");
            return 0;
        }
    }

    @SubscribeEvent
    public void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(literal("sunrisetime").requires(s -> s.hasPermission(2))
                .then(argument("args",StringArgumentType.greedyString())
                        .executes(c -> command(c.getSource(),StringArgumentType.getString(c,"args")))));
    }
}
