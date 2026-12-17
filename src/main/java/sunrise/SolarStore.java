package sunrise;

import java.io.*;
import java.net.*;
import java.net.http.*;
import java.nio.file.*;
import java.time.*;
import java.time.format.*;
import java.util.*;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.*;
import static java.nio.charset.StandardCharsets.UTF_8;
import static sunrise.Timeline.Sun;

public record SolarStore(Path folder, String coordinates) {
    static final String API = "https://apis.data.go.kr/B090041/openapi/service/RiseSetInfoService/getLCRiseSetInfo";
    static final DateTimeFormatter HHMM = DateTimeFormatter.ofPattern("HHmm[ss]").withResolverStyle(ResolverStyle.STRICT);
    public record Config(boolean enabled, SolarStore store, Timeline time, LocalDate from,
                         LocalDate to, Instant epoch, Timeline.Season first, int interval) {}

    public static Config load(Path root, Clock clock) throws IOException {
        Properties p = new Properties();
        try (var reader = Files.newBufferedReader(root.resolve("settings.properties"))) { p.load(reader); }
        String key = "enabled";
        try {
            if (!Set.of("true","false").contains(p.getProperty(key))) throw new IllegalArgumentException();
            boolean enabled = Boolean.parseBoolean(p.getProperty(key));
            double lat = Double.parseDouble(p.getProperty(key = "latitude"));
            if (!(lat >= 33 && lat <= 39)) throw new IllegalArgumentException();
            double lon = Double.parseDouble(p.getProperty(key = "longitude"));
            if (!(lon >= 124 && lon <= 132)) throw new IllegalArgumentException();
            String site = lat + "," + lon;
            LocalDate from = LocalDate.parse(p.getProperty(key = "from"));
            LocalDate to = LocalDate.parse(p.getProperty(key = "to"));
            checkRange(from,to);
            int rise = Integer.parseInt(p.getProperty(key = "riseOffset"));
            if (rise < -2000 || rise > 2000) throw new IllegalArgumentException();
            int set = Integer.parseInt(p.getProperty(key = "setOffset"));
            if (set < -2000 || set > 2000) throw new IllegalArgumentException();
            int interval = Integer.parseInt(p.getProperty(key = "intervalTicks"));
            if (interval < 1 || interval > 20) throw new IllegalArgumentException();
            String epoch = p.getProperty(key = "epoch","");
            Instant start = epoch.isBlank() ? null : Instant.parse(epoch);
            var first = Timeline.Season.valueOf(p.getProperty(key = "first"));
            return new Config(enabled,new SolarStore(root,site), new Timeline(clock,rise,set),
                    from,to,start,first,interval);
        } catch (RuntimeException e) { throw new IllegalArgumentException(key); }
    }

    public static void checkRange(LocalDate from, LocalDate to) {
        if (from.isAfter(to) || to.toEpochDay()-from.toEpochDay() >= 366
                || from.getYear()<1900 || to.getYear()>2100) throw new IllegalArgumentException("from/to");
    }

