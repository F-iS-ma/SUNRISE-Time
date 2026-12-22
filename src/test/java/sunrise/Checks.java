package sunrise;

import java.io.IOException;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import static sunrise.Timeline.*;

public final class Checks {
    static final LocalDate NEW_YEAR = LocalDate.of(2027,1,1);
    static final Sun SAMPLE = new Sun(LocalTime.of(7,40), LocalTime.of(17,10),"TEST",Instant.EPOCH);
    static final Instant START = NEW_YEAR.atStartOfDay(KST).toInstant();

    static Timeline at(Instant t) { return new Timeline(Clock.fixed(t,ZoneId.of("America/New_York")),0,0); }
    static long sky(LocalDateTime t,Map<LocalDate,Sun> days) {
        return at(t.atZone(KST).toInstant()).sky(days);
    }

    static void solar(LocalDate date) {
        var days = Map.of(date.minusDays(1),SAMPLE,date,SAMPLE,date.plusDays(1),SAMPLE);
        long base = date.toEpochDay()*24000;
        var rise = date.atTime(SAMPLE.rise());
        var set = date.atTime(SAMPLE.set());
        assert sky(rise,days)==base;
        assert sky(set,days)==base+12000;
        assert sky(date.atTime(12,25),days)==base+6000;
        for (var boundary : List.of(rise,set,date.atStartOfDay())) {
            long tick = sky(boundary,days);
            assert tick-sky(boundary.minusNanos(1),days) >= 0;
            assert tick-sky(boundary.minusNanos(1),days) <= 1;
            assert sky(boundary.plusSeconds(5),days)>tick;
        }
        var adjusted = new Timeline(at(rise.atZone(KST).toInstant()).clock(),-785,785);
        assert adjusted.sky(days)==base-785;
        assert new Timeline(at(set.atZone(KST).toInstant()).clock(),-785,785).sky(days)==base+12785;
        System.out.println(date+" TEST 07:40 KST 일출 목표 틱 도달, 계산 오차 0ms");
    }

    static void seasons() {
        var standard = SeasonSchedule.read(new Properties(),START);
        long SUB = Duration.ofHours(24).toMillis();
        assert standard.days()==3;
        for (var first : Season.values()) {
            for (int i=0;i<=120;i++) {
                var now = START.plusMillis(SUB*i);
                var phase = standard.phase(at(now).clock().instant(),first);
                assert phase.part()==i%3+1;
                assert phase.season().ordinal()==(first.ordinal()+i/3)%4;
                assert phase.ticks(288000)==((first.ordinal()*3+i)%12)*24000;
                assert phase.next().equals(now.plusMillis(SUB));
                assert standard.phase(now.minusMillis(1),first).next().equals(now);
            }
        }
        var change = START.plus(Duration.ofHours(108));
        for (int length : new int[]{1,3,4,7,30,365}) {
            var updated = standard.resize(change,length);
            var state = new Properties();
            updated.write(state);
            var restored = SeasonSchedule.read(state,START);
            assert restored.equals(updated);
            assert restored.phase(change,Season.SPRING).ticks(288000)==108000;
            assert restored.phase(change.plus(Duration.ofHours(length*12L)),Season.SPRING).season()==Season.AUTUMN;
            assert restored.phase(change.plus(Duration.ofDays(length*4L)),Season.SPRING).ticks(288000)==108000;
        }
        for (int bad : new int[]{0,-1,366}) {
            try { standard.resize(change,bad); throw new AssertionError(); }
            catch (IllegalArgumentException expected) { }
        }
        System.out.println("주기 변경·진행률 유지·저장 복원·범위 검사 통과");
        System.out.println("계절 기준 4종 × 세부 계절 경계 121개 통과");
    }

    static byte[] xml(LocalDate d) {
        return ("<response><resultCode>00</resultCode><item><location>강릉</location><locdate>"+d.toString().replace("-","")
                +"</locdate><sunrise> 074003</sunrise><sunset>1710</sunset></item></response>").getBytes();
    }

    static void store() throws Exception {
        Path dir = Files.createTempDirectory("sunrise-check");
        Files.copy(Path.of("src/main/resources/settings.properties"),dir.resolve("settings.properties"));
        var cfg = SolarStore.load(dir,Clock.systemUTC());
        var db = cfg.store();
        assert db.read(NEW_YEAR,NEW_YEAR).isEmpty();
        try { db.prefetch(NEW_YEAR,NEW_YEAR,null); throw new AssertionError(); }
        catch (IllegalArgumentException expected) { assert expected.getMessage().equals("KASI_SERVICE_KEY"); }
        assert db.fill(NEW_YEAR,NEW_YEAR,Checks::xml)==0;
        var restart = new SolarStore(dir,db.coordinates());
        assert restart.read(NEW_YEAR,NEW_YEAR).size()==3;
        assert restart.read(NEW_YEAR,NEW_YEAR).get(NEW_YEAR).rise().equals(LocalTime.of(7,40,3));
        assert restart.fill(NEW_YEAR,NEW_YEAR,d -> {throw new AssertionError();})==0;
        assert new SolarStore(dir,"37.69,129.04").read(NEW_YEAR,NEW_YEAR).isEmpty();
        var path = dir.resolve("cache").resolve(db.coordinates()).resolve(NEW_YEAR+".csv");
        Files.writeString(path,"corrupt");
        Files.copy(Path.of("examples/manual.csv"),dir.resolve("manual.csv"));
        assert restart.read(NEW_YEAR,NEW_YEAR).get(NEW_YEAR).source().equals("TEST");
        AtomicInteger calls = new AtomicInteger();
        assert db.fill(NEW_YEAR,NEW_YEAR,d -> {
            if (calls.incrementAndGet()==1) throw new IOException();
            return xml(d.plusDays(1));
        })==1;
        assert calls.get()==2 && Files.readString(path).equals("corrupt");
        for (String bad : List.of(new String(xml(NEW_YEAR)).replace("강릉","정동진"),"<error/>","<!DOCTYPE x><x/>",new String(xml(NEW_YEAR)).replace("0740","2560"),
                new String(xml(NEW_YEAR)).replace(">00<",">30<"))) {
            try { SolarStore.decode(bad.getBytes(),NEW_YEAR); throw new AssertionError(); }
            catch (Exception expected) { }
        }
        Files.writeString(dir.resolve("settings.properties"),"enabled=true\nlatitude=NaN");
        try { SolarStore.load(dir,Clock.systemUTC()); throw new AssertionError(); }
        catch (IllegalArgumentException expected) { assert expected.getMessage().equals("latitude"); }
        System.out.println("캐시 재사용·손상·누락·좌표 분리·수동 대체·키 누락·통신 오류·XML·설정 검증 통과");
    }

    public static void main(String[] args) throws Exception {
        if (!Checks.class.desiredAssertionStatus()) throw new AssertionError("enable assertions");
        solar(NEW_YEAR);
        solar(LocalDate.of(2024,2,29));
        seasons();
        store();
    }
}