    public static void atomic(Path target, String data) throws IOException {
        Files.createDirectories(target.getParent());
        Path file = Files.createTempFile(target.getParent(),"sun",".tmp");
        try {
            Files.writeString(file,data);
            Files.move(file,target,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        } finally { Files.deleteIfExists(file); }
    }

    private Path cache(LocalDate date) {
        return folder.resolve("cache").resolve(coordinates).resolve(date+".csv");
    }

    private Sun parseRow(String row, LocalDate date, String origin) {
        String[] fields = row.split(",",-1);
        if (fields.length != 8 || !row.startsWith(coordinates+",Asia/Seoul,"+date+","+origin+","))
            throw new IllegalArgumentException("coordinates/date/source");
        return new Sun(LocalTime.parse(fields[5],HHMM),LocalTime.parse(fields[6],HHMM),
                origin,Instant.parse(fields[7]));
    }

    public Map<LocalDate,Sun> read(LocalDate from, LocalDate to) throws IOException {
        checkRange(from,to);
        Map<LocalDate,Sun> result = new TreeMap<>();
        Path manual = folder.resolve("manual.csv");
        if (Files.exists(manual)) {
            int n = 0;
            for (String line : Files.readAllLines(manual)) {
                n++;
                if (line.isBlank() || line.startsWith("#") || !line.startsWith(coordinates+",")) continue;
                try {
                    var date = LocalDate.parse(line.split(",")[3]);
                    var source = line.split(",")[4];
                    if (!Set.of("MANUAL","TEST").contains(source)
                            || result.put(date,parseRow(line,date,source)) != null) throw new IllegalArgumentException();
                } catch (RuntimeException e) { throw new IllegalArgumentException("manual.csv " + n); }
            }
        }
        for (var day : from.minusDays(1).datesUntil(to.plusDays(2)).toList()) {
            try {
                if (Files.exists(cache(day))) result.put(day,parseRow(Files.readString(cache(day)).strip(),day,"KASI"));
            } catch (RuntimeException | IOException ignored) {
                System.getLogger("sunrise_time").log(System.Logger.Level.WARNING,"캐시 오류 "+day);
            }
        }
        return Map.copyOf(result);
    }

    private static String field(Element root,String name) throws IOException {
        var list = root.getElementsByTagName(name);
        if (list.getLength()!=1) throw new IOException();
        return list.item(0).getTextContent().strip();
    }

    static Sun decode(byte[] xml, LocalDate date) throws Exception {
        var factory = DocumentBuilderFactory.newInstance();
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl",true);
        var parser = factory.newDocumentBuilder();
        parser.setErrorHandler(new org.xml.sax.helpers.DefaultHandler());
        var root = parser.parse(new ByteArrayInputStream(xml)).getDocumentElement();
        if (!"00".equals(field(root,"resultCode")) || !field(root,"location").equals("정동진") || root.getElementsByTagName("item").getLength()!=1
                || !date.format(DateTimeFormatter.BASIC_ISO_DATE).equals(field(root,"locdate"))) throw new IOException();
        return new Sun(LocalTime.parse(field(root,"sunrise"),HHMM),
                LocalTime.parse(field(root,"sunset"),HHMM),"KASI",Instant.now());
    }

    interface Fetch { byte[] get(LocalDate day) throws Exception; }

    public int prefetch(LocalDate from, LocalDate to, String key) throws IOException, InterruptedException {
        if (key == null || key.isBlank()) throw new IllegalArgumentException("KASI_SERVICE_KEY");
        var client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
        String[] location = coordinates.split(",");
        return fill(from,to, day -> {
            String url = API+"?latitude="+location[0]+"&longitude="+location[1]+"&dnYn=Y&locdate="
                    +day.format(DateTimeFormatter.BASIC_ISO_DATE)+"&ServiceKey="+URLEncoder.encode(key,UTF_8);
            var request = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(12)).build();
            var response = client.send(request,HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode()!=200 || response.body().length>65536) throw new IOException();
            return response.body();
        });
    }

    int fill(LocalDate from, LocalDate to, Fetch fetch) throws IOException, InterruptedException {
        var existing = read(from,to);
        int failures = 0;
        for (var day : from.minusDays(1).datesUntil(to.plusDays(2)).toList()) {
            if (Thread.interrupted()) throw new InterruptedException();
            if (existing.containsKey(day) && existing.get(day).source().equals("KASI")) continue;
            for (int attempt=0; attempt<2; attempt++) {
                try {
                    var value = decode(fetch.get(day),day);
                    atomic(cache(day), coordinates+",Asia/Seoul,"+day+",KASI,"+value.rise().format(HHMM)
                            +","+value.set().format(HHMM)+","+value.fetched()+"\n");
                    break;
                } catch (InterruptedException e) { throw e; }
                catch (Exception e) {
                    if (attempt==0) Thread.sleep(500);
                    else failures++;
                }
            }
        }
        return failures;
    }
}
